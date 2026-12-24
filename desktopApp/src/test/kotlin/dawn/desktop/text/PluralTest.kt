package dawn.desktop.text

import dawn.core.game.NoteKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PluralTest {
    @Test
    fun `미궁을 한 번 깬 기록도 단수로 적는다`() {
        assertEquals("Labyrinth cleared 1 time", EnStrings.noteText(NoteKind.Labyrinth, 1))
    }

    @Test
    fun `영어는 하나일 때 단수로 적는다`() {
        assertEquals("Trained 1 time", EnStrings.game.training(1))
        assertEquals("Trained 2 times", EnStrings.game.training(2))
        val once = EnStrings.quest.mapSpoken("Normal", "Vale", 1)
        assertTrue("1 land boss beaten" in once, once)
        assertTrue("2 land bosses beaten" in EnStrings.quest.mapSpoken("Normal", "Vale", 2))
    }
}
