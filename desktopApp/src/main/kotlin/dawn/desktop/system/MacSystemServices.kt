package dawn.desktop.system

import dawn.desktop.ui.MacPopup
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private const val CARBON_CONTROL = 4096
private const val CARBON_OPTION = 2048
private const val CARBON_SHIFT = 512

/** A부터 Z까지의 macOS 가상 키 코드(`kVK_ANSI_*`). */
private val macKeyCodes =
    intArrayOf(0, 11, 8, 2, 14, 3, 5, 4, 34, 38, 40, 37, 46, 45, 31, 35, 12, 15, 1, 17, 32, 9, 13, 7, 16, 6)

/** Carbon `RegisterEventHotKey`에 주는 키 코드와 조합 값. */
internal fun carbonHotKey(shortcut: Shortcut): Pair<Int, Int> {
    var modifiers = 0
    if (shortcut.ctrl) modifiers += CARBON_CONTROL
    if (shortcut.alt) modifiers += CARBON_OPTION
    if (shortcut.shift) modifiers += CARBON_SHIFT
    return macKeyCodes[shortcut.letter - 'A'] to modifiers
}

/**
 * macOS 상태바, 로그인 항목, 단축키, 알림의 네이티브 연결. 네이티브 쪽 이름은 `DawnSystem.swift`에 고정.
 *
 * `MacPopup.available`이 true일 때만 호출 가능. 네이티브의 알림은 AWT 스레드로 전달.
 */
internal object MacSystem {
    val trayClicks = AtomicReference<((Int) -> Unit)?>()
    val trayDark = AtomicReference<((Boolean) -> Unit)?>()
    val trayVisible = AtomicReference<((Boolean) -> Unit)?>()
    val hotKey = AtomicReference<(() -> Unit)?>()
    val permission = AtomicReference<((Boolean) -> Unit)?>()

    /** 앱 묶음에서 실행 중인지 여부. 로그인 항목과 알림의 조건. */
    external fun bundled(): Boolean

    /** 상태바 항목 생성. [menu]는 줄바꿈으로 나눈 메뉴 이름. */
    external fun statusCreate(menu: ByteArray)

    external fun statusImage(
        rgba: ByteArray,
        width: Int,
        height: Int,
    )

    external fun statusMenu(menu: ByteArray)

    external fun statusTooltip(text: ByteArray)

    external fun statusRemove()

    external fun loginEnabled(): Boolean

    external fun setLogin(on: Boolean): Boolean

    /** 전역 단축키 교체. [keyCode]가 음수면 해제만 하는 호출. */
    external fun setHotKey(
        keyCode: Int,
        modifiers: Int,
    ): Boolean

    external fun requestPermission()

    external fun send(
        title: ByteArray,
        body: ByteArray,
    ): Boolean

    /** 0은 아이콘 클릭, 1부터는 메뉴 순서. */
    @JvmStatic
    fun onTray(action: Int) = SwingUtilities.invokeLater { trayClicks.get()?.invoke(action) }

    @JvmStatic
    fun onDark(dark: Boolean) = SwingUtilities.invokeLater { trayDark.get()?.invoke(dark) }

    @JvmStatic
    fun onVisible(visible: Boolean) = SwingUtilities.invokeLater { trayVisible.get()?.invoke(visible) }

    @JvmStatic
    fun onHotKey() = SwingUtilities.invokeLater { hotKey.get()?.invoke() }

    @JvmStatic
    fun onPermission(granted: Boolean) = SwingUtilities.invokeLater { permission.getAndSet(null)?.invoke(granted) }
}

/** [MacSystem]으로 만든 [SystemServices]. 라이브러리를 읽지 못하면 모든 기능 미지원. */
class MacSystemServices : SystemServices {
    private val available get() = MacPopup.available
    private val bundled by lazy { available && MacSystem.bundled() }

    override val launchAtLoginSupported get() = bundled
    override val shortcutSupported get() = available
    override val notificationsSupported get() = bundled
    override val statusTextSupported get() = true

    override fun launchAtLogin(): Boolean? = if (bundled) MacSystem.loginEnabled() else null

    override fun setLaunchAtLogin(on: Boolean): Boolean = bundled && MacSystem.setLogin(on)

    override fun setShortcut(
        keys: String?,
        onPress: () -> Unit,
    ): Boolean {
        if (!available) return keys == null
        MacSystem.hotKey.set(onPress)
        if (keys == null) return MacSystem.setHotKey(-1, 0)
        val (keyCode, modifiers) =
            parseShortcut(keys)?.let(::carbonHotKey) ?: return MacSystem.setHotKey(-1, 0).let { false }
        return MacSystem.setHotKey(keyCode, modifiers)
    }

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        if (!bundled) {
            onResult(false)
            return
        }
        MacSystem.permission.set(onResult)
        MacSystem.requestPermission()
    }

    override fun notify(
        title: String,
        body: String,
    ): Boolean = bundled && MacSystem.send(title.encodeToByteArray(), body.encodeToByteArray())

    override fun isScreenShared(): Boolean? = null
}
