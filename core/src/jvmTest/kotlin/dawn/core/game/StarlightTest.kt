package dawn.core.game

import dawn.core.usage.Tool
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StarlightTest {
    @Test
    fun `별빛은 하루 성장 토큰의 제곱근에 비례한다`() {
        val tokens = listOf(0L, 200_000L, 2_000_000L, 50_000_000L)

        assertEquals(listOf(0, 32, 100, 500), tokens.map { starlightOf(it, content) })
    }

    @Test
    fun `설치 전 사용량은 성장에 넣지 않는다`() {
        val state =
            firstRun(usedBefore = mapOf(Tool.Claude to 1_000_000L))
                .settle(Tool.Claude to mapOf(TODAY - 1 to 9_000_000L, TODAY to 3_000_000L))

        assertEquals(mapOf(TODAY to 2_000_000L), state.hero(Tool.Claude).tokens)
        assertEquals(100, state.hero(Tool.Claude).starlight)
    }

    @Test
    fun `꺼진 동안의 사용량은 날마다 따로 정확히 한 번 정산된다`() {
        val usage = Tool.Claude to (1L..5L).associate { TODAY + it to 2_000_000L }
        val once = firstRun().settle(usage, now = NOW + 9 * DAY_MILLIS)

        assertEquals(500, once.hero(Tool.Claude).starlight)
        assertEquals(once, once.settle(usage, now = NOW + 9 * DAY_MILLIS))
        assertTrue(once.hero(Tool.Claude).eggs > 1)
        assertEquals(listOf(10, 0), listOf(once.tickets, once.ticketProgress))
    }

    @Test
    fun `값이 줄어도 회수하지 않고 다시 늘어도 두 번 주지 않는다`() {
        val full = Tool.Claude to mapOf(TODAY to 2_000_000L)
        val state = firstRun().settle(full)
        val again = state.settle(Tool.Claude to mapOf(TODAY to 1_000L)).settle(full)

        assertEquals(state, again)
    }

    @Test
    fun `캐릭터가 없는 도구의 토큰은 원정대장이 받고 나중에 옮기지 않는다`() {
        val before = firstRun().settle(Tool.Codex to mapOf(TODAY to 2_000_000L))
        val after = before.createHero(Tool.Codex).settle(Tool.Codex to mapOf(TODAY to 4_000_000L))

        assertEquals(100, before.hero(Tool.Claude).starlight)
        assertEquals(100, after.hero(Tool.Claude).starlight)
        assertEquals(mapOf(TODAY to 2_000_000L), after.hero(Tool.Codex).tokens)
    }

    @Test
    fun `도구가 둘이어도 토큰이 겹쳐 들어가지 않고 사라지지 않는다`() {
        repeat(300) { seed ->
            val random = Random(seed)
            var state = if (random.nextBoolean()) twoHeroes(seed.toLong()) else firstRun(seed.toLong())
            val totals = mutableMapOf<Pair<Tool, Long>, Long>()
            var paid = 0L
            repeat(30) {
                val tool = Tool.entries[random.nextInt(Tool.entries.size)]
                val day = TODAY + random.nextInt(4)
                totals[tool to day] = (totals[tool to day] ?: 0) + random.nextLong(5_000_000)
                val usage =
                    totals.entries
                        .groupBy { it.key.first }
                        .mapValues { (_, days) -> days.associate { it.key.second to it.value } }
                val now = NOW + it * HOUR
                if (random.nextInt(5) == 0) state = state.on(Activity(now, mapOf(tool to 1L), emptySet()))
                state = state.settle(*usage.toList().toTypedArray(), now = NOW + it * HOUR)
                if (random.nextInt(8) == 0 && it > 0) state = state.createHero(Tool.Codex)

                assertEquals(state, state.settle(*usage.toList().toTypedArray(), now = NOW + it * HOUR), "seed $seed")
                assertEquals(totals.values.sum(), state.totalTokens(), "seed $seed")
                val light = state.heroes.values.sumOf { hero -> hero.starlight }
                assertTrue(light >= paid)
                paid = light
                state.heroes.values.forEach { hero ->
                    assertEquals(
                        hero.tokens.keys
                            .sumOf { d -> hero.paid[d] ?: 0 }
                            .toLong(),
                        hero.starlight,
                    )
                    hero.tokens.forEach { (d, t) -> assertEquals(starlightOf(t, content), hero.paid[d] ?: 0) }
                }
            }
        }
    }

    @Test
    fun `메인 환수는 별빛만큼 동료 둘은 0점4씩 경험치를 받는다`() {
        val start = firstRun().copy(stage = 15)
        val extra =
            content.species
                .map { it.key }
                .filterNot { it in start.pets }
                .take(2)
        val team =
            start
                .copy(pets = start.pets + extra.associateWith { Pet(it, content.natures.first(), true, false) })
                .on(SetCompanion(0, extra[0]))
                .on(SetCompanion(1, extra[1]))
                .settle(Tool.Claude to mapOf(TODAY to 200_000L))
        val main = team.hero(Tool.Claude).mainPet

        assertEquals(320, team.pets.getValue(main).xpTenths)
        extra.forEach { assertEquals(128, team.pets.getValue(it).xpTenths) }
    }

    @Test
    fun `설치한 날 처음 읽힌 도구의 설치 전 사용량은 기준값으로 뺀다`() {
        val late =
            firstRun().on(
                Settle(
                    mapOf(Tool.Codex to ToolUsage(mapOf(TODAY to 9_000_000L), beforeInstall = 7_000_000L)),
                    NOW + HOUR,
                    zoneOffset = 0,
                ),
            )

        assertEquals(mapOf(TODAY to 2_000_000L), late.hero(Tool.Claude).tokens)
    }

    @Test
    fun `시간대가 바뀐 정산의 새 토큰도 한 번만 지급한다`() {
        val first = firstRun().settle(Tool.Claude to mapOf(TODAY to 2_000_000L, TODAY + 1 to 1_000_000L))
        val moved = Tool.Claude to mapOf(TODAY to 500_000L, TODAY + 1 to 4_500_000L)
        val shifted = first.settle(moved, zoneOffset = 9 * HOUR)

        assertEquals(5_000_000L, shifted.totalTokens())
        assertEquals(shifted, shifted.settle(moved, zoneOffset = 9 * HOUR))
        assertEquals(
            5_000_000L,
            shifted.settle(Tool.Claude to mapOf(TODAY to 2_000_000L, TODAY + 1 to 3_000_000L)).totalTokens(),
        )
    }

    @Test
    fun `시간대가 바뀌어 날짜가 밀려도 같은 사용량을 두 번 주지 않는다`() {
        val first = firstRun().settle(Tool.Claude to mapOf(TODAY + 1 to 2_000_000L))
        val moved = mapOf(TODAY + 2 to 2_000_000L)
        val shifted = first.settle(Tool.Claude to moved, zoneOffset = 9 * HOUR)
        val back = shifted.settle(Tool.Claude to mapOf(TODAY + 1 to 2_000_000L))

        assertEquals(first.heroes, shifted.heroes)
        assertEquals(first.heroes, back.heroes)
        assertEquals(
            first.hero(Tool.Claude).starlight + 100,
            back.settle(Tool.Claude to mapOf(TODAY + 3 to 2_000_000L)).hero(Tool.Claude).starlight,
        )
    }
}
