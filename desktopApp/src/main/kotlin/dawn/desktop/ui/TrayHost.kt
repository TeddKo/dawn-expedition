package dawn.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import dawn.desktop.system.MacSystem
import dawn.desktop.system.taskbarDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.awt.AWTException
import java.awt.Font
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage

private const val THEME_MILLIS = 5 * 60_000L
private const val RETRY_MILLIS = 2_000L
private const val MAX_RETRY_MILLIS = 30_000L
private const val MENU_FONT_SIZE = 12

/** 상태바 아이콘 하나. 화면 스레드에서만 호출. */
internal interface TrayHost : AutoCloseable {
    /** 상태바가 어두운지 여부. 바뀌면 읽은 화면 함수를 다시 실행하는 상태. */
    val dark: Boolean

    /** 아이콘을 볼 수 있는지 여부. 화면이 잠든 것을 알려 주지 않는 OS에서는 늘 true. */
    val visible: Boolean get() = true

    fun show(image: ImageBitmap)

    fun tooltip(text: String)

    /** 메뉴 항목의 이름과 글꼴 바꾸기. 순서와 개수는 처음과 같음. */
    fun relabel(
        names: List<String>,
        font: String,
    )

    /** 알려 주지 않는 [dark]를 곧바로 읽고 취소할 때까지 드물게 다시 읽는 일. */
    suspend fun followTheme() = Unit

    /** 넣지 못한 아이콘을 취소할 때까지 다시 넣는 일. */
    suspend fun retry() = Unit
}

/** [attempt]가 성공할 때까지 2초에서 30초까지 늘려 가며 다시 시도. */
internal suspend fun retryUntil(
    attempt: () -> Boolean,
    pause: suspend (Long) -> Unit = { delay(it) },
) {
    var wait = RETRY_MILLIS
    do {
        pause(wait)
        wait = minOf(wait * 2, MAX_RETRY_MILLIS)
    } while (!attempt())
}

/** 작업 표시줄 테마를 화면 스레드 밖에서 곧바로 읽고, 취소할 때까지 5분마다 다시 읽는 일. */
internal suspend fun followTaskbar(
    read: () -> Boolean,
    apply: (Boolean) -> Unit,
    pause: suspend (Long) -> Unit = { delay(it) },
) {
    while (true) {
        apply(withContext(Dispatchers.IO) { read() })
        pause(THEME_MILLIS)
    }
}

/** 아이콘의 클릭 동작과 이름 붙은 메뉴. */
internal class TrayActions(
    val click: () -> Unit,
    val menu: List<Pair<String, () -> Unit>>,
)

/** 이 운영체제의 상태바 아이콘. macOS에서 라이브러리를 읽지 못하면 AWT 아이콘. */
internal fun trayHost(actions: TrayActions): TrayHost =
    if (isMac && MacPopup.available) MacTray(actions) else AwtTray(actions)

/** 압축 없이 픽셀 순서대로 늘어놓은 RGBA. */
internal fun rgbaBytes(image: ImageBitmap): ByteArray {
    val pixels = image.toPixelMap().buffer
    val bytes = ByteArray(image.width * image.height * 4)
    for (index in 0 until image.width * image.height) {
        val argb = pixels[index]
        bytes[index * 4] = (argb shr 16).toByte()
        bytes[index * 4 + 1] = (argb shr 8).toByte()
        bytes[index * 4 + 2] = argb.toByte()
        bytes[index * 4 + 3] = (argb shr 24).toByte()
    }
    return bytes
}

