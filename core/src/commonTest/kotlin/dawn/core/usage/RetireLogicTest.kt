package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MINUTE = 60_000L
private const val NOW = 10_000 * MINUTE

class RetireLogicTest {
    private fun reading(
        used: Double,
        window: LimitWindow = LimitWindow.Session,
        resetsAt: Long? = NOW + 60 * MINUTE,
        model: String? = null,
        fullAt: Long? = NOW - 10 * MINUTE,
        tool: Tool = Tool.Claude,
    ) = LimitReading(LimitId(tool, window, model), used, resetsAt, NOW - MINUTE, fullAt)

    private fun retired(
        vararg readings: LimitReading,
        stop: LimitStop? = null,
        lastUsedAt: Long? = null,
    ) = retirementOf(Tool.Claude, readings.toList(), stop, lastUsedAt, NOW)

    private fun stop(
        at: Long = NOW - 10 * MINUTE,
        window: LimitWindow? = null,
        resetsAt: Long? = null,
    ) = LimitStop(Tool.Claude, at, window, resetsAt)

    @Test
    fun `공통 한도가 100퍼센트면 그 창이 리셋될 때까지 쉰다`() {
        assertEquals(Retirement(LimitWindow.Session, NOW + 60 * MINUTE), retired(reading(100.0)))
        assertNull(retired(reading(99.9, fullAt = null)))
        assertNull(retired(reading(100.0, resetsAt = NOW)))
        assertNull(retired(reading(100.0, model = "spark")))
        assertNull(retired(reading(100.0, tool = Tool.Codex)))
        assertNull(retired())
    }

    @Test
    fun `원인이 여럿이면 가장 늦게 끝나는 쪽을 따른다`() {
        val weekly = reading(100.0, LimitWindow.Weekly, resetsAt = NOW + 600 * MINUTE)
        assertEquals(Retirement(LimitWindow.Weekly, NOW + 600 * MINUTE), retired(reading(100.0), weekly))
        assertEquals(
            Retirement(LimitWindow.Weekly, NOW + 900 * MINUTE),
            retired(reading(100.0), stop = stop(window = LimitWindow.Weekly, resetsAt = NOW + 900 * MINUTE)),
        )
    }

    @Test
    fun `거절 기록은 리셋 전까지만 원인이다`() {
        assertEquals(
            Retirement(LimitWindow.Weekly, NOW + MINUTE),
            retired(stop = stop(window = LimitWindow.Weekly, resetsAt = NOW + MINUTE)),
        )
        assertNull(retired(stop = stop(resetsAt = NOW)))
        assertNull(retirementOf(Tool.Codex, emptyList(), stop(), null, NOW))
    }

    @Test
    fun `리셋 시각 없는 거절은 다 쓴 한도의 리셋을 따르고 없으면 다시 쓸 때까지다`() {
        val weekly = reading(100.0, LimitWindow.Weekly, resetsAt = NOW + 600 * MINUTE)
        assertEquals(Retirement(LimitWindow.Weekly, NOW + 600 * MINUTE), retired(weekly, stop = stop()))
        assertEquals(Retirement(LimitWindow.Session, null), retired(stop = stop()))
        assertEquals(Retirement(LimitWindow.Session, null), retired(reading(40.0, fullAt = null), stop = stop()))
        assertNull(retired(reading(100.0, resetsAt = NOW - MINUTE), stop = stop()))
    }

    @Test
    fun `리셋 시각 없는 거절은 7일이 지나면 원인이 아니다`() {
        val week = 7 * 24 * 60 * MINUTE
        assertEquals(Retirement(LimitWindow.Session, null), retired(stop = stop(at = NOW - week + 1)))
        assertNull(retired(stop = stop(at = NOW - week)))
    }

    @Test
    fun `모델 전용 한도만 다 썼으면 창을 모르는 거절로 쉬지 않는다`() {
        val model = reading(100.0, model = "spark")
        assertNull(retired(model, reading(40.0, fullAt = null), stop = stop()))
        assertEquals(LimitWindow.Session, retired(model, reading(100.0), stop = stop())?.window)
        assertEquals(LimitWindow.Session, retired(model.copy(resetsAt = NOW), stop = stop())?.window)
    }

    @Test
    fun `거절이나 100퍼센트 뒤 2분이 지나 토큰이 기록되면 돌아온다`() {
        val full = reading(100.0)
        assertEquals(LimitWindow.Session, retired(full, lastUsedAt = NOW - 8 * MINUTE)?.window)
        assertNull(retired(full, lastUsedAt = NOW - 8 * MINUTE + 1))
        assertNull(retired(stop = stop(), lastUsedAt = NOW))
        val later = stop(at = NOW - 3 * MINUTE)
        assertEquals(LimitWindow.Session, retired(full, stop = later, lastUsedAt = NOW - 5 * MINUTE)?.window)
    }

    @Test
    fun `처음 100퍼센트를 읽은 시각은 같은 창에서 유지한다`() {
        val first = withFullAt(null, reading(100.0, fullAt = null))
        assertEquals(NOW - MINUTE, first.fullAt)
        val again = reading(101.0, resetsAt = NOW + 63 * MINUTE, fullAt = null).copy(readAt = NOW)
        assertEquals(NOW - MINUTE, withFullAt(first, again).fullAt)
        val nextWindow = again.copy(resetsAt = NOW + 400 * MINUTE)
        assertEquals(NOW, withFullAt(first, nextWindow).fullAt)
        assertEquals(NOW, withFullAt(first.copy(usedPercent = 80.0), again).fullAt)
        assertNull(withFullAt(first, again.copy(usedPercent = 99.0, fullAt = 1)).fullAt)
    }
}
