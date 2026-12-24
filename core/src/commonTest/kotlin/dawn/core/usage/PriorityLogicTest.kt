package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PriorityLogicTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val now = 1_000 * hour

    private fun reading(
        used: Double,
        resetsIn: Long?,
        window: LimitWindow = LimitWindow.Session,
        model: String? = null,
    ) = LimitReading(LimitId(Tool.Claude, window, model), used, resetsIn?.let { now + it }, readAt = now)

    @Test
    fun `창이 지난 시간으로 사용 속도를 잰다`() {
        val half = reading(60.0, resetsIn = 150 * min)
        val pace = paceOf(half, now)
        assertEquals(50.0, pace?.evenUsedPercent)
        assertEquals(120.0, pace?.projectedUsedPercent)
        assertEquals(now + 100 * min, pace?.runsOutAt)
        assertNull(paceOf(reading(40.0, resetsIn = 150 * min), now)?.runsOutAt)
    }

    @Test
    fun `창 초반이거나 리셋 시각이 없거나 다 썼으면 속도가 없다`() {
        assertNull(paceOf(reading(5.0, resetsIn = 298 * min), now))
        assertNull(paceOf(reading(5.0, resetsIn = null), now))
        assertNull(paceOf(reading(100.0, resetsIn = 150 * min), now))
        assertNull(paceOf(reading(60.0, resetsIn = 0), now))
    }

    @Test
    fun `곧 떨어질 것 남는 것 다 쓴 것 순서로 급한 것부터 고른다`() {
        val usedUpLater = reading(100.0, 2 * hour, model = "a")
        val usedUpSoon = reading(100.0, hour, model = "b")
        val unusedLater = reading(10.0, 24 * hour, LimitWindow.Weekly, "c")
        val unusedSoon = reading(49.0, 2 * hour, LimitWindow.Weekly, "d")
        val low = reading(70.0, 10 * min, model = "e")
        val fast = reading(60.0, 150 * min, model = "f")
        val items =
            prioritize(
                listOf(usedUpLater, unusedLater, low, usedUpSoon, unusedSoon, fast),
                Thresholds(),
                now,
            )
        assertEquals(listOf("e", "f", "d", "c", "b", "a"), items.map { it.reading.id.model })
        assertEquals(
            listOf(PriorityKind.RunningOut, PriorityKind.UseItOrLoseIt, PriorityKind.UsedUp),
            items.map { it.kind }.distinct(),
        )
        assertEquals(30, items.first().leftPercent)
        assertEquals(now + 100 * min, items[1].runsOutAt)
    }

    @Test
    fun `여유 있는 한도는 고르지 않는다`() {
        val calm =
            listOf(
                reading(10.0, hour),
                reading(10.0, 25 * hour, LimitWindow.Weekly),
                reading(50.0, hour, LimitWindow.Weekly),
                reading(10.0, -1, LimitWindow.Weekly),
                reading(10.0, null, LimitWindow.Weekly),
            )
        assertEquals(emptyList(), prioritize(calm, Thresholds(), now))
    }
}
