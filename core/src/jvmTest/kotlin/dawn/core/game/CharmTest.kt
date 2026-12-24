package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class CharmTest {
    @Test
    fun `알맞은 부적이 없으면 가진 것 가운데 가장 싼 부적으로 포획한다`() {
        val start = firstRun()
        val beasts = content.beasts.mapIndexed { i, it -> Beast(i + 1, it.key, 1) }.associateBy { it.id }
        val state =
            start.copy(
                heroes = mapOf(Tool.Claude to start.hero(Tool.Claude).copy(xp = 1e4)),
                beasts = beasts,
                nextId = beasts.size + 1,
                items = mapOf(Consumable.GoldCharm to 1, Consumable.SilverCharm to 1),
            )
        val after = encounter(state, content)

        assertEquals(0, after.items[Consumable.SilverCharm])
    }
}
