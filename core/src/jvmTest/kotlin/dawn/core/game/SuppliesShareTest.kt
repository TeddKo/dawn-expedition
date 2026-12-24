package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class SuppliesShareTest {
    @Test
    fun `살 것이 없으면 소모품 몫을 단련으로 넘긴다`() {
        val start = firstRun().copy(stage = 30)
        val hero = start.hero(Tool.Claude)
        val state =
            start.copy(
                gold = 1000.0,
                split = mapOf(Sink.Supplies to 1.0),
                items = Consumable.entries.associateWith { 20 },
                pets = start.pets.mapValues { it.value.copy(accessory = "불/Attack") },
                heroes = mapOf(Tool.Claude to hero.copy(skills = mapOf(hero.job to 10))),
            )
        val after = state.on(AutoSpend)

        assertEquals(0.0, after.purses[Sink.Supplies])
        assertEquals(1000.0, after.purses[Sink.Training])
    }
}
