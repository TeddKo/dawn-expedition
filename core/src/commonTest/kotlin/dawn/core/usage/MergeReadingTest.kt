package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals

private const val MINUTE = 60_000L
private const val RESET = 1_000 * MINUTE

class MergeReadingTest {
    private fun reading(
        used: Double,
        resetsAt: Long?,
        readAt: Long,
    ) = LimitReading(LimitId(Tool.Claude, LimitWindow.Session), used, resetsAt, readAt)

    private val previous = reading(used = 80.0, resetsAt = RESET, readAt = 10)

    @Test
    fun `처음 읽은 값은 그대로 쓴다`() {
        assertEquals(previous, mergeReading(null, previous))
    }

    @Test
    fun `같은 창에서는 사용률이 높은 값을 남긴다`() {
        for (shift in listOf(0, -5 * MINUTE, 5 * MINUTE)) {
            val idle = reading(used = 30.0, resetsAt = RESET + shift, readAt = 20)
            assertEquals(previous, mergeReading(previous, idle), "$shift")
            assertEquals(previous, mergeReading(idle, previous), "$shift")
        }
        val same = previous.copy(readAt = 20)
        assertEquals(same, mergeReading(previous, same))
    }

    @Test
    fun `리셋이 늦은 창은 사용률이 낮아도 새 값이다`() {
        val reset = reading(used = 1.0, resetsAt = RESET + 5 * MINUTE + 1, readAt = 20)
        assertEquals(reset, mergeReading(previous, reset))
        assertEquals(reset, mergeReading(reset, previous.copy(readAt = 30)))
    }

    @Test
    fun `리셋 시각이 없으면 새로 읽은 값을 쓴다`() {
        val unknown = reading(used = 1.0, resetsAt = null, readAt = 0)
        assertEquals(unknown, mergeReading(previous, unknown))
        assertEquals(previous, mergeReading(unknown, previous))
    }
}
