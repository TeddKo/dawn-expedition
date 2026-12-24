package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class BossGateTest {
    private fun GameState.hunt(stage: Int) =
        on(Collect(listOf(HuntPeriod(NOW, NOW + HOUR, 100, Tool.Claude, stage)), NOW + HOUR, 0))

    @Test
    fun `원정은 이기지 못한 지역 보스와 왕좌를 넘지 않는다`() {
        val start = firstRun()
        val lands = (20..120 step 20).toSet()

        assertEquals(20, start.hunt(200).stage)
        assertEquals(40, start.copy(cleared = setOf(20)).hunt(200).stage)
        assertEquals(120, start.copy(cleared = lands).hunt(200).stage)
        assertEquals(140, start.copy(cleared = lands, thrones = 1).hunt(200).stage)
    }
}
