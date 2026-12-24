package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EggOfferTest {
    @Test
    fun `새 원정대원의 알 후보는 자리가 열릴 때 정해진다`() {
        val open = firstRun().settle(Tool.Codex to mapOf(TODAY to 0L))
        val offered = eggCandidates(open, Tool.Codex, content)
        val later = open.copy(sinceLegendary = 20)

        assertEquals(offered, eggCandidates(later, Tool.Codex, content))
        assertTrue(Tool.Codex in later.createHero(Tool.Codex).heroes)
    }
}
