package dawn.desktop.usage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Windows PowerShell 5.1이 스크립트의 한글 경로를 바로 읽는 데 필요한 표시. */
private val BOM = Char(0xFEFF).toString()

class StatuslineLinkTest {
    private val root = Files.createTempDirectory("statusline 시험 o'b ")
    private val settings = root.resolve("claude").resolve("settings.json")
    private val appDir = root.resolve("app dir")
    private val record = settings.resolveSibling("dawn-statusline.json")
    private val windows = System.getProperty("os.name").startsWith("Windows")

    private fun link(
        windows: Boolean = false,
        gitBash: String? = null,
    ) = StatuslineLink(settings, appDir, windows, gitBash)

    private fun save(text: String) {
        Files.createDirectories(settings.parent)
        settings.writeText(text)
    }

    private fun json(path: Path = settings): JsonObject = Json.parseToJsonElement(path.readText()).jsonObject

    private fun parse(text: String): JsonElement = Json.parseToJsonElement(text)

    private fun command() =
        json()
            .getValue("statusLine")
            .jsonObject
            .getValue("command")
            .jsonPrimitive.content

    private val before =
        """{"model": "opus", "env": {"A": "1"}, "statusLine": {"type": "command", "command": "my-line", "padding": 2}}"""

    @Test
    fun `연결해도 다른 설정과 상태줄 필드는 남는다`() {
        save(before)

        link().connect()

        assertEquals(LinkStatus.Connected, link().status())
        assertEquals(parse("""{"A": "1"}"""), json()["env"])
        assertEquals(listOf("model", "env", "statusLine"), json().keys.toList())
        assertEquals(parse("2"), json().getValue("statusLine").jsonObject["padding"])
        assertTrue("statusline_bridge.sh" in command())
    }

    @Test
    fun `설정 파일이 없으면 새로 만든다`() {
        assertEquals(LinkStatus.NotConnected, link().status())

        link().connect()

        assertEquals(LinkStatus.Connected, link().status())
        assertEquals(JsonPrimitive("command"), json().getValue("statusLine").jsonObject["type"])
    }

    @Test
    fun `깨진 설정은 고치지 않는다`() {
        for (text in listOf("""{ "model": """, "[]", """{"statusLine": "x"}""")) {
            save(text)

            link().connect()
            link().disconnect()

            assertEquals(LinkStatus.Unreadable, link().status(), text)
            assertEquals(text, settings.readText())
        }
    }

    @Test
    fun `두 번 연결해도 명령이 겹치지 않는다`() {
        save(before)
        link().connect()
        val once = settings.readText()

        link().connect()

        assertEquals(once, settings.readText())
        link().disconnect()
        assertEquals(parse(before), json())
    }

    @Test
    fun `Claude 설정의 사본을 앱 폴더에 남기지 않는다`() {
        save(before)

        link().connect()
        link().disconnect()

        assertEquals(emptyList(), appDir.listDirectoryEntries("settings*.json"))
    }

    private val oldCopy = appDir.resolve("settings.backup.json")

    @Test
    fun `옛 버전의 사본은 원래 상태줄의 기록을 확인한 뒤에만 지운다`() {
        save(before)
        link().connect()
        oldCopy.writeText(before)
        val other = appDir.resolve("settings.backup.json.mine").apply { writeText("x") }
        Files.delete(record)

        link().dropOldCopy()

        assertFalse(oldCopy.exists())
        assertTrue(other.exists())
        assertEquals(UnlinkResult.Done, link().disconnect())
        assertEquals(parse(before), json())
    }

    @Test
    fun `읽을 수 없는 설정이나 사본이면 옛 사본을 지우지 않는다`() {
        Files.createDirectories(appDir)
        oldCopy.writeText("{broken")
        save(before)
        link().dropOldCopy()
        assertTrue(oldCopy.exists())

        oldCopy.writeText(before)
        save("{broken")
        link().dropOldCopy()

        assertTrue(oldCopy.exists())
    }

    @Test
    fun `연결하지 않았으면 되돌릴 것이 없어 옛 사본을 지운다`() {
        Files.createDirectories(appDir)
        oldCopy.writeText(before)
        save(before)

        link().dropOldCopy()

        assertFalse(oldCopy.exists())
        assertEquals(before, settings.readText())
        assertFalse(record.exists())
    }

