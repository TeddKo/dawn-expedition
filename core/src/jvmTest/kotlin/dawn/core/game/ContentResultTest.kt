package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val WEEK = 7 * DAY_MILLIS

private fun at(
    stage: Int,
    tickets: Int = 0,
) = firstRun().copy(stage = stage, tickets = tickets)

private fun GameState.win(
    stage: Int,
    now: Long = NOW,
) = on(StageResult(stage, true, now))

class ContentResultTest {
    @Test
    fun `스테이지를 이기면 다음으로 가고 지면 그대로다`() {
        assertEquals(4, at(3).win(3).stage)
        assertEquals(at(3), at(3).on(StageResult(3, false, NOW)))
        assertEquals(at(3), at(3).win(4))
    }

    @Test
    fun `중간보스 첫 처치는 한 번만 보상한다`() {
        val boss = content.midBosses.first()
        val once = at(10).win(10)

        assertEquals(11, once.stage)
        assertEquals(100, once.shards)
        assertEquals(5, once.bossTokens[boss])
        assertEquals(listOf(Grade.Rare), once.bag.values.map { it.grade })
        assertEquals(once, once.win(10))
    }

    @Test
    fun `다음 난이도의 같은 보스는 장비와 증표만 다시 준다`() {
        val again = at(10).win(10).copy(stage = 130).win(130)

        assertEquals(100, again.shards)
        assertEquals(10, again.bossTokens[content.midBosses.first()])
        assertEquals(2, again.bag.size)
    }

    @Test
    fun `지역 보스는 도전권이 있어야 하고 첫 승리는 돌려받고 지면 잃는다`() {
        assertEquals(at(20), at(20).win(20))

        val lost = at(20, tickets = 2).on(StageResult(20, false, NOW))
        val won = lost.win(20)

        assertEquals(1, lost.tickets)
        assertEquals(20, lost.stage)
        assertEquals(1, won.tickets)
        assertEquals(21, won.stage)
        assertEquals(300, won.shards)
        assertEquals(listOf(Grade.Epic), won.bag.values.map { it.grade })
    }

    @Test
    fun `이긴 보스는 도전권 한 장으로 다시 싸워 증표 하나를 얻는다`() {
        val boss = content.landBosses.first()
        val won = at(20, tickets = 3).win(20)
        val again = won.on(BossRematch(boss, true))

        assertEquals(2, again.tickets)
        assertEquals(6, again.bossTokens[boss])
        assertEquals(2, won.on(BossRematch(boss, false)).tickets)
        assertEquals(won, won.on(BossRematch(content.landBosses.last(), true)))
    }

    @Test
    fun `재도전 특성은 진 도전권을 가끔 돌려준다`() {
        var state = at(20, tickets = 1).withTrait("재도전")
        var kept = 0
        repeat(200) {
            state = state.copy(tickets = 1).on(StageResult(20, false, NOW))
            kept += state.tickets
        }

        assertTrue(kept in 30..70, "$kept")
    }

    @Test
    fun `밤의 왕좌는 관문을 차례로 저장하고 마지막 관문이 다음 난이도를 연다`() {
        val ready = at(120, tickets = 1).win(120)

        assertEquals(120, ready.stage)
        assertEquals(ready, ready.on(ThroneResult(2, true)))

        val two = ready.on(ThroneResult(1, true)).on(ThroneResult(2, true))
        val done = two.on(ThroneResult(3, true))

        assertEquals(2, two.gates)
        assertEquals(121, done.stage)
        assertEquals(1, done.thrones)
        assertEquals(0, done.gates)
        assertEquals(1, done.bag.values.count { it.grade == Grade.Legendary })
        assertEquals(done, done.on(ThroneResult(1, true)))
    }

