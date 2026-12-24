package dawn.core.expedition

import dawn.core.game.FightMode
import dawn.core.game.SetFightMode
import dawn.core.game.reduce
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 싸울 캐릭터가 없는 때. */
class NoFighterTest {
    private val start =
        install(1, listOf(Tool.Claude)).let {
            it.copy(
                stage = 41,
                keys = 1,
                tickets = 3,
                labyrinths = 1,
                labyrinthAt = NOW,
                training = 100,
                companions = listOf(it.heroes.getValue(Tool.Claude).mainPet, null),
            )
        }
    private val retired = Usage(emptyList(), rests = listOf(Rest(Tool.Claude, 0, Long.MAX_VALUE)))

    @Test
    fun `모두 리타이어하면 동료도 싸우지 않고 원정 속도가 0이다`() {
        val after = advance(start, retired, NOW + 3 * HOUR, expedition)

        assertNull(after.march.replay)
        assertEquals(start.stage, after.stage)
        assertEquals(start.tower, after.tower)
        assertEquals(start.hunts, after.hunts)
        assertTrue(teamOf(start, emptyList(), expedition).isEmpty())
    }

    @Test
    fun `모두 쉬게 해도 싸움이 없다`() {
        val resting = reduce(start, SetFightMode(Tool.Claude, FightMode.Rest), expedition.game)

        val after = advance(resting, Usage(emptyList()), NOW + 3 * HOUR, expedition)

        assertNull(after.march.replay)
        assertEquals(resting.hunts, after.hunts)
    }
}
