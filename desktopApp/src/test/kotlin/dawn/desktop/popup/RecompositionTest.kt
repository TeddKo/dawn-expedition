@file:OptIn(InternalComposeTracingApi::class)

package dawn.desktop.popup

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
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
import dawn.desktop.bag.gearRows
import dawn.desktop.game.VIEW_NOW
import dawn.desktop.game.appState
import dawn.desktop.game.lateGame
import dawn.desktop.settings.AppSettings
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageScreen
import dawn.desktop.usage.UsageSnapshot
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val NOW = 1_800_000_000_000L

/** 바뀐 것이 없는 화면 함수가 다시 실행되지 않는지 Compose 추적기로 세는 테스트. */
class RecompositionTest {
    private val runs = mutableListOf<String>()

    @BeforeTest
    fun trace() = tracer { runs += it }

    @AfterTest
    fun stopTrace() = tracer {}

    private fun tracer(onRun: (String) -> Unit) =
        Composer.setTracer(
            object : CompositionTracer {
                override fun traceEventStart(
                    key: Int,
                    dirty1: Int,
                    dirty2: Int,
                    info: String,
                ) {
                    val name = info.substringBefore(" (")
                    if (name.startsWith("dawn.desktop.") && "Test" !in name) onRun(name.substringAfterLast("desktop."))
                }

                override fun traceEventEnd() = Unit

                override fun isTraceInProgress() = true
            },
        )

    private fun fresh(settings: AppSettings = AppSettings()): AppState {
        val limits =
            Tool.entries.flatMap { tool ->
                LimitWindow.entries.map { LimitReading(LimitId(tool, it), 90.0, NOW + 9_000_000, NOW) }
            }
        val health = Health(limits[0].id, 10, HealthLevel.Critical, NOW + 9_000_000, NOW)
        val actor = ActorStatus(health, halo = false)
        val usage = UsageSnapshot(limits, emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet())
        return AppState(settings, usage, actor, actor, ActivityState(Activity.Hunting, 0))
    }

    private inner class Popup(
        screen: PopupScreen,
    ) {
        var state by mutableStateOf(fresh())
        var now by mutableLongStateOf(NOW)
        private val actions =
            UsageActions({}, {}, { state = state.copy(settings = it(state.settings)) }, { true }, { UnlinkResult.Done })
        private val system = FakeSystemServices()
        private val shortcut = {}
        val scene =
            ControlScene(IntSize(360, 1600)) {
                AppTheme(dark = false) { PopupContent(state, { now }, actions, system, screen, shortcut) }
            }

        fun after(change: () -> Unit): List<String> {
            runs.clear()
            change()
            repeat(3) { scene.settle() }
            return runs.toList()
        }
    }

    @Test
    fun `같은 상태를 다시 받으면 아무것도 다시 실행하지 않는다`() =
        PopupScreen.entries.forEach { screen ->
            val popup = Popup(screen)
            assertEquals(emptyList(), popup.after { popup.state = fresh() }, "$screen")
        }

    @Test
    fun `시간이 흐르면 시각을 쓰는 내용만 다시 실행한다`() =
        PopupScreen.entries.forEach { screen ->
            val popup = Popup(screen)
            val again = popup.after { popup.now += 60_000 }
            if (screen == PopupScreen.Usage) {
                assertTrue("ui.AppRingRow" in again, "$again")
                val still =
                    setOf(
                        "popup.PopupContent",
                        "usage.UsageScreen",
                        "ui.AppScreen",
                        "ui.AppSegmented",
                        "ui.AppIconButton",
                        "ui.AppMenuButton",
                        "ui.AppScene",
                        "ui.AppStatusLine",
                    )
                assertEquals(emptySet(), still intersect again.toSet())
            } else {
                assertEquals(emptyList(), again, "$screen")
            }
        }

    @Test
    fun `갱신까지 남은 초가 흘러도 초를 보이는 글만 다시 실행한다`() {
        var time = NOW
        val state = fresh().copy(refreshedAt = NOW)
        ControlScene(IntSize(360, 600)) {
            AppTheme(dark = false) {
                UsageScreen(state, { NOW }, UsageActions({}, {}, {}, { true }, { UnlinkResult.Done }), clock = { time })
            }
        }.use { scene ->
            runs.clear()
            time += 2_000
            Thread.sleep(1_200)
            repeat(3) { scene.settle() }
            assertNotNull(scene.find("58초 뒤 갱신"))
            val others = runs.filterNot { it.startsWith("usage.RefreshCountdown") || "AppTextButton" in it }
            assertEquals(emptyList(), others.filterNot { "Windows" in it || "focusRing" in it })
        }
    }

