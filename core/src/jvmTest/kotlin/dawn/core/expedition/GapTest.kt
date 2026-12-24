package dawn.core.expedition

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 24 * HOUR

/** 앱이 꺼졌거나 컴퓨터가 잔 공백, 그리고 시계가 어긋난 때. */
class GapTest {
    private val start = install(1, listOf(Tool.Claude))
    private val idle = Usage(emptyList())

    @Test
    fun `긴 공백의 시간 보상은 처음 12시간만 주고 지금으로 넘어간다`() {
        val half = advance(start, idle, NOW + 12 * HOUR, expedition)

        val month = advance(start, idle, NOW + 30 * DAY, expedition)

        assertEquals(half.gold, month.gold)
        assertEquals(half.stage, month.stage)
        assertEquals(half.tower, month.tower)
        assertEquals(half.keys, month.keys)
        assertEquals(half.hunts, month.hunts)
        assertEquals(NOW + 30 * DAY, month.march.at)
        assertEquals(NOW + 30 * DAY, month.collectedAt)
    }

    @Test
    fun `원정 기록이 없는 저장은 마지막 수령 시각부터 계산한다`() {
        val old = start.copy(collectedAt = NOW + 10 * DAY)

        val late = advance(old, idle, old.collectedAt + HOUR, expedition)
        val fresh = advance(start, idle, NOW + HOUR, expedition)

        assertEquals(fresh.hunts, late.hunts)
    }

    @Test
    fun `건너뛴 시간은 미궁 충전에 들지 않는다`() {
        val open = start.copy(stage = 41, labyrinths = 0, labyrinthAt = NOW)

        val after = advance(open, idle, NOW + 30 * DAY, expedition)

        assertEquals(0, after.labyrinthRuns)
        assertEquals(0, after.labyrinths)
    }

    @Test
    fun `긴 공백의 토큰 별빛과 리셋 꾸러미는 모두 준다`() {
        val usage =
            Usage(
                spent = (0 until 5).map { Spent(Tool.Claude, NOW + it * DAY + HOUR, 2_000_000) },
                ended = (1..5).map { EndedWindow(Tool.Claude, LimitWindow.Weekly, NOW + it * DAY) },
            )

        val jumped = advance(start, usage, NOW + 6 * DAY, expedition)
        val running = live(start, usage, NOW + 6 * DAY)

        assertEquals(running.heroes.getValue(Tool.Claude).paid, jumped.heroes.getValue(Tool.Claude).paid)
        assertEquals(
            500,
            jumped.heroes
                .getValue(Tool.Claude)
                .paid.values
                .sum(),
        )
        assertEquals(5, jumped.bundles.size)
    }

    @Test
    fun `3년 앞선 시계는 12시간만 주고 돌아와도 망가지지 않는다`() {
        val half = advance(start, idle, NOW + 12 * HOUR, expedition)

        val ahead = advance(start, idle, NOW + 3 * 365 * DAY + 37 * MINUTE + 13_000, expedition)
        val back = advance(ahead, idle, NOW + 12 * HOUR + 41 * MINUTE + 7_000, expedition)
        val later = advance(back, idle, NOW + 14 * HOUR + 41 * MINUTE, expedition)

        assertEquals(half.hunts, ahead.hunts)
        assertEquals(NOW + 12 * HOUR + 41 * MINUTE, back.march.at)
        assertTrue(later.gold > back.gold, "gold")
        assertTrue(later.labyrinthAt.let { it == null || it <= NOW + 15 * HOUR }, "labyrinth")
        assertTrue(later.leaderSince <= NOW + 15 * HOUR)
    }

    @Test
    fun `늦게 읽은 리셋 창의 꾸러미도 한 번 준다`() {
        val usage = Usage(emptyList(), ended = listOf(EndedWindow(Tool.Claude, LimitWindow.Weekly, NOW + HOUR)))
        val state = advance(start, idle, NOW + 10 * HOUR, expedition)

        val late = advance(state, usage, NOW + 11 * HOUR, expedition)
        val again = advance(late, usage, NOW + 12 * HOUR, expedition)

        assertEquals(1, late.bundles.size)
        assertEquals(1, again.bundles.size)
        assertEquals(late.tickets, again.tickets)
    }

    @Test
    fun `버린 꾸러미의 창은 다시 주지 않는다`() {
        val ended = (1..600).map { EndedWindow(Tool.Claude, LimitWindow.Session, NOW + it * 10 * MINUTE) }
        val usage = Usage(emptyList(), ended = ended)
        val state = live(start, usage, NOW + 5 * DAY)

        val without = live(state, idle, NOW + 6 * DAY)
        val again = live(state, usage, NOW + 6 * DAY)

        assertTrue(state.bundles.size <= 400, "bundles ${state.bundles.size}")
        assertEquals(without, again)
    }

    @Test
    fun `시계가 1분 뒤로 가도 쌓인 보상은 먼저 받는다`() {
        val state = advance(start, idle, NOW + 90 * MINUTE, expedition)

        val back = advance(state, idle, NOW + 89 * MINUTE, expedition)

        assertTrue(back.gold > state.gold, "${back.gold} ${state.gold}")
        assertTrue(back.march.pending.isEmpty())
    }
}
