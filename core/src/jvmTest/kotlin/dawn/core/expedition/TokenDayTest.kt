package dawn.core.expedition

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY = 24 * HOUR
private const val DAILY = 2_000_000L

/** 늦게 읽은 기록과 시간대 변경의 정산. */
class TokenDayTest {
    private val start = install(1, listOf(Tool.Claude))

    private fun paid(state: dawn.core.game.GameState) =
        state.heroes
            .getValue(Tool.Claude)
            .paid.values
            .sum()

    @Test
    fun `하루 넘게 늦게 읽은 기록도 별빛을 준다`() {
        val state = live(start, Usage(emptyList()), NOW + 5 * DAY)
        val late = Usage(listOf(Spent(Tool.Claude, NOW + DAY, DAILY)))

        val after = advance(state, late, NOW + 5 * DAY + HOUR, expedition)

        assertEquals(100, paid(after))
    }

    @Test
    fun `새로 연결한 도구의 설치 뒤 옛 기록도 별빛을 준다`() {
        val state = live(start, Usage(emptyList()), NOW + 5 * DAY)
        val connected = Usage((1..3).map { Spent(Tool.Codex, NOW + it * DAY, DAILY) })

        val after = advance(state, connected, NOW + 5 * DAY + HOUR, expedition)

        assertEquals(300, paid(after))
    }

    @Test
    fun `시간대를 옮기면 날짜를 새 시간대로 나누고 두 번 주지 않는다`() {
        val first = Spent(Tool.Claude, NOW + 2 * HOUR, DAILY)
        val second = Spent(Tool.Claude, NOW + 30 * HOUR, DAILY)
        val east = advance(start, Usage(listOf(first), zoneOffset = 9 * HOUR), NOW + 3 * HOUR, expedition)

        val west = live(east, Usage(listOf(first, second), zoneOffset = -8 * HOUR), NOW + 31 * HOUR)

        assertEquals(-8 * HOUR, west.zones[Tool.Claude])
        assertEquals(setOf(TODAY - 1, TODAY), west.seen.getValue(Tool.Claude).keys)
        assertEquals(
            2 * DAILY,
            west.heroes
                .getValue(Tool.Claude)
                .tokens.values
                .sum(),
        )
    }
}
