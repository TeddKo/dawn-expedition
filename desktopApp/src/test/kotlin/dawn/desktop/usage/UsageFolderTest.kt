package dawn.desktop.usage

import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UsageFolderTest {
    private val folder = Files.createTempDirectory("folders")
    private val home = folder.resolve("home")

    @Test
    fun `폴더 변수의 앞 물결표는 홈 폴더이다`() {
        val roots = UsageRoots.from(mapOf("CODEX_HOME" to "~/x", "KIMI_CODE_HOME" to "~"), home)

        assertEquals(home.resolve("x/sessions"), roots.codex)
        assertEquals(home, roots.kimi)
    }

    @Test
    fun `고른 폴더를 읽고 읽는 폴더를 알려 준다`() {
        val store =
            UsageStore(UsageRoots.from(emptyMap(), home), folder.resolve("u.json"), ZoneOffset.UTC, home = home)
        val chosen = home.resolve("elsewhere").createDirectories()
        val now = System.currentTimeMillis()
        chosen.resolve("a.jsonl").writeText(
            """{"type":"assistant","timestamp":"${Instant.ofEpochMilli(now)}","requestId":"r",""" +
                """"message":{"id":"m","model":"x","usage":{"input_tokens":5,"output_tokens":0}}}""" + "\n",
        )
        val first = runBlocking { store.refresh(now) }
        assertEquals(home.resolve(".claude/projects").toString(), first.folders[Tool.Claude])

        val second = runBlocking { store.refresh(now + 1, chosen = mapOf(Tool.Claude to "~/elsewhere")) }

        assertEquals(listOf(5L), second.events.map { it.tokens })
        assertEquals(chosen.toString(), second.folders[Tool.Claude])
    }

    @Test
    fun `없는 폴더와 홈 폴더 전체와 드라이브 전체는 고를 수 없다`() {
        val chosen = home.resolve("logs").createDirectories()
        val root: Path = home.root

        assertEquals(chosen, chosenFolder("~/logs", home))
        for (bad in listOf("", "~/none", "~", home.toString(), root.toString(), "logs")) {
            assertNull(chosenFolder(bad, home), bad)
        }
    }
}
