package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class UnsharedGoldTest {
    @Test
    fun `나누지 않은 비율의 골드는 거듭 배분해도 남는다`() {
        val start = firstRun().copy(gold = 1000.0, split = mapOf(Sink.Village to 0.5))
        var state = start
        repeat(5) { state = state.on(AutoSpend) }

        assertEquals(500.0, state.purses[Sink.Village] ?: 0.0, 1e-6)
        state = state.copy(gold = state.gold + 100).on(AutoSpend)
        assertEquals(550.0, state.purses[Sink.Village] ?: 0.0, 1e-6)
    }
}
