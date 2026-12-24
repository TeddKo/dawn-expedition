package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val NOW = 1_000_000_000_000L

class StaleLimitsTest {
    private fun reading(
        readAgo: Long,
        resetsIn: Long,
        used: Double = 100.0,
        tool: Tool = Tool.Claude,
    ) = LimitReading(LimitId(tool, LimitWindow.Session), used, NOW + resetsIn, NOW - readAgo)

    private fun retirement(
        vararg readings: LimitReading,
        lastUsedAt: Long = NOW - 3 * 60 * MINUTE,
        stop: LimitStop? = null,
        now: Long = NOW,
    ) = retirementOf(Tool.Claude, readings.toList(), stop, lastUsedAt, now)

    @Test
    fun `한 시간이 넘으면 오래된 값이다`() {
        assertFalse(reading(60 * MINUTE, MINUTE).stale(NOW))
        assertTrue(reading(60 * MINUTE + 1, MINUTE).stale(NOW))
    }

    @Test
    fun `리셋이 지난 오래된 Claude 값으로는 기력을 채우지 않는다`() {
        val choice = LimitChoice(LimitWindow.Session)
        val old = reading(120 * MINUTE, -MINUTE)
        assertNull(healthOf(choice, Tool.Claude, listOf(old), Thresholds(), NOW))
        val fresh = reading(MINUTE, -MINUTE)
        assertEquals(100, healthOf(choice, Tool.Claude, listOf(fresh), Thresholds(), NOW)?.leftPercent)
        val codex = reading(120 * MINUTE, -MINUTE, tool = Tool.Codex)
        assertEquals(100, healthOf(choice, Tool.Codex, listOf(codex), Thresholds(), NOW)?.leftPercent)
    }

    @Test
    fun `리셋이 지난 오래된 값은 먼저 볼 것과 알림에서 뺀다`() {
        val old = reading(120 * MINUTE, -MINUTE)
        assertEquals(emptyList(), prioritize(listOf(old), Thresholds(), NOW))
        assertEquals(emptyList(), newAlerts(listOf(old), AlertKind.entries.toSet(), emptySet(), Thresholds(), NOW))
    }

    @Test
    fun `리셋이 지난 값으로는 값이 아무리 오래돼도 쉬게 하지 않는다`() {
        val week = 7 * 24 * 60 * MINUTE
        assertNull(retirement(reading(120 * MINUTE, -MINUTE)))
        assertNull(retirement(reading(2 * week, -week)))
    }

    @Test
    fun `쉬던 캐릭터는 리셋 시각이 지나면 스스로 돌아온다`() {
        val old = reading(120 * MINUTE, MINUTE)
        assertEquals(Retirement(LimitWindow.Session, NOW + MINUTE), retirement(old))
        assertNull(retirement(old, now = NOW + MINUTE))
    }

    @Test
    fun `오래된 값도 리셋 시각이 남아 있으면 쉬게 한다`() {
        val old = reading(10 * 24 * 60 * MINUTE, MINUTE)
        assertEquals(
            Retirement(LimitWindow.Session, NOW + MINUTE),
            retirement(old, lastUsedAt = old.readAt - MINUTE),
        )
    }

    @Test
    fun `리셋 시각을 모르는 거절은 다시 쓰면 돌아온다`() {
        val stop = LimitStop(Tool.Claude, NOW - 60 * MINUTE)
        assertEquals(Retirement(LimitWindow.Session, null), retirement(stop = stop))
        assertNull(retirement(stop = stop, lastUsedAt = NOW))
    }
}
