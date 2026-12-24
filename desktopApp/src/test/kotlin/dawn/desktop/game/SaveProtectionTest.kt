package dawn.desktop.game

import dawn.core.expedition.EndedWindow
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.io.path.createDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveProtectionTest {
    private val folder = Files.createTempDirectory("protect")
    private val feed = folder.resolve("feed.json")
    private val end = EndedWindow(Tool.Codex, LimitWindow.Weekly, 1_000_000)
    private val mark = Mark(1, 1, 0.0, 0, 0, 0, 0)

    private fun ends(memory: FeedMemory) = memory.remember(emptyList(), emptyList(), 1_000_000).second

    @Test
    fun `읽지 못한 기억은 덮어쓰지 않고 다음에 다시 읽는다`() {
        FeedMemory(feed).remember(emptyList(), listOf(end), 1_000_000)
        val saved = feed.readText()
        Files.delete(feed)
        feed.createDirectory()
        val memory = FeedMemory(feed)
        memory.mark = mark

        Files.delete(feed)
        feed.writeText(saved)

        assertEquals(listOf(end), ends(memory))
    }

    @Test
    fun `새 버전이 쓴 기억은 그대로 둔다`() {
        for (text in listOf("""{"newField":1}""", """{"version":2}""")) {
            feed.writeText(text)
            val memory = FeedMemory(feed)

            memory.mark = mark
            memory.remember(emptyList(), listOf(end), 1_000_000)

            assertEquals(text, feed.readText())
        }
    }

    @Test
    fun `깨진 기억은 남겨 두고 새로 쓴다`() {
        feed.writeText("{broken")

        FeedMemory(feed).mark = mark

        val kept = folder.listDirectoryEntries().single { it.name.startsWith("feed.broken-") }
        assertEquals("{broken", kept.readText())
        assertTrue("mark" in feed.readText())
    }

    @Test
    fun `나중에 읽으면 저장 경고가 없어진다`() {
        val game = folder.resolve("game.json").createDirectory()
        val store = GameStore(folder)
        runBlocking { store.load() }
        assertEquals(SaveTrouble.Unreadable, store.trouble.value)

        Files.delete(game)
        runBlocking { store.load() }

        assertNull(store.trouble.value)
    }
}
