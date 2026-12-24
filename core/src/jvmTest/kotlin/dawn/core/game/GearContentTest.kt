package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val elements = listOf("숲", "수정", "번개", "바람", "불꽃")

private fun rich(stage: Int = 50): GameState {
    val base = firstRun().copy(stage = stage)
    return base.copy(gold = 1000 * goldPerHour(base, content))
}

private fun element(state: GameState) = content.species.first { it.key == state.hero(Tool.Claude).mainPet }.element

private fun stats(
    state: GameState,
    actor: Actor,
) = assertNotNull(actorStats(state, actor, content))

class GearContentTest {
    @Test
    fun `동료 장신구는 15종이고 같은 속성에만 끼운다`() {
        val state = rich()
        val main = state.hero(Tool.Claude).mainPet
        val keys = elements.flatMap { e -> AccessoryKind.entries.map { accessoryKey(e, it) } }
        val bought = keys.fold(state) { next, key -> next.on(BuyAccessory(key)) }

        assertEquals(15, bought.accessories.values.sum())
        assertEquals(state, state.on(BuyAccessory("없는/Attack")))

        val own = accessoryKey(element(state), AccessoryKind.Attack)
        val worn = bought.on(EquipAccessory(main, own))
        val wrong = accessoryKey(elements.first { it != element(state) }, AccessoryKind.Attack)

        assertEquals(own, worn.pets.getValue(main).accessory)
        assertEquals(0, worn.accessories[own])
        assertEquals(stats(bought, Actor.Summoned(main)).attack * 1.08, stats(worn, Actor.Summoned(main)).attack, 0.5)
        assertEquals(bought, bought.on(EquipAccessory(main, wrong)))
        assertEquals(1, worn.on(EquipAccessory(main, null)).accessories[own])
    }

    @Test
    fun `자동 소비와 정리는 팀의 환수에게 역할에 맞는 장신구를 사 끼운다`() {
        val state = rich().on(SetSpending(mapOf(Sink.Supplies to 1.0), 0.0))
        val done = state.on(AutoSpend).on(Tidy(NOW))
        val main = done.hero(Tool.Claude).mainPet

        assertTrue(
            done.pets
                .getValue(main)
                .accessory
                .orEmpty()
                .startsWith(element(done) + "/"),
        )
    }

    @Test
    fun `보스 세트는 여섯 부위이고 세 부위와 여섯 부위에서 효과 키가 열린다`() {
        val boss = content.landBosses.first()
        var state = rich().copy(bossTokens = mapOf(boss to 1000))
        assertEquals(state, state.on(CraftFromTokens(boss, Slot.Ring, Grade.Epic)))
        val slots = listOf(Slot.Weapon, Slot.Helm, Slot.Armor, Slot.Gloves, Slot.Boots, Slot.Necklace)

        fun keys() = stats(state, Actor.Keeper(Tool.Claude, 100)).keys.filter { it.startsWith("set:") }
        slots.forEachIndexed { index, slot ->
            state = state.on(CraftFromTokens(boss, slot, Grade.Epic))
            state =
                state.on(
                    Equip(
                        Tool.Claude,
                        state.bag.values
                            .last()
                            .id,
                    ),
                )
            val expected = listOf("set:$boss:3", "set:$boss:6").take((index + 1) / 3)
            assertEquals(expected, keys())
        }
    }

    @Test
    fun `낀 룬은 전투 키가 된다`() {
        val rune = Rune(RuneKind.MultiShot)
        val state = rich().copy(bag = mapOf(1 to Gear(1, Slot.Ring, Grade.Epic, 0, 0.0)), runes = listOf(rune))
        val worn = state.on(Equip(Tool.Claude, 1)).on(SocketRunes(Tool.Claude, listOf(rune)))

        assertTrue("rune:MultiShot:1" in stats(worn, Actor.Keeper(Tool.Claude, 100)).keys)
    }

    @Test
    fun `물약은 가진 것만 상황에 맞게 고르고 결과에 담긴 만큼 줄어든다`() {
        val items = mapOf(Consumable.HealthPotion to 2, Consumable.Elixir to 1, Consumable.ManaPotion to 1)
        val state = rich(10).copy(items = items)

        assertEquals(listOf(Consumable.HealthPotion), potionsFor(state, Challenge.MidBoss))
        assertEquals(listOf(Consumable.Elixir, Consumable.ManaPotion), potionsFor(state, Challenge.Labyrinth))
        assertEquals(emptyList(), potionsFor(rich(), Challenge.LandBoss))

        val lost = state.on(StageResult(10, false, NOW, potionsFor(state, Challenge.MidBoss)))
        assertEquals(1, lost.items[Consumable.HealthPotion])
        val twice = state.on(TowerCleared(2, listOf(Consumable.HealthPotion)))
        assertEquals(2, twice.items[Consumable.HealthPotion])
    }

    @Test
    fun `자동 소비는 물약을 정한 수만큼 채운다`() {
        val done = rich(10).on(SetSpending(mapOf(Sink.Supplies to 1.0), 0.0)).on(AutoSpend)

        assertEquals(3, done.items[Consumable.HealthPotion])
        assertEquals(3, done.items[Consumable.ResistPotion])
        assertEquals(null, done.items[Consumable.Elixir])
    }
}
