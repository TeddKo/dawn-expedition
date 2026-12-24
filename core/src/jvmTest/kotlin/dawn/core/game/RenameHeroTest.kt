package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class RenameHeroTest {
    private val start = firstRun()

    private fun renamed(
        name: String,
        tool: Tool = Tool.Claude,
    ) = reduce(start, RenameHero(tool, name), content)

    @Test
    fun `원정대원의 이름을 바꾼다`() {
        val next = renamed("노을")
        assertEquals("노을", next.heroes.getValue(Tool.Claude).name)
        assertEquals(start.heroes.getValue(Tool.Claude).copy(name = "노을"), next.heroes.getValue(Tool.Claude))
    }

    @Test
    fun `이름의 길이는 글자 수라 그림 글자 열여섯 개도 받는다`() {
        val faces = "😀".repeat(NAME_LIMIT)
        assertEquals(faces, renamed(faces).heroes.getValue(Tool.Claude).name)
        assertEquals(start, renamed("$faces!"))
    }

    @Test
    fun `빈 이름, 열여섯 자를 넘는 이름, 없는 캐릭터는 바꾸지 않는다`() {
        assertEquals(start, renamed("   "))
        assertEquals(start, renamed("가".repeat(NAME_LIMIT + 1)))
        assertEquals(start, renamed("노을", Tool.Codex))
        assertEquals(
            16,
            renamed("가".repeat(NAME_LIMIT))
                .heroes
                .getValue(Tool.Claude)
                .name.length,
        )
        assertEquals(Refusal.Invalid, quoteOf(start, RenameHero(Tool.Claude, " "), content).refusal)
        assertEquals(Refusal.NotFound, quoteOf(start, RenameHero(Tool.Codex, "노을"), content).refusal)
        assertEquals(null, quoteOf(start, RenameHero(Tool.Claude, "새벽"), content).refusal)
    }
}
