package dawn.desktop.settings

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

class CustomizeLogicTest {
    private val rows = listOf("a", "b", "c").map { RowSetting(it, visible = true) }

    @Test
    fun `새 항목은 보이는 상태로 맨 뒤에 온다`() {
        val saved = listOf(RowSetting("b", false), RowSetting("a", true))
        assertEquals(saved + RowSetting("c", true), orderedRows(saved, listOf("a", "b", "c")))
    }

    @Test
    fun `잠시 사라진 항목의 설정은 남는다`() {
        val saved = listOf(RowSetting("b", false), RowSetting("a", true))
        assertEquals(saved, orderedRows(saved, listOf("a")))
    }

    @Test
    fun `항목을 옮기고 범위를 벗어난 이동은 무시한다`() {
        assertEquals(listOf("b", "c", "a"), moveRow(rows, 0, 2).map { it.id })
        assertEquals(rows, moveRow(rows, 0, 3))
        assertEquals(rows, moveRow(rows, -1, 0))
    }

    @Test
    fun `묶음 안에서만 옮긴다`() {
        val group = setOf("a", "c")
        assertEquals(listOf("c", "a", "b"), moveWithin(rows, group, "c", -1).map { it.id })
        assertEquals(rows, moveWithin(rows, group, "c", 1))
    }

    @Test
    fun `항목에는 도구와 그 도구의 한도와 토큰이 있다`() {
        val limits =
            listOf(
                LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly), 1.0, null, 0),
                LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 1.0, null, 0),
                LimitReading(LimitId(Tool.Codex, LimitWindow.Weekly, "Spark"), 1.0, null, 0),
            )
        assertEquals(
            listOf("Claude", "Claude/Session", "Claude/Weekly", "Claude/tokens"),
            availableRows(listOf(Tool.Claude), limits),
        )
        assertEquals(
            listOf("Codex", "Codex/Weekly/Spark", "Codex/tokens"),
            availableRows(listOf(Tool.Codex), limits),
        )
    }
}
