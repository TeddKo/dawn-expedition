package dawn.core.expedition

import dawn.core.usage.Tool
import dawn.core.world.WorldProgress
import dawn.core.world.advanceWorld
import dawn.core.world.startWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 24 * HOUR

/** 오래 켜도 저장이 끝없이 늘지 않는지. */
class SaveSizeTest {
    @Test
    fun `날짜 기록은 최근 90일만 두고 버린 날은 다시 주지 않는다`() {
        val start = install(1, listOf(Tool.Claude))
        val usage = Usage((0 until 120).map { Spent(Tool.Claude, NOW + it * DAY + HOUR, 2_000_000) })

        val state = live(start, usage, NOW + 120 * DAY)
        val again = advance(state, usage, NOW + 120 * DAY + HOUR, expedition)

        val hero = state.heroes.getValue(Tool.Claude)
        assertEquals(120 * 100L, hero.starlight)
        assertEquals(90, state.seen.getValue(Tool.Claude).size)
        assertEquals(90, hero.tokens.size)
        assertEquals(90, hero.paid.size)
        assertEquals(hero.starlight, again.heroes.getValue(Tool.Claude).starlight)
    }

    @Test
    fun `새 땅이 늘어도 땅과 전설의 기록은 정해진 수를 넘지 않는다`() {
        val content = expedition.world
        var progress = WorldProgress()
        var world = startWorld(1, content, progress)
        val cleared = mutableSetOf<String>()
        repeat(300) { round ->
            progress =
                progress.copy(
                    clearedLands = cleared.toSet(),
                    species = 48,
                    facilityLevels = 80,
                    towerFloors = 100,
                    rematches = world.lands.associate { it.id to round * 10 },
                    days = round * 100,
                )
            world = advanceWorld(world, progress, content, 480)
            world.lands.lastOrNull()?.let { cleared += it.id }
        }

        assertTrue(cleared.size > 250, "cleared ${cleared.size}")
        assertEquals(cleared.size, cleared.distinct().size)
        assertTrue(world.lands.size <= 40, "lands ${world.lands.size}")
        assertTrue(world.legends.size <= 50, "legends ${world.legends.size}")
    }
}
