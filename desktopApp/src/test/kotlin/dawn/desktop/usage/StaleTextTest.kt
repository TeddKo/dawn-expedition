package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.text.KoStrings
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MINUTE = 60_000L
private const val NOW = 1_000_000_000_000L

private fun ageText(
    reading: LimitReading,
    now: Long,
) = ageText(reading, now, KoStrings)

private fun coarseAgeText(
    reading: LimitReading,
    now: Long,
) = coarseAgeText(reading, now, KoStrings)

class StaleTextTest {
    private fun reading(minutesAgo: Long) =
        LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 10.0, NOW + MINUTE, NOW - minutesAgo * MINUTE)

    @Test
    fun `읽은 때를 알리고 한 시간이 넘으면 오래된 값이라고 씀`() {
        assertEquals("방금 갱신", ageText(reading(0), NOW))
        assertEquals("갱신 1시간 전", ageText(reading(60), NOW))
        assertEquals("갱신 2시간 5분 전, 오래된 값", ageText(reading(125), NOW))
        assertEquals("1시간 안의 값", coarseAgeText(reading(59), NOW))
        assertEquals("2시간 전의 오래된 값", coarseAgeText(reading(125), NOW))
        assertEquals("3일 전의 오래된 값", coarseAgeText(reading(3 * 24 * 60), NOW))
    }
}
