package dawn.desktop

import dawn.core.usage.Tool
import dawn.desktop.settings.SettingsStore
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class ToolRowsTest {
    private val store = SettingsStore(createTempDirectory().resolve("settings.json"))

    private fun rows(usage: UsageSnapshot): List<Tool> {
        val model = AppModel(store, { usage }, { emptyList() }, { 1_000_000L })
        runBlocking { model.refresh() }
        return model.state.value.tools
    }

    private val empty = UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet())

    @Test
    fun `쓴 적 없는 새 도구는 줄을 만들지 않는다`() {
        assertEquals(listOf(Tool.Claude, Tool.Codex), rows(empty))
    }

    @Test
    fun `기록이 있거나 읽을 수 없는 새 도구는 줄을 만든다`() {
        val used = mapOf(Tool.Kimi to mapOf(LocalDate.of(2020, 1, 1) to 1L))
        val usage = empty.copy(tokensByDay = used, unreadable = setOf(Tool.Copilot))
        assertEquals(listOf(Tool.Claude, Tool.Codex, Tool.Kimi, Tool.Copilot), rows(usage))
    }
}
