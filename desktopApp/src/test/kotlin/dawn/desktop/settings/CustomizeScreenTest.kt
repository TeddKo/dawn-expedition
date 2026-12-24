package dawn.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.LimitChoice
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.game.Presence
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageScreen
import dawn.desktop.usage.UsageSnapshot
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomizeScreenTest {
    private val usage =
        UsageSnapshot(
            limits =
                listOf(
                    LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 20.0, null, 0),
                    LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly), 40.0, null, 0),
                    LimitReading(LimitId(Tool.Codex, LimitWindow.Weekly, "Spark"), 10.0, null, 0),
                ),
            tokensByDay = emptyMap(),
            activeBuckets = emptyList(),
            recentTokens = 0,
            lastUsedAt = emptyMap(),
            specialModelAt = emptyMap(),
            unreadable = emptySet(),
        )

    private fun initial(link: LinkStatus = LinkStatus.Connected) =
        AppState(
            AppSettings(),
            usage,
            hero = ActorStatus(null, halo = false),
            pet = ActorStatus(null, halo = false),
            activity = ActivityState(Activity.Resting, 0),
            claudeLink = link,
        )

    private inner class Screen(
        style: UiStyle,
        dark: Boolean = false,
        link: LinkStatus = LinkStatus.Connected,
        height: Int = 1600,
        content: @Composable Screen.() -> Unit,
    ) {
        var state by mutableStateOf(initial(link))
        var disconnects = 0
        val update: ((AppSettings) -> AppSettings) -> Unit = { state = state.copy(settings = it(state.settings)) }
        val actions =
            UsageActions({}, {}, update, { true }, {
                disconnects++
                UnlinkResult.WriteFailed
            })
        val scene = ControlScene(IntSize(360, height)) { AppTheme(dark) { content() } }

        fun order() = state.settings.rows.map { it.id }

        fun hidden() =
            state.settings.rows
                .filterNot { it.visible }
                .map { it.id }

        fun texts(): String =
            scene
                .nodes()
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                .joinToString("\n") { it.text }
    }

    private fun customize(block: Screen.(UiStyle) -> Unit) =
        listOf(UiStyle.Windows).forEach { style ->
            val screen = Screen(style) { CustomizeScreen(state, update, onBack = {}) }
            screen.scene.use { screen.block(style) }
        }

    @Test
    fun `메인 AI 도구를 고르고 되돌리며 캐릭터마다 한도를 고른다`() =
        customize { style ->
            assertNull(scene.find("원정대장 도구"), "$style")
            scene.click("메인 AI 도구")
            scene.choose("Codex")
            assertEquals(Tool.Codex, state.settings.leaderTool, "$style")
            scene.click("되돌리기")
            assertNull(state.settings.leaderTool, "$style 되돌리기")
            scene.click("Codex 출전")
            scene.choose("쉬기")
            assertEquals(Presence.Rest, state.settings.presence[Tool.Codex], "$style")
            scene.click("원정대장 한도")
            scene.choose("주간 · Spark")
            scene.click("환수 한도")
            scene.choose("주간")
            assertEquals(LimitChoice(LimitWindow.Weekly, "Spark"), state.settings.assignment.hero, "$style")
            assertEquals(LimitChoice(LimitWindow.Weekly), state.settings.assignment.pet, "$style")
        }

    @Test
    fun `메인 AI 도구에는 쉬기를 고를 수 없다`() =
        customize { style ->
            scene.click("메인 AI 도구")
            scene.choose("Codex")
            scene.click("Codex 출전")
            assertNull(scene.find("쉬기"), "$style")
            scene.choose("항상 출전")
            scene.click("Claude 출전")
            assertNotNull(scene.find("쉬기"), "$style")
        }

    @Test
    fun `끌어서 순서를 바꾸고 한 번에 되돌린다`() =
        customize { style ->
            val row = scene.node("Claude 5시간 순서").boundsInWindow
            val next = scene.node("Claude 주간 순서").boundsInWindow
            val step = next.center.y - row.center.y
            scene.drag("Claude 5시간 순서", Offset(0f, step * 2.2f))
            assertEquals(
                listOf("Claude/Weekly", "Claude/tokens", "Claude/Session"),
                order().filter { it.startsWith("Claude/") },
                "$style",
            )
            scene.press(Key.Z, meta = true)
            assertEquals(emptyList(), order(), "$style 되돌리기")
        }

    @Test
    fun `키보드로 순서를 바꾸고 Ctrl Z로 마지막 변경만 되돌린다`() =
        customize { style ->
            scene.focus("Claude 토큰 순서")
            scene.press(Key.DirectionUp)
            scene.press(Key.DirectionUp)
            assertEquals("Claude/tokens", order()[1], "$style")
            scene.press(Key.Z, ctrl = true)
            assertEquals("Claude/tokens", order()[2], "$style 되돌리기")
        }

    @Test
    fun `도구 순서와 표시 여부를 바꾼다`() =
        customize { style ->
            scene.focus("Codex 순서")
            scene.press(Key.DirectionUp)
            assertTrue(order().indexOf("Codex") < order().indexOf("Claude"), "$style")
            scene.click("Claude 주간")
            assertEquals(listOf("Claude/Weekly"), hidden(), "$style")
            scene.click("되돌리기")
            assertEquals(emptyList(), hidden(), "$style 되돌리기")
        }

    @Test
    fun `숨긴 항목과 바꾼 순서는 사용량의 전체에 적용된다`() =
        listOf(UiStyle.Windows).forEach { style ->
            val screen = Screen(style) { UsageScreen(state, { 0 }, actions) }
            screen.scene.use {
                screen.update {
                    it.copy(
                        rows =
                            listOf(
                                RowSetting("Codex", true),
                                RowSetting("Claude", true),
                                RowSetting("Claude/Weekly", false),
                            ),
                    )
                }
                it.click("전체")
                val texts = screen.texts()
                assertNull(it.find("Claude 주간 비율 60%"), "$style\n$texts")
                val codex = it.node("Codex 주간 · Spark 비율 90%").boundsInWindow.top
                assertTrue(codex < it.node("Claude 5시간 비율 80%").boundsInWindow.top, "$style\n$texts")
            }
        }

    @Composable
    private fun Screen.Accounts(start: Tool? = null) {
        var selected by remember { mutableStateOf(start) }
        AccountsScreen(state, actions, selected, { selected = it }, onBack = {})
    }

    @Test
    fun `계정 목록에서 골라 이름을 바꾸고 끄고 Claude 연결을 해제한다`() =
        listOf(UiStyle.Windows).forEach { style ->
            val screen = Screen(style) { Accounts() }
            screen.scene.use {
                assertTrue("연결됨" in screen.texts(), "$style")
                it.click("Claude")
                val input = it.nodes().first { node -> SemanticsActions.SetText in node.config }
                input.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("회사"))
                it.settle()
                assertEquals(mapOf(Tool.Claude to "회사"), screen.state.settings.toolNames, "$style")
                it.click("Claude 한도 연결 해제")
                assertEquals(1, screen.disconnects, "$style")
                it.click("뒤로")
                assertNotNull(it.find("회사"), "$style 목록")
                it.click("Codex")
                it.toggle("Codex 사용")
                assertEquals(setOf(Tool.Codex), screen.state.settings.disabledTools, "$style")
                it.click("뒤로")
                assertTrue("꺼짐" in screen.texts(), "$style")
            }
        }

    @Test
    fun `계정의 표시할 항목은 스위치로 감추고 손잡이로 옮긴다`() =
        listOf(UiStyle.Windows).forEach { style ->
            val screen = Screen(style) { Accounts(Tool.Claude) }
            screen.scene.use {
                it.click("Claude 주간")
                assertEquals(listOf("Claude/Weekly"), screen.hidden(), "$style")
                it.focus("Claude 토큰 순서")
                it.press(Key.DirectionUp)
                assertEquals(
                    listOf("Claude/Session", "Claude/tokens", "Claude/Weekly"),
                    screen.order().filter { id -> id.startsWith("Claude/") },
                    "$style",
                )
            }
        }

    @Test
    fun `연결하지 않은 계정에는 연결 단추만 있다`() =
        listOf(UiStyle.Windows).forEach { style ->
            val screen = Screen(style, link = LinkStatus.NotConnected) { Accounts(Tool.Claude) }
            screen.scene.use {
                assertNotNull(it.find("Claude 한도 연결"), "$style")
                assertNull(it.find("Claude 한도 연결 해제"), "$style")
            }
        }

    @Test
    fun `계정에서 깨진 연결과 해제 실패 이유를 보여준다`() =
        listOf(UiStyle.Windows).forEach { style ->
            listOf(false, true).forEach { dark ->
                val screen = Screen(style, dark, link = LinkStatus.Broken) { Accounts(Tool.Claude) }
                screen.scene.use {
                    assertTrue("연결 깨짐" in screen.texts(), "$style")
                    assertNotNull(it.find("다시 연결"), "$style")
                    it.click("연결 제거")
                    assertTrue("settings.json을 바꾸지 못함" in screen.texts(), "$style")
                }
            }
        }

    @Test
    fun `Customize와 계정 화면 그림`() {
        listOf(false, true).forEach { dark ->
            val name = if (dark) "dark" else "light"
            val style = UiStyle.Windows
            val customize = Screen(style, dark, height = 600) { CustomizeScreen(state, update, onBack = {}) }
            customize.scene.use { save("$name-customize", it.png()) }
            val accounts = Screen(style, dark, height = 600) { Accounts() }
            accounts.scene.use { save("$name-accounts", it.png()) }
            val detail = Screen(style, dark, height = 600) { Accounts(Tool.Claude) }
            detail.scene.use { save("$name-account", it.png()) }
        }
    }

    private fun save(
        name: String,
        png: ByteArray,
    ) {
        val file = File("build/settings/$name.png")
        file.parentFile.mkdirs()
        file.writeBytes(png)
    }
}
