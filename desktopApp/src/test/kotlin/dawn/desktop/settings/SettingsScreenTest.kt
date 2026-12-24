package dawn.desktop.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.AlertKind
import dawn.core.usage.Thresholds
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.FakeSystemServices
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsScreenTest {
    private class Screen(
        style: UiStyle,
        val system: FakeSystemServices,
        dark: Boolean = false,
        height: Int = 1300,
    ) {
        var state by mutableStateOf(
            AppState(
                AppSettings(),
                usage = null,
                hero = ActorStatus(null, halo = false),
                pet = ActorStatus(null, halo = false),
                activity = ActivityState(Activity.Resting, 0),
            ),
        )
        var connects = 0
        var disconnects = 0
        val scene =
            ControlScene(IntSize(360, height)) {
                AppTheme(dark) {
                    SettingsScreen(
                        state,
                        UsageActions(
                            {},
                            {},
                            { state = state.copy(settings = it(state.settings)) },
                            {
                                connects++
                                true
                            },
                            {
                                disconnects++
                                UnlinkResult.WriteFailed
                            },
                        ),
                        system,
                        onShortcut = {},
                        onBack = {},
                    )
                }
            }
    }

    private fun eachStyle(
        system: () -> FakeSystemServices = { FakeSystemServices() },
        block: Screen.(UiStyle) -> Unit,
    ) = listOf(UiStyle.Windows).forEach { style ->
        val screen = Screen(style, system())
        screen.scene.use { screen.block(style) }
    }

    @Test
    fun `로그인 실행 등록이 실패하면 꺼진 채로 이유를 보여준다`() =
        eachStyle({ FakeSystemServices(succeeds = false) }) { style ->
            scene.toggle("로그인할 때 실행")
            assertEquals(listOf("login true"), system.calls, "$style")
            assertEquals(false, state.settings.launchAtLogin, "$style")
            assertNotNull(scene.find("로그인 실행을 바꾸지 못함: 시스템 설정의 로그인 항목을 확인"), "$style")
            system.succeeds = true
            scene.toggle("로그인할 때 실행")
            assertEquals(true, state.settings.launchAtLogin, "$style")
            assertNull(scene.find("로그인 실행을 바꾸지 못함: 시스템 설정의 로그인 항목을 확인"), "$style")
        }

    @Test
    fun `단축키 등록이 실패하면 없음으로 돌아간다`() =
        eachStyle { style ->
            scene.choose("전역 단축키")
            scene.choose("Ctrl+Alt+D")
            assertEquals("Ctrl+Alt+D", state.settings.shortcut, "$style")
            system.succeeds = false
            scene.choose("전역 단축키")
            scene.choose("Ctrl+Alt+U")
            assertNull(state.settings.shortcut, "$style")
            assertNotNull(scene.find("단축키를 등록하지 못함: 다른 앱이 쓰는 키인지 확인"), "$style")
        }

    @Test
    fun `설정을 열면 운영체제의 로그인 실행 상태를 따른다`() =
        eachStyle({ FakeSystemServices(loginState = true) }) { style ->
            val deadline = System.currentTimeMillis() + 5_000
            while (!state.settings.launchAtLogin && System.currentTimeMillis() < deadline) {
                Thread.sleep(10)
                scene.settle()
            }
            assertEquals(true, state.settings.launchAtLogin, "$style")
            assertEquals(emptyList(), system.calls, "$style")
        }

    @Test
    fun `로그인 실행 상태를 늦게 읽어도 그사이 바꾼 스위치를 덮지 않는다`() {
        val reading = CountDownLatch(1)
        val answer = CountDownLatch(1)
        val slow = {
            FakeSystemServices(loginState = false, onLoginRead = {
                reading.countDown()
                answer.await(5, TimeUnit.SECONDS)
            })
        }
        eachStyle(slow) { style ->
            assertTrue(reading.await(5, TimeUnit.SECONDS), "$style")
            scene.toggle("로그인할 때 실행")
            answer.countDown()
            repeat(20) {
                Thread.sleep(10)
                scene.settle()
            }
            assertEquals(true, state.settings.launchAtLogin, "$style")
        }
    }

    @Test
    fun `알림은 기본이 꺼짐이고 켤 때마다 권한을 확인한다`() =
        eachStyle { style ->
            scene.click("알림")
            assertEquals(emptySet(), state.settings.alerts, "$style")
            assertEquals(emptyList(), system.calls, "$style")
            scene.toggle("한도 경고")
            scene.toggle("한도 위험")
            assertEquals(setOf(AlertKind.Warning, AlertKind.Critical), state.settings.alerts, "$style")
            assertEquals(listOf("permission", "permission"), system.calls, "$style")
            system.granted = false
            scene.toggle("너무 빠른 소모")
            assertEquals(setOf(AlertKind.Warning, AlertKind.Critical), state.settings.alerts, "$style")
            assertNotNull(scene.find("알림 권한이 없음"), "$style")
        }

    @Test
    fun `알림 권한을 거절하면 켜지 않고 이유를 보여준다`() =
        eachStyle({ FakeSystemServices(granted = false) }) { style ->
            scene.click("알림")
            scene.toggle("한도 경고")
            assertEquals(emptySet(), state.settings.alerts, "$style")
            assertNotNull(scene.find("알림 권한이 없음"), "$style")
        }

    @Test
    fun `지원하지 않는 기능의 설정은 숨긴다`() {
        val none = {
            FakeSystemServices(
                launchAtLoginSupported = false,
                shortcutSupported = false,
                notificationsSupported = false,
                statusTextSupported = false,
            )
        }
        eachStyle(none) { style ->
            assertNotNull(scene.find("처음 열 탭"), "$style")
            listOf("로그인할 때 실행", "전역 단축키").forEach { assertNull(scene.find(it), "$style $it") }
            scene.click("표시")
            assertNull(scene.find("상태바 숫자"), "$style")
            assertNotNull(scene.find("움직임 멈추기"), "$style")
            scene.click("알림")
            assertNotNull(scene.find("경고 기준"), "$style")
            assertNull(scene.find("한도 경고"), "$style")
            scene.click("고급")
            assertNull(scene.find("화면 공유 중 숨기기"), "$style")
        }
        eachStyle({ FakeSystemServices(shared = false) }) {
            scene.click("고급")
            assertNotNull(scene.find("화면 공유 중 숨기기"))
        }
    }

    @Test
    fun `일반과 표시 설정을 바꾼다`() =
        eachStyle { style ->
            scene.choose("처음 열 탭")
            scene.choose("전체")
            scene.choose("테마")
            scene.choose("어둡게")
            scene.choose("시간 형식")
            scene.choose("24시간")
            scene.click("표시")
            scene.toggle("움직임 멈추기")
            scene.click("사용량 표시")
            scene.choose("사용")
            scene.click("리셋 시간")
            scene.choose("시각")
            scene.toggle("사용 속도 표시")
            scene.choose("상태바 숫자")
            scene.choose("원정대장 기력")
            val expected =
                AppSettings(
                    stillPicture = true,
                    showUsed = true,
                    exactResetTime = true,
                    paceMarks = true,
                    defaultTab = UsageTab.All,
                    theme = ThemeSetting.Dark,
                    timeFormat = TimeFormat.TwentyFourHour,
                    numberSource = NumberSource.Hero,
                )
            assertEquals(expected, state.settings, "$style")
        }

    @Test
    fun `고급 탭에서 동의를 받고 Claude 한도를 연결한다`() =
        eachStyle { style ->
            scene.click("고급")
            assertNotNull(scene.find("연결 안 됨"), "$style")
            scene.click("Claude 한도 연결")
            assertEquals(0, connects, "$style")
            scene.click("취소")
            scene.click("Claude 한도 연결")
            scene.click("동의하고 연결")
            assertEquals(1, connects, "$style")
            state = state.copy(claudeLink = LinkStatus.Connected)
            scene.settle()
            scene.click("Claude 한도 연결 해제")
            assertEquals(1, disconnects, "$style")
            assertNotNull(scene.find("settings.json을 바꾸지 못함"), "$style")
        }

    @Test
    fun `경고와 위험 기준은 범위 안에서 5 이상 떨어진다`() {
        assertEquals(Thresholds(20, 15), Thresholds(30, 25).withWarning(5))
        assertEquals(Thresholds(70, 25), Thresholds(30, 25).withWarning(99))
        assertEquals(Thresholds(30, 25), Thresholds(20, 10).withCritical(99))
        assertEquals(Thresholds(40, 5), Thresholds(40, 10).withCritical(0))
        eachStyle { style ->
            scene.click("알림")
            val slider = scene.node("위험 기준")
            checkNotNull(slider.config[SemanticsActions.SetProgress].action).invoke(25f)
            scene.settle()
            assertEquals(Thresholds(30, 25), state.settings.thresholds, "$style")
        }
    }

    @Test
    fun `설정 화면 그림`() {
        listOf(UiStyle.Windows).forEach { style ->
            listOf(false, true).forEach { dark ->
                val screen = Screen(style, FakeSystemServices(shared = false), dark, height = 600)
                screen.scene.use {
                    listOf("일반", "표시", "알림", "고급").forEachIndexed { index, tab ->
                        it.click(tab)
                        val file = File("build/settings/${if (dark) "dark" else "light"}-settings-$index.png")
                        file.parentFile.mkdirs()
                        file.writeBytes(it.png())
                    }
                }
            }
        }
    }
}
