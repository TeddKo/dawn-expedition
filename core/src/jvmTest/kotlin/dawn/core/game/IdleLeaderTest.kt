package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class IdleLeaderTest {
    @Test
    fun `최근 사용량이 없으면 지금 원정대장이 계속 사냥한다`() {
        val state = twoHeroes()

        assertEquals(listOf(Fighter(Tool.Claude, true, 100)), fighters(state, emptyMap(), emptySet()))
        val always = state.on(SetFightMode(Tool.Codex, FightMode.Always))
        assertEquals(
            listOf(Fighter(Tool.Claude, true, 100), Fighter(Tool.Codex, false, 50)),
            fighters(always, emptyMap(), emptySet()),
        )
        assertEquals(
            emptyList(),
            fighters(state.copy(heroes = state.heroes - Tool.Codex), emptyMap(), setOf(Tool.Claude)),
        )
    }
}