private class MacTray(
    actions: TrayActions,
) : TrayHost {
    override var dark by mutableStateOf(false)
        private set

    override var visible by mutableStateOf(true)
        private set

    init {
        Toolkit.getDefaultToolkit()
        MacSystem.trayClicks.set { action ->
            if (action == 0) {
                actions.click()
            } else {
                actions.menu
                    .getOrNull(action - 1)
                    ?.second
                    ?.invoke()
            }
        }
        MacSystem.trayDark.set { dark = it }
        MacSystem.trayVisible.set { visible = it }
        MacSystem.statusCreate(actions.menu.joinToString("\n") { it.first }.encodeToByteArray())
    }

    override fun show(image: ImageBitmap) = MacSystem.statusImage(rgbaBytes(image), image.width, image.height)

    override fun tooltip(text: String) = MacSystem.statusTooltip(text.encodeToByteArray())

    override fun relabel(
        names: List<String>,
        font: String,
    ) = MacSystem.statusMenu(names.joinToString("\n").encodeToByteArray())

    override fun close() {
        MacSystem.trayClicks.set(null)
        MacSystem.trayDark.set(null)
        MacSystem.trayVisible.set(null)
        MacSystem.statusRemove()
    }
}

/** `java.awt.SystemTray` 아이콘. 트레이가 없는 환경에서는 아무것도 하지 않음. */
private class AwtTray(
    private val actions: TrayActions,
) : TrayHost {
    override var dark by mutableStateOf(false)
        private set

    private var icon: TrayIcon? = null
    private var waiting: java.awt.Image? = null
    private val failed = Channel<Unit>(Channel.CONFLATED)
    private var tooltip = ""
    private var names = actions.menu.map { it.first }
    private var font = "Malgun Gothic"

    override fun show(image: ImageBitmap) {
        if (!SystemTray.isSupported()) return
        val picture = trayPicture(image.toAwtImage())
        val shown = icon
        when {
            shown != null -> {
                shown.image = picture
            }

            waiting != null -> {
                waiting = picture
            }

            else -> {
                add(picture)?.let { error ->
                    System.err.println("트레이 아이콘을 추가하지 못해 다시 시도: ${error.message}")
                    waiting = picture
                    failed.trySend(Unit)
                }
            }
        }
    }

    /** 트레이의 기본 크기와 원본을 함께 담아 화면 배율에 맞는 것을 고르게 하는 그림. */
    private fun trayPicture(source: BufferedImage): java.awt.Image {
        val size = SystemTray.getSystemTray().trayIconSize
        if (size.width >= source.width) return source
        val small = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = small.createGraphics()
        graphics.drawImage(source, 0, 0, size.width, size.height, null)
        graphics.dispose()
        return BaseMultiResolutionImage(small, source)
    }

    /** 트레이에 넣은 결과. 성공하면 null. */
    private fun add(picture: java.awt.Image): AWTException? {
        val added = TrayIcon(picture, tooltip, menu())
        added.isImageAutoSize = true
        added.addMouseListener(
            object : MouseAdapter() {
                override fun mouseReleased(event: MouseEvent) {
                    if (event.button == MouseEvent.BUTTON1 && !event.isPopupTrigger && !event.isControlDown) {
                        actions.click()
                    }
                }
            },
        )
        return try {
            SystemTray.getSystemTray().add(added)
            icon = added
            waiting = null
            null
        } catch (error: AWTException) {
            error
        }
    }

    private fun menu(): PopupMenu {
        val menu = PopupMenu()
        if (!isMac) menu.font = Font(font, Font.PLAIN, MENU_FONT_SIZE)
        names.zip(actions.menu).forEach { (name, item) ->
            menu.add(MenuItem(name).apply { addActionListener { item.second() } })
        }
        return menu
    }

    override fun relabel(
        names: List<String>,
        font: String,
    ) {
        if (names == this.names && font == this.font) return
        this.names = names
        this.font = font
        icon?.popupMenu = menu()
    }

    override fun tooltip(text: String) {
        tooltip = text
        icon?.toolTip = text
    }

    override suspend fun followTheme() {
        if (!isMac) followTaskbar(::taskbarDark, { dark = it })
    }

    override suspend fun retry() {
        for (signal in failed) retryUntil({ waiting?.let { add(it) == null } ?: true })
    }

    override fun close() {
        waiting = null
        icon?.let(SystemTray.getSystemTray()::remove)
        icon = null
    }
}
