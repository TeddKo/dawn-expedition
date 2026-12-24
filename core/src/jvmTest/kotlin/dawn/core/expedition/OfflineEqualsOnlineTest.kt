package dawn.core.expedition

import dawn.core.game.GameState
import dawn.core.game.SaveRead
import dawn.core.game.encodeSave
import dawn.core.game.readSave
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * MINUTE
private const val END = NOW + 30 * DAY
private const val ZONE_CHANGE = NOW + 11 * DAY + 7 * 60 * MINUTE

/** 30일을 나누어 계산해도 한 번에 계산한 것과 같은지. 시간대는 [ZONE_CHANGE]에 한 번 바뀜. */
class OfflineEqualsOnlineTest {
    private class World(
        val seed: Long,
        tools: List<Tool>,
    ) {
        val start = install(seed, tools)
        private val base =
            randomUsage(seed, days = 30, daily = 8_000_000, tools = tools).copy(
                rests =
                    tools.flatMapIndexed { i, tool ->
                        (i until 30 step 3).map {
                            Rest(tool, NOW + it * DAY + 10 * 60 * MINUTE, NOW + it * DAY + 17 * 60 * MINUTE)
                        }
                    },
                ended = (1..90).map { EndedWindow(tools.last(), LimitWindow.Session, NOW + it * DAY / 3 - MINUTE) },
                zoneOffset = 9 * 60 * MINUTE,
            )

        fun usageAt(now: Long) = if (now <= ZONE_CHANGE) base else base.copy(zoneOffset = -8 * 60 * MINUTE)

        /** 12시간마다 한 번 접속한 것. */
        fun offline(): GameState = live(live(start, usageAt(ZONE_CHANGE), ZONE_CHANGE), usageAt(END), END)
    }

    private fun restart(state: GameState): GameState = assertIs<SaveRead.Loaded>(readSave(encodeSave(state))).state

    private fun check(
        seed: Long,
        tools: List<Tool>,
    ) {
        val world = World(seed, tools)
        val whole = world.offline()

        var online = world.start
        for (now in NOW + MINUTE..END step MINUTE) online = advance(online, world.usageAt(now), now, expedition)
        assertEquals(whole, online, "매분")

        val random = WorldRandom(seed, "restart")
        var restarted = world.start
        var now = NOW
        while (now < END) {
            var next = minOf(END, now + 1 + random.below(1_440) * MINUTE / 2)
            if (ZONE_CHANGE in now + 1 until next) next = ZONE_CHANGE
            now = next
            restarted = restart(advance(restarted, world.usageAt(now), now, expedition))
        }
        assertEquals(whole, restarted, "재시작")
        assertTrue(whole.stage > 100 && whole.heroes.size == tools.size, "stage ${whole.stage}")
    }

    @Test
    fun `늦게 도착한 기록도 별빛은 같다`() {
        val tools = listOf(Tool.Claude, Tool.Codex)
        val start = install(13, tools)
        val usage = randomUsage(13, days = 10, daily = 8_000_000, tools = tools)
        val delay = 2 * DAY + 37 * MINUTE

        var late = start
        for (now in NOW + 7 * HOUR..NOW + 13 * DAY step 7 * HOUR) {
            late = advance(late, Usage(usage.spent.filter { it.at + delay <= now }), now, expedition)
        }
        val whole = live(start, usage, NOW + 13 * DAY)

        for (tool in tools) {
            assertEquals(whole.heroes.getValue(tool).paid, late.heroes.getValue(tool).paid)
            assertEquals(whole.heroes.getValue(tool).starlight, late.heroes.getValue(tool).starlight)
        }
    }

    @Test
    fun `도구 둘의 30일은 매분 접속과 재시작을 거쳐도 같다`() = check(11, listOf(Tool.Claude, Tool.Codex))

    @Test
    fun `도구 셋의 30일은 매분 접속과 재시작을 거쳐도 같다`() = check(12, Tool.entries.take(3))
}
