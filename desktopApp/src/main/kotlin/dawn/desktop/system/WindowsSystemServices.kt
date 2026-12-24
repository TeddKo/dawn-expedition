package dawn.desktop.system

import dawn.desktop.ui.loadFailure
import java.awt.SystemTray
import java.awt.TrayIcon
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private const val MOD_ALT = 0x1
private const val MOD_CONTROL = 0x2
private const val MOD_SHIFT = 0x4
private const val MOD_NOREPEAT = 0x4000

private const val VALUE = "DawnExpedition"
private const val VERSION_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion"
private const val RUN_KEY = "$VERSION_KEY\\Run"
private const val APPROVED_KEY = "$VERSION_KEY\\Explorer\\StartupApproved\\Run"
private const val THEME_KEY = "$VERSION_KEY\\Themes\\Personalize"

/** 끝난 명령의 종료 코드와 출력. */
internal data class CommandResult(
    val code: Int,
    val output: String,
)

private const val COMMAND_MILLIS = 5_000L

/**
 * 셸을 거치지 않는 명령 실행. 실행하지 못하거나 [timeoutMillis] 안에 끝나지 않으면 종료 코드 -1.
 *
 * 끝난 뒤에 출력을 읽으므로 출력이 파이프 버퍼보다 작은 명령만 대상.
 */
internal fun runCommand(
    command: List<String>,
    timeoutMillis: Long = COMMAND_MILLIS,
): CommandResult =
    try {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        if (process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
            val output = process.inputStream.use { it.readBytes().decodeToString() }
            CommandResult(process.exitValue(), output)
        } else {
            process.destroyForcibly()
            CommandResult(-1, "")
        }
    } catch (_: IOException) {
        CommandResult(-1, "")
    }

private fun CommandResult.value(
    name: String,
    type: String,
): String? = Regex("$name\\s+$type\\s+(\\S+)").find(output)?.groupValues?.get(1)

/** 작업 표시줄이 어두운지 여부. 앱 테마(`AppsUseLightTheme`)와 다른 값. */
internal fun taskbarDark(run: (List<String>) -> CommandResult = { runCommand(it) }): Boolean =
    run(listOf("reg.exe", "query", THEME_KEY, "/v", "SystemUsesLightTheme"))
        .value("SystemUsesLightTheme", "REG_DWORD") == "0x0"

/** RegisterHotKey에 주는 가상 키 코드와 조합 값. */
internal fun windowsHotKey(shortcut: Shortcut): Pair<Int, Int> {
    var modifiers = MOD_NOREPEAT
    if (shortcut.ctrl) modifiers += MOD_CONTROL
    if (shortcut.alt) modifiers += MOD_ALT
    if (shortcut.shift) modifiers += MOD_SHIFT
    return shortcut.letter.code to modifiers
}

/** `HKCU\...\Run`의 로그인 실행 항목. [executable]은 설치한 실행 파일이며 없으면 미지원. */
internal class WindowsLogin(
    private val executable: String?,
    private val run: (List<String>) -> CommandResult = { runCommand(it) },
) {
    val supported get() = executable != null

    fun set(on: Boolean): Boolean {
        val exe = executable ?: return false
        if (!on) {
            val removed = delete(RUN_KEY)
            delete(APPROVED_KEY)
            return removed
        }
        if (turnedOffByUser()) return false
        val command = "\\\"$exe\\\""
        return run(listOf("reg.exe", "add", RUN_KEY, "/v", VALUE, "/t", "REG_SZ", "/d", command, "/f")).code == 0
    }

    /** 지금 로그인 실행이 켜져 있는지 여부. 알 수 없으면 null. */
    fun enabled(): Boolean? {
        if (executable == null) return null
        val code = run(listOf("reg.exe", "query", RUN_KEY, "/v", VALUE)).code
        if (code < 0) return null
        return code == 0 && !turnedOffByUser()
    }

    /** 작업 관리자나 설정에서 끈 항목의 첫 바이트는 홀수. */
    private fun turnedOffByUser(): Boolean {
        val state = run(listOf("reg.exe", "query", APPROVED_KEY, "/v", VALUE)).value(VALUE, "REG_BINARY")
        val first = state?.take(2)?.toIntOrNull(16) ?: return false
        return first % 2 == 1
    }

    private fun delete(key: String): Boolean {
        if (run(listOf("reg.exe", "query", key, "/v", VALUE)).code != 0) return true
        return run(listOf("reg.exe", "delete", key, "/v", VALUE, "/f")).code == 0
    }
}

/** 전역 단축키의 네이티브 연결. 네이티브 쪽 이름은 `dawnwin.c`에 고정. */
internal object WindowsHotKey {
    val pressed = AtomicReference<(() -> Unit)?>()

    /** 라이브러리를 읽었는지 여부. 빌드 때 C 컴파일러가 없었으면 false. */
    val available: Boolean by lazy {
        val folder = System.getProperty("compose.application.resources.dir")
        folder != null && load(File(folder, "dawnwin.dll"))
    }

    private fun load(library: File): Boolean =
        try {
            System.load(library.absolutePath)
            true
        } catch (error: UnsatisfiedLinkError) {
            System.err.println("전역 단축키를 쓸 수 없음: ${loadFailure(library, error)}")
            false
        }

    external fun register(
        modifiers: Int,
        key: Int,
    ): Boolean

    external fun unregister()

    /** 네이티브 스레드에서 부르는 누름 알림. */
    @JvmStatic
    fun onHotKey() = SwingUtilities.invokeLater { pressed.get()?.invoke() }
}

/** Windows의 [SystemServices]. 알림은 트레이 아이콘의 풍선 도움말. */
class WindowsSystemServices : SystemServices {
    private val login = WindowsLogin(System.getProperty("jpackage.app-path"))

    override val launchAtLoginSupported get() = login.supported
    override val shortcutSupported get() = WindowsHotKey.available
    override val notificationsSupported get() = SystemTray.isSupported()
    override val statusTextSupported get() = false

    override fun launchAtLogin(): Boolean? = login.enabled()

    override fun setLaunchAtLogin(on: Boolean): Boolean = login.set(on)

    override fun setShortcut(
        keys: String?,
        onPress: () -> Unit,
    ): Boolean {
        if (!WindowsHotKey.available) return keys == null
        WindowsHotKey.unregister()
        if (keys == null) return true
        val (key, modifiers) = parseShortcut(keys)?.let(::windowsHotKey) ?: return false
        WindowsHotKey.pressed.set(onPress)
        return WindowsHotKey.register(modifiers, key)
    }

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) = onResult(notificationsSupported)

    override fun notify(
        title: String,
        body: String,
    ): Boolean {
        if (!SystemTray.isSupported()) return false
        val icon = SystemTray.getSystemTray().trayIcons.firstOrNull() ?: return false
        icon.displayMessage(title, body, TrayIcon.MessageType.NONE)
        return true
    }

    override fun isScreenShared(): Boolean? = null
}
