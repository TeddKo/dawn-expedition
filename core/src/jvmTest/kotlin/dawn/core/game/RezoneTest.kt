package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class RezoneTest {
    private fun GameState.read(
        day: Long,
        total: Long,
        before: Long,
        zone: Long,
    ) = on(Settle(mapOf(Tool.Claude to ToolUsage(mapOf(day to total), before)), NOW + HOUR, zone))

    @Test
    fun `설치한 날 서쪽으로 옮겨도 토큰을 잃지 않는다`() {
        val state =
            firstRun(usedBefore = mapOf(Tool.Claude to 300L))
                .read(TODAY, 1_300, 300, 9 * HOUR)
                .read(TODAY - 1, 1_800, 300, -5 * HOUR)
                .read(TODAY - 1, 2_000, 300, -5 * HOUR)

        assertEquals(1_700, state.totalTokens())
    }
}
