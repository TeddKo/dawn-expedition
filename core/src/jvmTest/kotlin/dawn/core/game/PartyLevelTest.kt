package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PartyLevelTest {
    @Test
    fun `일터와 마을, 마물 상한은 원정대에서 가장 높은 레벨로 연다`() {
        val base = twoHeroes()
        val strong = base.hero(Tool.Codex).copy(xp = 1e4)
        val state = base.copy(heroes = base.heroes + (Tool.Codex to strong), leader = Tool.Claude)
        val beast = Beast(1, content.beasts.first().key, 3, xp = 1e9)

        assertTrue(jobSlots(state, content) > 0)
        assertNotNull(facilityCost(state, Facility.Mine, content))
        assertEquals(heroLevel(state, Tool.Codex, content), beastLevel(state, beast, content))
    }
}