    @Test
    fun `스위치 하나를 바꾸면 다른 조작 줄은 다시 실행하지 않는다`() {
        val popup = Popup(PopupScreen.Settings)
        popup.scene.click("표시")
        val again = popup.after { popup.scene.toggle("움직임 멈추기") }
        assertTrue(popup.state.settings.stillPicture)
        assertEquals(1, again.count { it == "ui.AppSwitch" }, "$again")
        assertEquals(0, again.count { it == "ui.AppMenuPicker" || it == "ui.AppSlider" }, "$again")
    }

    @Test
    fun `항목 하나를 감추면 다른 항목은 다시 실행하지 않는다`() {
        val popup = Popup(PopupScreen.Customize)
        val again = popup.after { popup.scene.choose("Claude 주간") }
        assertTrue(
            popup.state.settings.rows
                .any { !it.visible },
        )
        assertEquals(1, again.count { it == "ui.AppReorderRow" }, "$again")
        assertEquals(0, again.count { it == "ui.AppMenuPicker" }, "$again")
    }

    @Test
    fun `도구 하나를 꺼도 이름 입력칸은 다시 실행하지 않는다`() {
        val popup = Popup(PopupScreen.Accounts)
        popup.scene.click("Codex")
        val again = popup.after { popup.scene.toggle("Codex 사용") }
        assertTrue(Tool.Codex in popup.state.settings.disabledTools)
        assertEquals(1, again.count { it == "ui.AppSwitch" }, "$again")
        assertEquals(0, again.count { it == "ui.AppTextField" }, "$again")
    }

    @Test
    fun `장면이 움직이는 동안 화면 함수를 다시 실행하지 않는다`() {
        val popup = Popup(PopupScreen.Usage)
        val before = popup.scene.png()
        assertEquals(
            emptyList(),
            popup.after {
                Thread.sleep(600)
                popup.scene.settle()
            },
        )
        assertFalse(before.contentEquals(popup.scene.png()), "장면이 움직이지 않음")
    }

    @Test
    fun `마우스를 올리고 화면을 넘겨도 다시 실행하지 않는다`() {
        val popup = Popup(PopupScreen.Settings)
        assertEquals(emptyList(), popup.after { popup.scene.hoverAndScroll() })
    }

    private val gameScreens =
        listOf(PopupScreen.Quest, PopupScreen.Team, PopupScreen.Bag, PopupScreen.Village, PopupScreen.Dex)

    private inner class Played(
        screen: PopupScreen,
    ) {
        var state by mutableStateOf(appState(lateGame()))
        var now by mutableLongStateOf(VIEW_NOW)
        private val actions = UsageActions({}, {}, {}, { true }, { UnlinkResult.Done })
        private val system = FakeSystemServices()
        val scene =
            ControlScene(IntSize(360, 600)) {
                AppTheme(dark = false) { PopupContent(state, { now }, actions, system, screen) }
            }

        fun after(change: () -> Unit): List<String> {
            runs.clear()
            change()
            repeat(3) { scene.settle() }
            return runs.toList()
        }
    }

    @Test
    fun `게임 화면은 같은 상태를 다시 받거나 시간이 흘러도 다시 실행하지 않는다`() =
        gameScreens.forEach { screen ->
            val popup = Played(screen)
            assertEquals(emptyList(), popup.after { popup.state = appState(lateGame()) }, "$screen")
            assertEquals(emptyList(), popup.after { popup.now += 60_000 }, "$screen")
        }

    @Test
    fun `게임 화면은 키보드만으로 줄을 열고 뒤로 간다`() {
        val popup = Played(PopupScreen.Bag)
        val title = gearRows(checkNotNull(popup.state.game), KoStrings).first().title
        popup.scene.focus(title)
        assertTrue(popup.scene.press(Key.Enter))
        assertNotNull(popup.scene.find(KoStrings.back))
        popup.scene.focus(KoStrings.back)
        popup.scene.press(Key.Enter)
        assertNotNull(popup.scene.find(title))
        popup.scene.close()
    }

    @Test
    fun `긴 목록은 보이는 줄만 그린다`() {
        runs.clear()
        Played(PopupScreen.Bag).scene.close()
        val rows = runs.count { it == "ui.AppNavRow" }
        assertTrue(rows in 1..20, "장비 90개 가운데 $rows 줄")
        runs.clear()
        Played(PopupScreen.Dex).scene.close()
        val cells = runs.count { it == "ui.AppCell" }
        assertTrue(cells in 1..32, "환수 40칸 가운데 $cells 칸")
    }

    @Test
    fun `장비 하나가 바뀌면 그 줄만 다시 실행한다`() {
        val popup = Played(PopupScreen.Bag)
        val again =
            popup.after {
                val game = checkNotNull(popup.state.game)
                val first = gearRows(game, KoStrings).first().id
                val gear = game.state.bag.getValue(first)
                val bag = game.state.bag + (first to gear.copy(locked = !gear.locked))
                popup.state = popup.state.copy(game = game.copy(state = game.state.copy(bag = bag)))
            }
        assertEquals(1, again.count { it == "ui.AppNavRow" }, "$again")
    }
}
