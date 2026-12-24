package dawn.desktop.system

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val EXE = "C:\\Program Files\\DawnExpedition\\DawnExpedition.exe"
private const val RUN = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
private const val APPROVED = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run"

class SystemServicesTest {
    /** 실행한 인자를 남기고 정해 둔 답을 주는 가짜 reg.exe. */
    private class Registry(
        var approved: String? = null,
        var present: Boolean = false,
        var writes: Int = 0,
    ) : (List<String>) -> CommandResult {
        val calls = mutableListOf<List<String>>()

        override fun invoke(command: List<String>): CommandResult {
            calls += command
            val approval = command[2] == APPROVED
            return when (command[1]) {
                "query" if approval -> {
                    approved?.let { CommandResult(0, "    DawnExpedition    REG_BINARY    $it\r\n") }
                        ?: CommandResult(1, "")
                }

                "query" -> {
                    CommandResult(if (present) 0 else 1, "")
                }

                else -> {
                    CommandResult(writes, "")
                }
            }
        }
    }

    @Test
    fun `단축키 글자를 조합 키와 글자로 나눈다`() {
        assertEquals(Shortcut(ctrl = true, alt = true, shift = false, letter = 'D'), parseShortcut("Ctrl+Alt+D"))
        assertEquals(Shortcut(ctrl = false, alt = false, shift = true, letter = 'Z'), parseShortcut("Shift+Z"))
        listOf("", "D", "Ctrl+", "Ctrl+1", "Cmd+D", "Ctrl+AB", "Ctrl+d").forEach { assertNull(parseShortcut(it), it) }
    }

    @Test
    fun `macOS 키 코드와 조합 값은 Carbon의 값`() {
        assertEquals(2 to 4096 + 2048, carbonHotKey(Shortcut(ctrl = true, alt = true, shift = false, letter = 'D')))
        assertEquals(6 to 512, carbonHotKey(Shortcut(ctrl = false, alt = false, shift = true, letter = 'Z')))
        assertEquals(26, ('A'..'Z').map { carbonHotKey(Shortcut(true, false, false, it)).first }.toSet().size)
    }

    @Test
    fun `Windows 키 코드와 조합 값은 RegisterHotKey의 값`() {
        assertEquals(68 to 0x4003, windowsHotKey(Shortcut(ctrl = true, alt = true, shift = false, letter = 'D')))
        assertEquals(90 to 0x4004, windowsHotKey(Shortcut(ctrl = false, alt = false, shift = true, letter = 'Z')))
    }

    @Test
    fun `로그인 실행은 따옴표로 감싼 실행 파일 경로를 Run에 쓴다`() {
        val registry = Registry()

        assertTrue(WindowsLogin(EXE, registry).set(true))

        val add = listOf("reg.exe", "add", RUN, "/v", "DawnExpedition", "/t", "REG_SZ", "/d", "\\\"$EXE\\\"", "/f")
        assertEquals(add, registry.calls.last())
    }

    @Test
    fun `작업 관리자에서 끈 항목은 켜지 않고 실패로 알린다`() {
        val registry = Registry(approved = "030000000000000000000000")

        assertFalse(WindowsLogin(EXE, registry).set(true))

        assertEquals(1, registry.calls.size)
        assertTrue(WindowsLogin(EXE, Registry(approved = "020000000000000000000000")).set(true))
    }

    @Test
    fun `해제는 두 키의 값을 지우고 없는 값은 성공으로 본다`() {
        val registry = Registry(present = true, approved = "02")

        assertTrue(WindowsLogin(EXE, registry).set(false))

        assertEquals(listOf(RUN, APPROVED), registry.calls.filter { it[1] == "delete" }.map { it[2] })
        val empty = Registry()
        assertTrue(WindowsLogin(EXE, empty).set(false))
        assertTrue(empty.calls.none { it[1] == "delete" })
        assertFalse(WindowsLogin(EXE, Registry(present = true, writes = 1)).set(false))
    }

    @Test
    fun `로그인 실행 상태는 Run 값이 있고 끄지 않았을 때 켜짐`() {
        val on = "020000000000000000000000"
        assertEquals(true, WindowsLogin(EXE, Registry(present = true)).enabled())
        assertEquals(true, WindowsLogin(EXE, Registry(present = true, approved = on)).enabled())
        assertEquals(false, WindowsLogin(EXE, Registry(present = true, approved = "03")).enabled())
        assertEquals(false, WindowsLogin(EXE, Registry()).enabled())
        assertNull(WindowsLogin(EXE) { CommandResult(-1, "") }.enabled())
        assertNull(WindowsLogin(null, Registry()).enabled())
    }

    @Test
    fun `끝나지 않는 명령은 시간 제한으로 멈추고 실패로 본다`() {
        val windows = System.getProperty("os.name").startsWith("Windows")
        val slow = if (windows) listOf("ping", "-n", "30", "127.0.0.1") else listOf("sleep", "30")
        val started = System.nanoTime()
        assertEquals(-1, runCommand(slow, timeoutMillis = 200).code)
        assertTrue(System.nanoTime() - started < 10_000_000_000)
    }

    @Test
    fun `실행 파일이 없으면 로그인 실행을 쓰지 않는다`() {
        val registry = Registry()
        val login = WindowsLogin(null, registry)

        assertFalse(login.supported)
        assertFalse(login.set(true))
        assertTrue(registry.calls.isEmpty())
    }

    @Test
    fun `작업 표시줄 테마는 SystemUsesLightTheme가 0일 때 어둡다`() {
        fun output(value: String) = CommandResult(0, "\r\n    SystemUsesLightTheme    REG_DWORD    $value\r\n")

        assertTrue(taskbarDark { output("0x0") })
        assertFalse(taskbarDark { output("0x1") })
        assertFalse(taskbarDark { CommandResult(1, "") })
    }
}
