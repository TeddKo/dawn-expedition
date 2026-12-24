package dawn.desktop.team

import dawn.core.game.FightMode
import dawn.core.usage.Tool
import dawn.desktop.game.CastMember
import dawn.desktop.game.appState
import dawn.desktop.game.lateGame
import dawn.desktop.text.text
import kotlin.test.Test
import kotlin.test.assertTrue

class TeamLogicTest {
    private val game = lateGame()
    private val words = appState(game).settings.text.game

    private fun captionOf(
        tool: Tool,
        fighters: List<Tool>,
        modes: Map<Tool, FightMode> = emptyMap(),
    ): String {
        val view =
            game.copy(
                state = game.state.copy(modes = modes),
                lineup = fighters.map { CastMember("archer-f1", it) },
            )
        return memberRows(appState(view), view, 0).first { it.tool == tool }.caption
    }

    @Test
    fun `엔진이 내보내지 않은 캐릭터는 휴식 중이다`() {
        val caption = captionOf(Tool.Codex, listOf(Tool.Claude))

        assertTrue(words.resting in caption, caption)
    }

    @Test
    fun `아무도 싸우지 않으면 모두 휴식 중이다`() {
        val caption = captionOf(Tool.Claude, emptyList())

        assertTrue(words.resting in caption, caption)
    }

    @Test
    fun `엔진이 내보낸 캐릭터는 설정과 상관없이 출전 중이다`() {
        val view = game.copy(lineup = listOf(CastMember("archer-f1", Tool.Codex)))
        val state = appState(view)
        val resting =
            state.copy(
                settings =
                    state.settings.copy(
                        presence =
                            mapOf(Tool.Codex to dawn.desktop.game.Presence.Rest),
                    ),
            )

        val caption = memberRows(resting, view, 0).first { it.tool == Tool.Codex }.caption

        assertTrue(words.fighting in caption, caption)
    }
}
