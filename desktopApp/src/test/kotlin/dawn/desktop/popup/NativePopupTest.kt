package dawn.desktop.popup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Health
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.FakeSystemServices
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.ThemeSetting
import dawn.desktop.ui.NativeScene
import dawn.desktop.ui.NodeKind
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 1_800_000_000_000L

/** macOS 팝업이 SwiftUI에 넘기는 항목과 돌아온 조작을 확인하는 테스트. */
class NativePopupTest {
    private class Popup(
        start: PopupScreen = PopupScreen.Usage,
        val system: FakeSystemServices = FakeSystemServices(),
    ) {
        private val limits =
            Tool.entries.flatMap { tool ->
                LimitWindow.entries.map { LimitReading(LimitId(tool, it), 90.0, NOW + 9_000_000, NOW) }
            }
        private val health = Health(limits[0].id, 10, HealthLevel.Critical, NOW + 9_000_000, NOW)
        private val actor = ActorStatus(health, halo = false)
        var now by mutableLongStateOf(NOW)
        var refreshes = 0
        var quits = 0
        var state by mutableStateOf(
            AppState(
                AppSettings(),
                UsageSnapshot(limits, emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()),
                actor,
                actor,
                ActivityState(Activity.Hunting, 0),
            ),
        )
        private val actions =
            UsageActions(
                { refreshes++ },
                {},
                { state = state.copy(settings = it(state.settings)) },
                { true },
                { UnlinkResult.Done },
                { quits++ },
            )
        val scene = NativeScene { PopupContent(state, { now }, actions, system, start) }
    }

    private fun NativeScene.screen() = all().first { it.data.kind == NodeKind.Screen }.data

    @Test
    fun `네 화면을 오가고 뒤로 돌아온다`() {
        val popup = Popup()
        popup.scene.use { scene ->
            assertEquals("", scene.screen().label)
            scene.act("갱신 중")
            assertEquals(1, popup.refreshes)
            listOf("계정" to "0", "설정" to "1").forEach { (name, index) ->
                scene.act("더 보기", index)
                assertEquals(name, scene.screen().label)
                assertTrue(scene.screen().on, "뒤로 단추")
                scene.act(name, "back")
                assertEquals("", scene.screen().label)
            }
            scene.act("더 보기", "2")
            assertEquals(1, popup.quits)
            assertNull(scene.find("Customize"))
            scene.act("보기", "1")
            scene.act("Customize")
            scene.act("완료")
            assertEquals(1, scene.node("보기").data.selected, "전체로 돌아옴")
        }
    }

    @Test
    fun `사용량은 고정된 머리와 아래 줄 사이에 열을 맞춘 한도 줄을 보낸다`() {
        val popup = Popup()
        popup.scene.use { scene ->
            val screen = scene.all().first { it.data.kind == NodeKind.Screen }
            assertEquals(
                NodeKind.Header,
                screen.children
                    .first()
                    .data.kind,
            )
            assertEquals(
                NodeKind.Footer,
                screen.children
                    .last()
                    .data.kind,
            )
            assertTrue(scene.all().any { it.data.kind == NodeKind.RingRow })
            scene.act("보기", "1")
            val row = scene.node("5시간").data
            assertEquals("10%", row.text)
            assertEquals("2시간 30분", row.time)
            assertEquals(0.1, row.value, 0.001)
            assertEquals("Critical", row.tone)
            assertTrue("Claude 5시간 · 남음 10%" in row.help, row.help)
            val id = scene.node("5시간").id
            scene.act("5시간", "amount")
            assertTrue(popup.state.settings.showUsed)
            assertEquals("90%", scene.node("5시간").data.text)
            assertEquals(id, scene.node("5시간").id)
            scene.act("5시간", "time")
            assertTrue(popup.state.settings.exactResetTime)
        }
    }

    @Test
    fun `설정의 네 탭에서 모든 설정에 닿는다`() {
        val popup = Popup(PopupScreen.Settings, FakeSystemServices(shared = false))
        popup.scene.use { scene ->
            val seen = mutableSetOf<String>()
            (0..3).forEach { tab ->
                scene.act("설정 갈래", "$tab")
                seen += scene.all().map { it.data.label }
            }
            val expected =
                listOf(
                    "로그인할 때 실행",
                    "처음 열 탭",
                    "전역 단축키",
                    "테마",
                    "시간 형식",
                    "사용량 표시",
                    "리셋 시간",
                    "사용 속도 표시",
                    "상태바 숫자",
                    "움직임 멈추기",
                    "경고 기준",
                    "위험 기준",
                    "한도 경고",
                    "한도 위험",
                    "너무 빠른 소모",
                    "리셋 전 미사용",
                    "Claude 한도 연결",
                    "화면 공유 중 숨기기",
                )
            assertEquals(emptyList(), expected - seen)
        }
    }

