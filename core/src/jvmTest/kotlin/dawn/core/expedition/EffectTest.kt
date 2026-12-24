package dawn.core.expedition

import dawn.core.battle.Side
import dawn.core.game.Fighter
import dawn.core.game.Front
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class EffectTest {
    private val start = install(1, listOf(Tool.Claude))

    @Test
    fun `신성력 장신구는 최대치를 늘리고 기술에 드는 신성력을 줄인다`() {
        val key = start.heroes.getValue(Tool.Claude).mainPet
        val worn = start.copy(pets = start.pets + (key to start.pets.getValue(key).copy(accessory = "x/Mana")))
        val lineup = listOf(Fighter(Tool.Claude, true, 100))

        fun pet(state: dawn.core.game.GameState) = teamOf(state, lineup, expedition).first { it.id == "pet:$key" }

        assertEquals(100, pet(start).skills.maxOf { it.cost })
        assertEquals(90, pet(worn).skills.maxOf { it.cost })
        assertEquals(110, pet(worn).energyMax)
    }

    @Test
    fun `미궁도 마지막 전투를 다시 볼 수 있다`() {
        val strong =
            start.copy(
                stage = 41,
                labyrinths = 1,
                labyrinthAt = NOW,
                training = 200,
            )
        for (state in listOf(strong, strong.copy(stage = 400, training = 0))) {
            val run = Run(state, Usage(emptyList()), NOW, expedition)
            run.look(NOW)

            run.labyrinth()

            val replay = assertNotNull(run.march.replay)
            val cleared = run.game.labyrinthRuns > state.labyrinthRuns
            assertEquals(Front.Labyrinth, replay.front)
            assertEquals(cleared, replay.fight().winner == Side.Ally)
        }
    }
}
