package dawn.desktop.settings

import dawn.core.usage.AlertKind
import dawn.core.usage.Assignment
import dawn.core.usage.LimitChoice
import dawn.core.usage.LimitId
import dawn.core.usage.LimitWindow
import dawn.core.usage.SentAlert
import dawn.core.usage.Tool
import dawn.desktop.game.Presence
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalPathApi::class)
class SettingsStoreTest {
    private val folder: Path = createTempDirectory()
    private val file = folder.resolve("app/settings.json")
    private val store = SettingsStore(file)

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    @Test
    fun `저장한 설정을 다시 읽는다`() {
        val settings =
            AppSettings(
                assignment = Assignment(hero = LimitChoice(LimitWindow.Session)),
                leaderTool = Tool.Codex,
                presence = mapOf(Tool.Claude to Presence.Always),
                toolNames = mapOf(Tool.Claude to "회사"),
                sentAlerts = setOf(SentAlert(LimitId(Tool.Claude, LimitWindow.Weekly), AlertKind.Warning, 1)),
                rows = listOf(RowSetting("today", false)),
                numberSource = NumberSource.Off,
            )
        store.save(settings)
        assertEquals(settings, SettingsStore(file).load())
        assertEquals(listOf(file), file.parent.listDirectoryEntries())
    }

    @Test
    fun `파일이 없으면 기본값이다`() {
        assertEquals(AppSettings(), store.load())
    }

    @Test
    fun `모르는 필드가 있어도 읽는다`() {
        store.save(AppSettings())
        file.writeText("""{"showUsed":true,"later":{"a":1}}""")
        assertEquals(AppSettings(showUsed = true), store.load())
    }

    @Test
    fun `도구를 고르던 옛 설정도 읽는다`() {
        store.save(AppSettings())
        file.writeText("""{"assignment":{"hero":{"tool":"Codex","window":"Session"}}}""")
        assertEquals(AppSettings(assignment = Assignment(hero = LimitChoice(LimitWindow.Session))), store.load())
    }

    @Test
    fun `깨진 파일은 옮기고 기본값으로 시작한다`() {
        store.save(AppSettings())
        file.writeText("{깨짐")
        assertEquals(AppSettings(), store.load())
        assertEquals("{깨짐", file.resolveSibling("settings.broken.json").readText())
    }

    @Test
    fun `읽지 못한 파일은 덮어쓰지 않는다`() {
        store.save(AppSettings(showUsed = true))
        val before = file.readText()
        val unreadable = SettingsStore(file) { throw IOException() }

        assertEquals(AppSettings(), unreadable.load())
        unreadable.save(AppSettings(paceMarks = true))

        assertEquals(before, file.readText())
    }

    @Test
    fun `앱 폴더는 운영체제마다 다르다`() {
        val home = Path.of("home")
        assertEquals(
            home.resolve("Library/Application Support/DawnExpedition"),
            appDir(windows = false, emptyMap(), home),
        )
        assertEquals(
            Path.of("roaming", "DawnExpedition"),
            appDir(windows = true, mapOf("APPDATA" to "roaming"), home),
        )
        assertEquals(home.resolve("AppData/Roaming/DawnExpedition"), appDir(windows = true, emptyMap(), home))
    }
}
