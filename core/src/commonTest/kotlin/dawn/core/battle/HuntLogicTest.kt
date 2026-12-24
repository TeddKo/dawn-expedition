package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals

class HuntLogicTest {
    private val team = listOf(unit("a", Side.Ally))

    private fun enemies(stage: Int) =
        listOf(unit("e", Side.Enemy, hp = 100L * stage, attack = if (stage < 8) 1 else 100_000))

    @Test
    fun `20번 미리 싸워 12번 이상 이기면 도전`() {
        assertEquals(20, rehearse(team, enemies(1), seed = 1))
        assertEquals(0, rehearse(team, enemies(20), seed = 1))
    }
}
