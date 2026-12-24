package dawn.core.expedition

import dawn.core.game.FightMode
import dawn.core.game.FirstRun
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.SetFightMode
import dawn.core.game.decodeSave
import dawn.core.game.encodeSave
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.game.reduce
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

private const val DAY = 24 * 60 * MINUTE

class ExpeditionTest {
    @Test
    fun `매분 접속과 한 번의 접속은 같은 상태다`() {
        for (seed in 1L..3L) {
            val usage = randomUsage(seed, days = 3, daily = 5_000_000, tools = Tool.entries)
            val start = install(seed, Tool.entries)
            var online = start
            for (minute in 1..3 * 24 * 60) online = advance(online, usage, NOW + minute * MINUTE, expedition)

            assertEquals(live(start, usage, NOW + 3 * DAY), online)
        }
    }

    @Test
    fun `아무 간격으로 나눠 접속해도 30일 뒤 상태가 같다`() {
        val base = randomUsage(7, days = 30, daily = 20_000_000, tools = Tool.entries)
        val usage =
            base.copy(
                rests = (0 until 30).map { Rest(Tool.Codex, NOW + it * DAY + DAY / 2, NOW + it * DAY + DAY * 3 / 4) },
                ended = (1..90).map { EndedWindow(Tool.Claude, LimitWindow.Session, NOW + it * DAY / 3 - MINUTE) },
            )
        val start = install(7, Tool.entries)
        val random = WorldRandom(7, "steps")
        var split = start
        var now = NOW
        while (now < NOW + 30 * DAY) {
            now = minOf(NOW + 30 * DAY, now + 1 + random.below(600) * MINUTE / 2)
            split = advance(split, usage, now, expedition)
        }

        val whole = live(start, usage, NOW + 30 * DAY)

        assertEquals(whole, split)
        assertEquals(whole, decodeSave(encodeSave(whole)))
        assertTrue(whole.stage > 100, "stage ${whole.stage}")
        assertTrue(whole.tower > 0 && whole.pets.size > 3 && whole.dungeons.isNotEmpty())
    }

    @Test
    fun `꺼 둔 30일은 12시간만 계산해 짧고 평소의 1분은 더 짧다`() {
        val usage = randomUsage(3, days = 31, daily = 10_000_000, tools = Tool.entries)
        val start = install(3, Tool.entries)
        advance(start, usage, NOW + DAY, expedition)

        val (state, offline) = measureTimedValue { advance(start, usage, NOW + 30 * DAY, expedition) }
        var next = state
        val steps =
            (1..240)
                .map { minute ->
                    measureTime { next = advance(next, usage, NOW + 30 * DAY + minute * MINUTE, expedition) }
                }.sorted()

        // 느린 CI 기계에서도 흔들리지 않게 개발 기계의 10배를 한도로 둠. 잰 값은 출력.
        println("offline=$offline median=${steps[120]} p95=${steps[228]} max=${steps.last()}")
        assertTrue(offline.inWholeMilliseconds < 20_000, "offline $offline")
        assertTrue(steps[228].inWholeMilliseconds < 100, "p95 ${steps[228]}")
    }

    @Test
    fun `토큰이 없으면 첫 지역 보스 앞에서 멈추고 전투를 다시 계산하지 않는다`() {
        val start = install(1, listOf(Tool.Claude))
        val idle = Usage(emptyList())

        val week = live(start, idle, NOW + 20 * DAY)
        val later = advance(week, idle, NOW + 20 * DAY + 5 * MINUTE, expedition)

        assertEquals(20, week.stage)
        assertTrue(week.tower > 0, "tower ${week.tower}")
        assertTrue(week.beasts.isNotEmpty())
        assertEquals(week.march.replay, later.march.replay)
    }

    @Test
    fun `모두 리타이어하면 원정이 멈춘다`() {
        val start = install(1, listOf(Tool.Claude))
        val resting = Usage(emptyList(), rests = listOf(Rest(Tool.Claude, 0, Long.MAX_VALUE)))

        val after = advance(start, resting, NOW + DAY, expedition)

        assertEquals(1, after.stage)
        assertEquals(start.gold, after.gold)
    }

    @Test
    fun `화면 요약은 지금 위치와 다시 볼 전투와 그 뒤의 일을 담는다`() {
        val usage = randomUsage(5, days = 2, daily = 8_000_000, tools = Tool.entries)
        val start =
            install(
                5,
                Tool.entries,
            ).let { reduce(it, SetFightMode(Tool.Codex, FightMode.Always), expedition.game) }
        val state = live(start, usage, NOW + 2 * DAY)

        val screen = screen(state, usage, NOW + 2 * DAY, NOW + DAY, expedition)

        assertEquals(state.stage, screen.stage)
        assertEquals((state.stage - 1) / 20 % 6, screen.land)
        assertTrue(screen.fighters.any { it.tool == Tool.Codex })
        val replay = assertNotNull(screen.replay)
        assertEquals(state.march.defeat, replay.fight().reason)
        assertTrue(screen.notes.all { it.at > NOW + DAY })
    }

    @Test
    fun `시계가 뒤로 가면 지급하지 않고 하루 넘게 돌렸을 때만 기준 시각을 옮긴다`() {
        val start = install(1, listOf(Tool.Claude))
        val state = advance(start, Usage(emptyList()), NOW + DAY + 17 * MINUTE + 9_000, expedition)

        val back = advance(state, Usage(emptyList()), NOW + DAY / 2 + 33 * MINUTE, expedition)

        assertEquals(state.stage, back.stage)
        assertEquals(state.gold, back.gold)
        assertEquals(state.march.at, back.march.at)
        val far = advance(state, Usage(emptyList()), NOW - DAY, expedition)
        assertEquals(state.gold, far.gold)
        assertEquals(NOW - DAY, far.march.at)
    }
}
