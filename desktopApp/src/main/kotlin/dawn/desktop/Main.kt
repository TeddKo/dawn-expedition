package dawn.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.application
import dawn.core.statusbar.Activity
import dawn.core.statusbar.GROWTH_MILLIS
import dawn.core.statusbar.touringStage
import dawn.desktop.game.GameStore
import dawn.desktop.game.refreshFor
import dawn.desktop.guide.GuideMemory
import dawn.desktop.popup.PopupScreen
import dawn.desktop.popup.PopupWindow
import dawn.desktop.popup.isDark
import dawn.desktop.popup.popupBoundsAtMouse
import dawn.desktop.popup.shouldOpenOnClick
import dawn.desktop.settings.SettingsStore
import dawn.desktop.settings.appDir
import dawn.desktop.statusbar.StatusItem
import dawn.desktop.statusbar.animate
import dawn.desktop.statusbar.frameMillisOf
import dawn.desktop.statusbar.pictureOf
import dawn.desktop.statusbar.tooltipText
import dawn.desktop.system.MacSystemServices
import dawn.desktop.system.SystemServices
import dawn.desktop.system.WindowsSystemServices
import dawn.desktop.text.text
import dawn.desktop.ui.MacPopup
import dawn.desktop.ui.TrayActions
import dawn.desktop.ui.isMac
import dawn.desktop.ui.trayHost
import dawn.desktop.update.Updater
import dawn.desktop.update.assetSuffix
import dawn.desktop.update.updateSource
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.StatuslineLink
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageRoots
import dawn.desktop.usage.UsageStore
import dawn.desktop.usage.copyToClipboard
import dawn.desktop.usage.readStatuslineLimits
import dawn.desktop.usage.usagePicture
import dawn.desktop.usage.userPath
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.awt.GraphicsEnvironment
import java.io.IOException
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId

private const val ALERT_MILLIS = 60_000L
private const val CLOCK_MILLIS = 10_000L
private const val DAY_MILLIS = 24 * 60 * 60_000L
private const val UPDATE_MILLIS = 60 * 60_000L

fun main() {
    if (isMac) System.setProperty("apple.awt.UIElement", "true")
    val folder = appDir(windows = !isMac, System.getenv(), Path.of(System.getProperty("user.home")))
    val instance = lockInstance(folder) ?: return
    instance.use {
        val link = statuslineLink()
        link.dropOldCopy()
        val model = appModel(link)
        // 처음 실행에도 설정 파일이 있도록 저장.
        model.update { it }
        val system = if (isMac) MacSystemServices() else WindowsSystemServices()
        application { DawnApp(model, link, system) }
    }
}

private fun statuslineLink(): StatuslineLink {
    val home = Path.of(System.getProperty("user.home"))
    val environment = System.getenv()
    val claude = environment["CLAUDE_CONFIG_DIR"]?.takeIf { it.isNotBlank() }?.let { userPath(it, home) }
    return StatuslineLink(
        (claude ?: home.resolve(".claude")).resolve("settings.json"),
        appDir(windows = !isMac, environment, home),
        windows = !isMac,
    )
}

private fun appModel(link: StatuslineLink): AppModel {
    val home = Path.of(System.getProperty("user.home"))
    val environment = System.getenv()
    val folder = appDir(windows = !isMac, environment, home)
    val usage = UsageStore(UsageRoots.from(environment, home), folder.resolve("usage.json"), ZoneId.systemDefault())
    val game = GameStore(folder)
    val settings = SettingsStore(folder.resolve("settings.json"))
    return AppModel(
        settings,
        // 게임이 아직 정산하지 않은 기록까지, 설정에서 고른 폴더에서 읽음.
        collect = { now -> usage.refreshFor(game, now, settings.load().toolFolders) },
        statusline = { readStatuslineLimits(link.limitsFile) },
        clock = System::currentTimeMillis,
        linkStatus = link::status,
        game = game,
        updates = updater(folder),
    )
}

/** 릴리스로 만들어 설치한 앱에서만 새 버전 확인. 버전은 jpackage 실행 파일이 알려 줌. */
private fun updater(folder: Path): Updater? {
    val source = updateSource(System.getProperty("dawn.update")) ?: return null
    val version = System.getProperty("jpackage.app-version") ?: return null
    val suffix = assetSuffix(System.getProperty("os.name"), System.getProperty("os.arch")) ?: return null
    return Updater(folder, version, suffix, source.latest, source.downloads) { Desktop.getDesktop().open(it.toFile()) }
}