    @Test
    fun `바꾸는 사이에 달라진 설정은 다시 읽어 반영한다`() {
        save(before)
        var changes = 0
        val link =
            StatuslineLink(settings, appDir, false, null) {
                if (changes++ == 0) save(before.replace("opus", "sonnet"))
            }

        link.connect()

        assertEquals(JsonPrimitive("sonnet"), json()["model"])
        assertEquals(LinkStatus.Connected, link.status())
    }

    @Test
    fun `설정이 계속 바뀌면 덮어쓰지 않고 실패한다`() {
        save(before)
        var changes = 0
        val link = StatuslineLink(settings, appDir, false, null) { save("""{"n": ${changes++}}""") }

        assertFailsWith<IOException> { link.connect() }

        assertEquals("""{"n": ${changes - 1}}""", settings.readText())
    }

    @Test
    fun `해제하면 원래 상태줄로 돌아가고 뒤에 바뀐 설정은 남긴다`() {
        save(before)
        link().connect()
        save(settings.readText().replace("opus", "sonnet"))

        link().disconnect()

        assertEquals(parse(before.replace("opus", "sonnet")), json())
        assertEquals(LinkStatus.NotConnected, link().status())
    }

    @Test
    fun `상태줄이 없었으면 해제할 때 키를 지운다`() {
        save("""{"model": "opus"}""")
        link().connect()

        link().disconnect()

        assertEquals(parse("""{"model": "opus"}"""), json())
    }

    @Test
    fun `직접 바꾼 상태줄은 건드리지 않는다`() {
        save(before)
        link().connect()
        save(before.replace("my-line", "other-line"))

        link().disconnect()

        assertEquals(parse(before.replace("my-line", "other-line")), json())
        assertEquals(LinkStatus.NotConnected, link().status())
    }

    @Test
    fun `심볼릭 링크인 설정은 링크를 유지한다`() {
        if (windows) return
        val real = root.resolve("dotfiles.json")
        real.writeText(before)
        Files.createDirectories(settings.parent)
        Files.createSymbolicLink(settings, real)

        link().connect()

        assertTrue(Files.isSymbolicLink(settings))
        assertTrue("statusline_bridge.sh" in real.readText())
    }

    @Test
    fun `연결한 명령은 원래 명령과 출력과 종료 코드가 같다`() {
        if (windows) return
        val input = """{"rate_limits": {"five_hour": {"used_percentage": 12, "resets_at": 1700001000}}}""" + "\n"
        val originals =
            listOf(
                """printf '%s|%s' "a b" '한글' | cat""",
                """cat; printf '%s' "${'$'}HOME" 'it'\''s'; exit 3""",
            )
        for (original in originals) {
            val statusLine = JsonObject(mapOf("command" to JsonPrimitive(original)))
            save(JsonObject(mapOf("statusLine" to statusLine)).toString())

            link().connect()

            assertEquals(run(original, input), run(command(), input), original)
            assertEquals(12.0, readStatuslineLimits(link().limitsFile).single().usedPercent)
            link().disconnect()
        }
    }

    @Test
    fun `Windows 명령은 Git Bash가 있으면 그 셸로 원래 명령을 잇는다`() {
        save(before)

        link(windows = true, gitBash = """C:\Program Files\Git\bin\bash.exe""").connect()

        val dir = appDir.toString().replace('\\', '/')
        val claude = settings.parent.toString().replace('\\', '/')
        assertEquals(
            "powershell -NoProfile -ExecutionPolicy Bypass -File \"$dir/statusline_bridge.ps1\" " +
                "\"$dir/claude-limits.json\" \"C:/Program Files/Git/bin/bash.exe\" \"$claude/dawn-statusline-original.sh\"",
            command(),
        )
        assertEquals("my-line\n", settings.resolveSibling("dawn-statusline-original.sh").readText())
        assertTrue(appDir.resolve("statusline_bridge.ps1").exists())
    }

    @Test
    fun `Windows에 Git Bash가 없으면 PowerShell로 잇는다`() {
        save(before)

        link(windows = true).connect()

        val claude = settings.parent.toString().replace('\\', '/')
        assertTrue(
            command().endsWith(
                " powershell -NoProfile -ExecutionPolicy Bypass -File \"$claude/dawn-statusline-original.ps1\"",
            ),
        )
        val script = settings.resolveSibling("dawn-statusline-original.ps1").readText()
        assertEquals(Char(0xFEFF) + "my-line\nexit ${'$'}LASTEXITCODE\n", script)
    }

    @Test
    fun `원래 명령이 없으면 저장만 한다`() {
        link(windows = true).connect()

        assertTrue(command().endsWith("/claude-limits.json\""))
        assertFalse(settings.resolveSibling("dawn-statusline-original.ps1").exists())
    }