    @Test
    fun `스위치와 목록과 밀대를 바꾼다`() {
        val popup = Popup(PopupScreen.Settings)
        popup.scene.use { scene ->
            val theme = scene.node("테마").data
            assertEquals(listOf("시스템 따름", "밝게", "어둡게"), theme.options)
            scene.act("테마", "2")
            assertEquals(ThemeSetting.Dark, popup.state.settings.theme)
            assertEquals(2, scene.node("테마").data.selected)
            scene.act("설정 갈래", "1")
            scene.act("움직임 멈추기", "true")
            assertTrue(popup.state.settings.stillPicture)
            assertTrue(scene.node("움직임 멈추기").data.on)
            scene.act("설정 갈래", "2")
            assertEquals(5.0, scene.node("위험 기준").data.step)
            scene.act("위험 기준", "25.0")
            assertEquals(25, popup.state.settings.thresholds.critical)
        }
    }

    @Test
    fun `거절된 스위치는 꺼진 값을 다시 보낸다`() {
        val popup = Popup(PopupScreen.Settings, FakeSystemServices(succeeds = false))
        popup.scene.use { scene ->
            val before = scene.pushed.size
            scene.act("로그인할 때 실행", "true")
            assertTrue(scene.pushed.size > before)
            assertEquals(false, scene.node("로그인할 때 실행").data.on)
            assertTrue("바꾸지 못함" in scene.node("로그인할 때 실행").data.detail)
        }
    }

    @Test
    fun `항목을 감추고 옮기고 한 번에 되돌린다`() {
        val popup = Popup(PopupScreen.Customize)
        popup.scene.use { scene ->
            val moved = scene.node("Claude 5시간").id
            scene.act("Claude 5시간", "start")
            scene.act("Claude 5시간", "move:1")
            val rows = scene.all().filter { it.data.kind == NodeKind.Reorder }.map { it.data.label }
            assertTrue(rows.indexOf("Claude 주간") < rows.indexOf("Claude 5시간"), "$rows")
            assertEquals(moved, scene.node("Claude 5시간").id)
            scene.act("Customize", "undo")
            assertEquals(emptyList(), popup.state.settings.rows)
            scene.act("Claude 주간", "false")
            assertEquals(false, scene.node("Claude 주간").data.on)
        }
    }

    @Test
    fun `계정 목록에서 열어 이름을 바꾸고 돌아온다`() {
        val popup = Popup(PopupScreen.Accounts)
        popup.scene.use { scene ->
            assertEquals(NodeKind.NavRow, scene.node("Claude").data.kind)
            scene.act("Claude")
            scene.act("Claude 이름", "회사")
            assertEquals(mapOf(Tool.Claude to "회사"), popup.state.settings.toolNames)
            scene.act("회사", "back")
            assertEquals("계정", scene.screen().label)
            assertNotNull(scene.find("회사"))
        }
    }

    @Test
    fun `고정된 머리에 장면, 지금 하는 일, 탭을 차례로 둔다`() =
        Popup().scene.use { scene ->
            val header =
                scene
                    .all()
                    .first { it.data.kind == NodeKind.Header }
                    .children
                    .map { it.data }
            assertEquals(listOf(NodeKind.Scene, NodeKind.Line, NodeKind.Segmented), header.map { it.kind })
            assertTrue("사냥 중 · 원정대장 기력: Claude 5시간 남음 10%" in header[0].label, header[0].label)
            assertEquals("사냥 중", header[1].label)
        }

    @Test
    fun `보이는 것이 그대로면 다시 보내지 않는다`() {
        val popup = Popup(PopupScreen.Settings)
        popup.scene.use { scene ->
            val before = scene.pushed.size
            popup.now += 60_000
            popup.state = popup.state.copy()
            scene.settle()
            assertEquals(before, scene.pushed.size)
            assertNull(scene.find("없는 이름"))
        }
    }
}
