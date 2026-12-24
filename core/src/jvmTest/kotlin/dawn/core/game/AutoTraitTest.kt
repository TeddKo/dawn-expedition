package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class AutoTraitTest {
    @Test
    fun `자동 선택은 같은 특성을 두 자리에 넣지 않는다`() {
        val start = firstRun()
        val three = content.traits.take(3)
        val slots = listOf(TraitSlot(NOW, three, three[0]), TraitSlot(NOW, three), TraitSlot(NOW, three))
        val state = start.copy(heroes = mapOf(Tool.Claude to start.hero(Tool.Claude).copy(traits = slots)))
        val after = state.collect(NOW + 25 * HOUR)

        assertEquals(three, after.hero(Tool.Claude).traits.map { it.chosen })
    }
}