    @Test
    fun `탑은 다음 층만 오르고 열 층마다 유물과 별조각을 한 번 준다`() {
        var state = at(11)
        assertEquals(state, state.on(TowerCleared(2)))
        (1..100).forEach { state = state.on(TowerCleared(it)) }

        assertEquals(100, state.tower)
        assertEquals(10, state.relics)
        assertEquals(2000, state.shards)
        assertEquals(state, state.on(TowerCleared(100)))
        assertEquals(at(10), at(10).on(TowerCleared(1)))
    }

    @Test
    fun `열쇠는 8시간마다 9개까지 쌓이고 가득 차면 좋아하는 던전에 자동으로 쓴다`() {
        val start = at(21)

        assertEquals(1, start.collect(NOW + 8 * HOUR).keys)
        assertEquals(30, start.collect(NOW + 10 * DAY_MILLIS).keys)
        assertEquals(0, start.collect(NOW + 10 * DAY_MILLIS).dungeonRuns)
        assertEquals(0, start.collect(NOW + 8 * HOUR, speedPercent = 50).keys)
        assertEquals(0, at(20).collect(NOW + 10 * DAY_MILLIS).keys)

        val cleared =
            start
                .copy(dungeons = setOf(Dungeon.Library))
                .on(SetFavoriteDungeon(Dungeon.Library))
                .collect(NOW + 5 * DAY_MILLIS)

        assertEquals(9, cleared.keys)
        assertEquals(6, cleared.dungeonRuns)
        assertEquals(6.0, cleared.books)
    }

    @Test
    fun `던전은 이긴 때만 열쇠를 쓰고 골드, 강화석과 장비, 스킬 책을 준다`() {
        val start = at(21).copy(keys = 3)
        val gold = start.on(DungeonResult(Dungeon.Gold, true))
        val forge = start.on(DungeonResult(Dungeon.Forge, true))
        val library = start.on(DungeonResult(Dungeon.Library, true))

        assertEquals(goldPerHour(start, content) * 2, gold.gold, 1e-6)
        assertEquals(10, forge.stones)
        assertEquals(1, forge.bag.size)
        assertEquals(1.0, library.books)
        assertEquals(listOf(2, 2, 2), listOf(gold.keys, forge.keys, library.keys))
        assertEquals(setOf(Dungeon.Gold), gold.dungeons)
        assertEquals(start, start.on(DungeonResult(Dungeon.Gold, false)))
    }

    @Test
    fun `미궁은 주 1회분이 3회분까지 쌓이고 룬과 별조각을 준다`() {
        val open = at(40, tickets = 1).win(40)
        assertEquals(1, open.labyrinths)

        val done = open.on(LabyrinthFinished(true, NOW))
        assertEquals(0, done.labyrinths)
        assertEquals(1, done.runes.size)
        assertEquals(open.shards + 100, done.shards)
        assertEquals(done, done.on(LabyrinthFinished(true, NOW + DAY_MILLIS)))
        assertEquals(1, done.collect(NOW + WEEK).labyrinths)
        assertEquals(3, done.collect(NOW + 9 * WEEK).labyrinths)
    }

    @Test
    fun `야간 경비는 가끔 잃어버린 물건을 주워 온다`() {
        val watch = guard()
        val after = (1..10).fold(watch) { state, day -> state.collect(NOW + day * 12 * HOUR, speedPercent = 0) }

        assertNotEquals(watch.items, after.items)
    }
}

private fun guard(): GameState {
    val base = firstRun()
    return base.copy(
        heroes = base.heroes.mapValues { it.value.copy(xp = 1e4) },
        beasts = mapOf(1 to Beast(1, content.beasts.first().key, 3)),
        nextId = 2,
        pinnedJobs = mapOf("야간 경비" to 1),
    )
}

internal fun GameState.withTrait(
    trait: String,
    tool: Tool = Tool.Claude,
) = copy(
    heroes = heroes + (tool to hero(tool).copy(traits = listOf(TraitSlot(NOW, listOf(trait), trait)))),
)
