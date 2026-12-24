package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class NatureOfferTest {
    @Test
    fun `답하지 않은 성격 제안은 같은 알이 또 나와도 남는다`() {
        val start = firstRun()
        val pet = start.pets.values.first()
        val offered = content.natures.first { it != pet.nature }
        val state = start.copy(pets = mapOf(pet.species to pet.copy(offeredNature = offered)))
        val after = hatchChosen(state, Tool.Claude, pet.species, content)

        assertEquals(offered, after.pets.getValue(pet.species).offeredNature)
    }
}
