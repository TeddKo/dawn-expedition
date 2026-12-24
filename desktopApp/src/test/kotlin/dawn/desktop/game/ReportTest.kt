package dawn.desktop.game

import dawn.core.battle.DefeatCode
import dawn.core.game.NoteKind
import dawn.desktop.text.Language
import dawn.desktop.text.stringsOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReportTest {
    private val languages = listOf(Language.Korean, Language.English, Language.Japanese)

    @Test
    fun `알림 종류와 패배 원인마다 세 언어의 서로 다른 글이 있다`() {
        for (language in languages) {
            val text = stringsOf(language)
            val notes = NoteKind.entries.map { text.noteText(it, 7) }
            val defeats = DefeatCode.entries.map { text.defeatText(it) }
            assertEquals(notes.size, notes.toSet().size)
            assertEquals(defeats.size, defeats.toSet().size)
            assertTrue((notes + defeats).all { it.isNotBlank() })
        }
    }

    @Test
    fun `지난번 뒤에 늘어난 것만 한 줄에 담는다`() {
        val mark = Mark(at = 0, stage = 3, earned = 100.0, eggs = 1, beast = 0, jobs = 0, bosses = 0)
        val report = Report(gold = 1_240, stages = 3, captures = 2)
        val line = stringsOf(Language.Korean).reportLine(report)
        assertEquals("지난번 이후 · 골드 +1,240 · 스테이지 +3 · 포획 2", line)
        assertNull(reportOf(mark, mark, emptyList()))
    }
}