    @Test
    fun `앱 폴더가 지워지면 깨진 상태이고 다시 연결해 고친다`() {
        save(before)
        link().connect()

        appDir.toFile().deleteRecursively()

        assertEquals(LinkStatus.Broken, link().status())
        link().connect()
        assertEquals(LinkStatus.Connected, link().status())
        assertEquals(UnlinkResult.Done, link().disconnect())
        assertEquals(parse(before), json())
    }

    @Test
    fun `앱 폴더가 지워져도 원래 상태줄로 되돌린다`() {
        save(before)
        link().connect()
        appDir.toFile().deleteRecursively()

        assertEquals(UnlinkResult.Done, link().disconnect())

        assertEquals(parse(before), json())
    }

    @Test
    fun `앱 폴더가 지워져도 원래 명령은 실행된다`() {
        if (windows) return
        val original = """cat; printf '%s' 'it'\''s'; exit 3"""
        save(JsonObject(mapOf("statusLine" to JsonObject(mapOf("command" to JsonPrimitive(original))))).toString())
        link().connect()

        appDir.toFile().deleteRecursively()

        assertEquals(run(original, "입력\n"), run(command(), "입력\n"))
    }

    @Test
    fun `원래 명령이 없으면 앱 폴더가 지워져도 조용히 끝난다`() {
        if (windows) return
        link().connect()

        appDir.toFile().deleteRecursively()

        assertEquals(0 to "", run(command(), "{}"))
    }

    @Test
    fun `조금 고친 명령은 그대로 두고 이유를 알린다`() {
        save(before)
        link().connect()
        save(settings.readText().replace("if [", "if  ["))
        val edited = settings.readText()

        assertEquals(UnlinkResult.Edited, link().disconnect())

        assertEquals(edited, settings.readText())
    }

    @Test
    fun `해제하지 못한 이유를 알린다`() {
        save(before)
        link().connect()
        val linked = settings.readText()
        var changes = 0
        val busy = StatuslineLink(settings, appDir, false, null) { save(linked + " ".repeat(++changes)) }
        assertEquals(UnlinkResult.WriteFailed, busy.disconnect())

        Files.delete(record)
        assertEquals(UnlinkResult.NoRestoreData, link().disconnect())

        save("{")
        assertEquals(UnlinkResult.Unreadable, link().disconnect())
    }

    @Test
    fun `Windows에서 연결한 명령이 원래 명령을 실행하고 한도를 저장한다`() {
        if (!windows) return
        val input = """{"rate_limits": {"five_hour": {"used_percentage": 12, "resets_at": 1700001000}}}"""
        val bash =
            System
                .getenv(
                    "ProgramFiles",
                )?.let { "$it\\Git\\bin\\bash.exe" }
                ?.takeIf { Files.exists(Path.of(it)) }
        val powershell = listOf("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File")
        val shells =
            listOfNotNull(
                Triple(null, powershell, "Write-Output 'a b'"),
                bash?.let { Triple(it, listOf(it), "printf '%s\\n' 'a b'") },
            )
        for ((gitBash, shell, original) in shells) {
            val statusLine = JsonObject(mapOf("command" to JsonPrimitive(original)))
            save(JsonObject(mapOf("statusLine" to statusLine)).toString())
            val link = StatuslineLink(settings, appDir, true, gitBash)
            link.connect()
            val script = root.resolve(if (gitBash == null) "run.ps1" else "run.sh")
            script.writeText((if (gitBash == null) BOM else "") + command())

            val (exit, output) = execute(shell + script.toString(), input)

            assertEquals(0 to "a b", exit to output.trim(), original)
            assertEquals(12.0, readStatuslineLimits(link.limitsFile).single().usedPercent, original)
            assertEquals(UnlinkResult.Done, link.disconnect())
            Files.delete(link.limitsFile)
        }
    }

    private fun run(
        command: String,
        input: String,
    ): Pair<Int, String> {
        val script = root.resolve("run.sh")
        script.writeText(command)
        return execute(listOf("sh", script.toString()), input)
    }

    private fun execute(
        command: List<String>,
        input: String,
    ): Pair<Int, String> {
        val stdin = root.resolve("stdin")
        stdin.writeText(input)
        val process = ProcessBuilder(command).redirectInput(stdin.toFile()).start()
        val output = process.inputStream.readBytes().decodeToString()
        return process.waitFor() to output
    }
}
