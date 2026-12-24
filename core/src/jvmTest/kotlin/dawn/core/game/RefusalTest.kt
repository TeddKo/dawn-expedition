package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class RefusalTest {
    private fun GameState.refusal(command: GameCommand) = quoteOf(this, command, content).refusal

    private val start = firstRun()

    @Test
    fun `스테이지 결과의 거절 까닭`() {
        val boss = start.copy(stage = 20, tickets = 0)

        assertEquals(Refusal.Locked, start.refusal(StageResult(5, true, NOW)))
        assertEquals(Refusal.NotFound, start.refusal(StageResult(0, true, NOW)))
        assertEquals(Refusal.AlreadyDone, boss.copy(cleared = setOf(10)).refusal(StageResult(10, true, NOW)))
        assertEquals(Refusal.Tickets, boss.refusal(StageResult(20, true, NOW)))
    }

    @Test
    fun `밤의 왕좌 결과의 거절 까닭`() {
        val throne = start.copy(stage = 120, cleared = setOf(120), gates = 1)

        assertEquals(Refusal.Locked, start.refusal(ThroneResult(1, true)))
        assertEquals(Refusal.NotFound, throne.refusal(ThroneResult(4, true)))
        assertEquals(Refusal.AlreadyDone, throne.refusal(ThroneResult(1, true)))
        assertEquals(Refusal.Locked, throne.refusal(ThroneResult(3, true)))
        assertEquals(Refusal.AlreadyDone, throne.copy(thrones = 1).refusal(ThroneResult(2, true)))
    }

    @Test
    fun `별의 탑 결과의 거절 까닭`() {
        val climbing = start.copy(stage = 30, tower = 3)

        assertEquals(Refusal.Locked, start.refusal(TowerCleared(1)))
        assertEquals(Refusal.NotFound, climbing.refusal(TowerCleared(0)))
        assertEquals(Refusal.AlreadyDone, climbing.refusal(TowerCleared(3)))
        assertEquals(Refusal.Locked, climbing.refusal(TowerCleared(5)))
        assertEquals(Refusal.Maxed, climbing.copy(tower = 100).refusal(TowerCleared(101)))
    }

    @Test
    fun `잠근 장비와 신화 장비는 착용 중과 다른 까닭을 낸다`() {
        fun gear(
            id: Int,
            grade: Grade,
            locked: Boolean = false,
        ) = id to Gear(id, Slot.Ring, grade, 1, 10.0, locked = locked)
        val bag = mapOf(gear(1, Grade.Common, locked = true), gear(2, Grade.Mythic), gear(3, Grade.Common))
        val state = start.copy(bag = bag)
        val tool = state.heroes.keys.first()
        val worn =
            state.copy(
                heroes =
                    state.heroes + (tool to state.heroes.getValue(tool).copy(gear = mapOf(Slot.Ring to 3))),
            )

        assertEquals(Refusal.Kept, state.refusal(Sell(1)))
        assertEquals(Refusal.Kept, state.refusal(Melt(1)))
        assertEquals(Refusal.Mythic, state.refusal(Sell(2)))
        assertEquals(Refusal.Mythic, state.refusal(Melt(2)))
        assertEquals(Refusal.InUse, worn.refusal(Sell(3)))
    }

    @Test
    fun `놓아주기의 거절 까닭`() {
        val beasts = (1..7).associateWith { Beast(it, "a", 1) } + (8 to Beast(8, "b", 1))
        val state = start.copy(beasts = beasts)
        val five = listOf(2, 3, 4, 5, 6)

        assertEquals(Refusal.NotFound, state.refusal(Release(99, five)))
        assertEquals(Refusal.NotFound, state.refusal(Release(1, five.dropLast(1) + 99)))
        assertEquals(Refusal.Count, state.refusal(Release(1, five.dropLast(1))))
        assertEquals(Refusal.Count, state.refusal(Release(1, five.dropLast(1) + 1)))
        assertEquals(Refusal.Mismatch, state.refusal(Release(1, five.dropLast(1) + 8)))
        val locked = state.copy(beasts = beasts + (2 to Beast(2, "a", 1, locked = true)))
        assertEquals(Refusal.Kept, locked.refusal(Release(1, five)))
        val companion = state.copy(companions = listOf(beastRef(2)))
        assertEquals(Refusal.InUse, companion.refusal(Release(1, five)))
        val pinned = state.copy(pinnedJobs = mapOf("광산" to 2))
        assertEquals(Refusal.InUse, pinned.refusal(Release(1, five)))
        val best = state.copy(beasts = beasts + (1 to Beast(1, "a", 5)))
        assertEquals(Refusal.Maxed, best.refusal(Release(1, five)))
    }

    @Test
    fun `장비 합성의 거절 까닭`() {
        fun gear(
            id: Int,
            grade: Grade,
        ) = id to Gear(id, Slot.Ring, grade, 1, 10.0)
        val bag =
            mapOf(gear(1, Grade.Common), gear(2, Grade.Common), gear(3, Grade.Common), gear(4, Grade.Rare)) +
                listOf(gear(5, Grade.Mythic), gear(6, Grade.Mythic), gear(7, Grade.Mythic))
        val state = start.copy(bag = bag, gold = 1e12, facilities = mapOf(Facility.Forge to 10))

        assertEquals(Refusal.Locked, state.copy(facilities = emptyMap()).refusal(Combine(listOf(1, 2, 3))))
        assertEquals(Refusal.NotFound, state.refusal(Combine(listOf(1, 2, 99))))
        assertEquals(Refusal.Count, state.refusal(Combine(listOf(1, 2))))
        assertEquals(Refusal.Count, state.refusal(Combine(listOf(1, 1, 2))))
        assertEquals(Refusal.Mismatch, state.refusal(Combine(listOf(1, 2, 4))))
        assertEquals(Refusal.Maxed, state.refusal(Combine(listOf(5, 6, 7))))
        val locked = state.copy(bag = bag + (1 to Gear(1, Slot.Ring, Grade.Common, 1, 10.0, locked = true)))
        assertEquals(Refusal.Kept, locked.refusal(Combine(listOf(1, 2, 3))))
        assertEquals(Refusal.Gold, state.copy(gold = 0.0).refusal(Combine(listOf(1, 2, 3))))
    }

    @Test
    fun `룬 합성의 거절 까닭`() {
        val rune = Rune(RuneKind.MultiShot)
        val state = start.copy(runes = List(3) { rune }, gold = 1e12, facilities = mapOf(Facility.Forge to 10))
        val worn = state.copy(heroes = mapOf(Tool.Claude to state.hero(Tool.Claude).copy(runes = listOf(rune))))

        assertEquals(Refusal.Locked, state.copy(facilities = emptyMap()).refusal(CombineRunes(rune)))
        assertEquals(Refusal.Stock, worn.refusal(CombineRunes(rune)))
        assertEquals(Refusal.Gold, state.copy(gold = 0.0).refusal(CombineRunes(rune)))
    }
}
