package dawn.core.expedition

import dawn.core.game.FirstRun
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.game.reduce
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val DAY = 24 * HOUR

private fun GameState.light() = heroes.values.sumOf { it.starlight }

class ReviewFixTest {
    private val idle = Usage(emptyList())

    @Test
    fun `서쪽 시간대로 옮겨도 설치 전 사용량은 세지 않는다`() {
        val content = expedition.game
        val seoul = 9 * HOUR
        // 현지 새벽 2시에 설치.
        val at = NOW + 17 * HOUR
        val installed =
            reduce(
                GameState(),
                FirstRun(
                    Tool.Claude,
                    1,
                    "a",
                    Gender.Undisclosed,
                    0,
                    content.jobs[1],
                    firstTraitCandidates(1, content).first(),
                    firstEggCandidates(1, Tool.Claude, content).first(),
                    at,
                    (at + seoul).floorDiv(DAY),
                    emptyMap(),
                ),
                content,
            )
        val before = Spent(Tool.Claude, at - 8 * HOUR, 100_000_000)
        val after = Spent(Tool.Claude, at + HOUR, 2_000_000)
        for (spent in listOf(listOf(before), listOf(before, after))) {
            var state = advance(installed, Usage(spent, zoneOffset = seoul), at + 10 * HOUR, expedition)
            val light = state.light()
            listOf(-8 * HOUR, -8 * HOUR, seoul, -1 * HOUR, seoul).forEachIndexed { i, zone ->
                state = advance(state, Usage(spent, zoneOffset = zone), at + (11 + i) * HOUR, expedition)
                assertEquals(light, state.light(), "${spent.size} ${zone / HOUR}")
            }
        }
    }

    @Test
    fun `시계를 앞뒤로 되풀이해 돌려도 같은 시간은 한 번만 지급한다`() {
        val start = install(1, listOf(Tool.Claude))
        val honest = advance(advance(start, idle, NOW + HOUR, expedition), idle, NOW + 2 * HOUR, expedition)
        var state = advance(start, idle, NOW + 2 * HOUR, expedition)
        repeat(60) {
            state = advance(state, idle, NOW + 2 * HOUR - MINUTE, expedition)
            state = advance(state, idle, NOW + 2 * HOUR, expedition)
        }

        assertEquals(honest.gold, state.gold)
        assertEquals(NOW + 2 * HOUR, state.march.at)
    }

    @Test
    fun `하루 넘게 되돌린 시계는 새 기준이 된다`() {
        val start = install(1, listOf(Tool.Claude))
        val ahead = advance(start, idle, NOW + 365 * DAY, expedition)
        val back = advance(ahead, idle, NOW + HOUR, expedition)

        assertEquals(NOW + HOUR, back.march.at)
        assertTrue(advance(back, idle, NOW + 2 * HOUR, expedition).gold > back.gold)
    }

    @Test
    fun `직접 도전은 낼 때마다 다른 시드로 싸운다`() {
        val start = install(1, listOf(Tool.Claude)).copy(stage = 100, tickets = 10, autoBoss = false)
        val first = challengeBoss(start, idle, NOW + HOUR, expedition)
        val second = challengeBoss(first, idle, NOW + HOUR, expedition)

        assertTrue(second.stage == 100 && second.losses == start.losses + 2)
        assertNotEquals(assertNotNull(first.march.replay).seed, assertNotNull(second.march.replay).seed)
        assertEquals(second, challengeBoss(first, idle, NOW + HOUR, expedition))
    }
}
