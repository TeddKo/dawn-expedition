package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyKeepTest {
    @Test
    fun `깬 던전이 없으면 열쇠를 남기고 처음 깬 뒤에 쓴다`() {
        val full = firstRun().copy(stage = 30, cleared = setOf(20), keys = 9)
        val kept = full.collect(NOW + 12 * HOUR)

        assertEquals(10, kept.keys)
        val used = kept.copy(dungeons = setOf(Dungeon.Gold)).collect(NOW + 13 * HOUR)
        assertEquals(9, used.keys)
        assertTrue(used.dungeonRuns > 0)
    }
}