@Composable
private fun ApplicationScope.DawnApp(
    model: AppModel,
    link: StatuslineLink,
    system: SystemServices,
) {
    val state by model.state.collectAsState()
    val scope = rememberCoroutineScope()
    var popupAt by remember { mutableStateOf<IntRect?>(null) }
    // 팝업을 닫아도 안내에서 고른 값은 앱이 끝날 때까지 유지.
    val guide = remember { GuideMemory() }
    var popupStart by remember { mutableStateOf(PopupScreen.Usage) }
    var lastHiddenMs by remember { mutableStateOf<Long?>(null) }
    val closePopup = {
        if (popupAt != null) {
            popupAt = null
            lastHiddenMs = uptimeMillis()
        }
    }
    val refresh = { scope.launch { model.refresh() }.let {} }
    val openPopup = { start: PopupScreen ->
        popupStart = start
        popupAt = popupBoundsAtMouse()
        scope.launch {
            model.refresh()
            model.looked()
        }
        Unit
    }
    val shortcutPressed = { openPopup(PopupScreen.Usage) }
    val shown = state.hiddenWhileShared(system.isScreenShared())
    val dark = isDark(state.settings.theme)
    val actions =
        remember(model, link, refresh, dark) {
            UsageActions(
                refresh = refresh,
                copy = {
                    copyToClipboard(usagePicture(model.state.value, System.currentTimeMillis(), dark))
                },
                update = model::update,
                connectClaude = { connect(link).also { refresh() } },
                disconnectClaude = { link.disconnect().also { refresh() } },
                quit = ::exitApplication,
                create = { hero -> scope.launch { model.create(hero) } },
                installUpdate = { scope.launch { model.installUpdate(::exitApplication) } },
                play = { command -> scope.launch { model.send(command) } },
                challenge = { boss -> scope.launch { model.challenge(boss) } },
            )
        }

    LaunchedEffect(model) { model.run() }
    LaunchedEffect(model, state.settings.checkUpdates) {
        while (true) {
            model.checkUpdate()
            delay(UPDATE_MILLIS)
        }
    }
    LaunchedEffect(state.activity) {
        if (state.activity.activity == Activity.Growth) {
            delay(GROWTH_MILLIS)
            model.refresh()
        }
    }
    LaunchedEffect(system) { state.settings.shortcut?.let { system.setShortcut(it, shortcutPressed) } }
    LaunchedEffect(state.usage, state.settings.alerts) {
        while (true) {
            model.sendAlerts(System.currentTimeMillis(), system::notify)
            delay(ALERT_MILLIS)
        }
    }

    StatusBar(
        shown,
        onClick = {
            if (shouldOpenOnClick(uptimeMillis(), popupAt != null, lastHiddenMs)) {
                openPopup(PopupScreen.Usage)
            } else {
                closePopup()
            }
        },
        onRefresh = refresh,
        onSettings = { openPopup(PopupScreen.Settings) },
        popupOpen = popupAt != null,
    )
    popupAt?.let { PopupWindow(shown, actions, system, it, popupStart, shortcutPressed, closePopup, guide) }
}

/** 움직이는 상태바 그림과 메뉴. 그림이 바뀔 때 팝업까지 다시 그리지 않도록 프레임 상태를 여기에만 보관. */
@Composable
private fun ApplicationScope.StatusBar(
    shown: AppState,
    onClick: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    popupOpen: Boolean,
) {
    val click by rememberUpdatedState(onClick)
    val refresh by rememberUpdatedState(onRefresh)
    val settings by rememberUpdatedState(onSettings)
    val text = shown.settings.text
    val tray =
        remember {
            val menu =
                listOf(
                    text.refresh to { refresh() },
                    text.settings to { settings() },
                    text.quit to ::exitApplication,
                )
            trayHost(TrayActions({ click() }, menu))
        }
    LaunchedEffect(tray, text) { tray.relabel(listOf(text.refresh, text.settings, text.quit), text.menuFont) }
    DisposableEffect(tray) { onDispose(tray::close) }
    LaunchedEffect(tray) { tray.retry() }
    LaunchedEffect(tray, popupOpen) { tray.followTheme() }
    val frame = remember { mutableIntStateOf(0) }
    val still = shown.settings.stillPicture
    val frameMillis = frameMillisOf(shown)
    val visible = tray.visible
    LaunchedEffect(still, visible, frameMillis) { animate(still, visible, frameMillis, frame) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(shown, visible) {
        do {
            now = System.currentTimeMillis()
            delay(CLOCK_MILLIS)
        } while (visible)
    }
    val picture = pictureOf(shown, 0, tray.dark, touringStage(now), now)
    val wide = isMac && MacPopup.available && isRetina()
    StatusItem(tray, picture, wide, tooltipText(shown, LocalDate.now())) { frame.intValue }
}

private fun connect(link: StatuslineLink): Boolean =
    try {
        link.connect()
        link.status() == LinkStatus.Connected
    } catch (_: IOException) {
        false
    }

private fun uptimeMillis(): Long = System.nanoTime() / 1_000_000

private fun isRetina(): Boolean =
    GraphicsEnvironment
        .getLocalGraphicsEnvironment()
        .defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX >= 2
