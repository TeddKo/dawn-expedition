package dawn.desktop.guide

import dawn.core.game.Gender
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class NameCutTest {
    private val draft = GuideDraft(gender = Gender.Female, look = 0, job = "a", trait = "b", egg = "c")

    private fun named(name: String) = draft.hero(Tool.Claude, name)?.name

    @Test
    fun `이름은 글자 수로 자르고 그림 글자를 쪼개지 않는다`() {
        val front = "가".repeat(15)
        assertEquals("$front😀", named("$front😀x"))
        assertEquals(front, named("$front👨‍👩‍👧"))
        assertEquals("😀".repeat(16), named("😀".repeat(17)))
    }
}
