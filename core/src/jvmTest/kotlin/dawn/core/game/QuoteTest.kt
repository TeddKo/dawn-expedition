package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class QuoteTest {
    private fun GameState.quote(command: GameCommand) = quoteOf(this, command, content)

    private val start = firstRun()
    private val poor = start.copy(stage = 200, heroes = start.heroes.mapValues { it.value.copy(xp = 1e4) })
    private val rich =
        poor.copy(
            gold = 1e12,
            stones = 500,
            shards = 1000,
            tickets = 3,
            keys = 2,
            books = 5.0,
            facilities = Facility.entries.associateWith { 6 },
            materials = Material.entries.associateWith { 100.0 },
        )

    private val commands =
        listOf(
            BuyTraining,
            UpgradeFacility(Facility.Mine),
            InvestProject(10.0),
            OfferLighthouse,
            TrainSkill(Tool.Claude),
            BuyItem(Consumable.HealthPotion, 2),
            CraftItem(Consumable.HealthPotion),
            GetWorkTool(
                content.economy.jobs.list
                    .first()
                    .name,
                1,
                craft = true,
            ),
            Summon,
            RefineStones(2),
            BuyAccessory("불/Attack"),
            DungeonResult(Dungeon.Gold, true),
        )

    @Test
    fun `거절 코드는 명령이 적용되지 않을 때만 있다`() {
        for (state in listOf(start, poor, rich)) {
            for (command in commands) {
                val applied = state.on(command) != state
                assertEquals(applied, state.quote(command).refusal == null, "$command ${state.gold} ${state.stage}")
            }
        }
    }

    @Test
    fun `가격과 모자란 까닭을 함께 준다`() {
        val training = poor.quote(BuyTraining)

        assertEquals(trainingCost(poor, content), assertNotNull(training.price).gold)
        assertEquals(Refusal.Gold, training.refusal)
        assertEquals(100, assertNotNull(rich.quote(Summon).price).shards)
        assertEquals(Refusal.Shards, poor.quote(Summon).refusal)
        assertEquals(Refusal.Locked, start.quote(UpgradeFacility(Facility.Mine)).refusal)
        assertNull(start.quote(UpgradeFacility(Facility.Mine)).price)
        assertEquals(Refusal.NotFound, rich.quote(BuyBack(99)).refusal)
        assertEquals(Refusal.NotStarted, GameState().quote(BuyTraining).refusal)
    }

    @Test
    fun `같은 값으로 다시 고르는 것은 거절이 아니다`() {
        assertNull(start.quote(SetFavoriteDungeon(start.favorite)).refusal)
        assertNull(start.quote(PinLeader(null, NOW)).refusal)
        assertEquals(Refusal.NotFound, start.quote(LockGear(99, true)).refusal)
    }
}
