package dawn.desktop.popup

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import dawn.core.usage.Tool
import dawn.desktop.AppState
import dawn.desktop.bag.BagScreen
import dawn.desktop.dex.DexScreen
import dawn.desktop.game.GameNav
import dawn.desktop.guide.GuideMemory
import dawn.desktop.guide.GuideScreen
import dawn.desktop.quest.QuestActions
import dawn.desktop.quest.QuestScreen
import dawn.desktop.settings.AccountsScreen
import dawn.desktop.settings.CustomizeScreen
import dawn.desktop.settings.SettingsScreen
import dawn.desktop.settings.ThemeSetting
import dawn.desktop.system.SystemServices
import dawn.desktop.team.TeamScreen
import dawn.desktop.text.LocalStrings
import dawn.desktop.text.text
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.MacPopup
import dawn.desktop.ui.MacPopupWindow
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageScreen
import dawn.desktop.village.VillageScreen
import kotlinx.coroutines.delay
import java.awt.Desktop
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Toolkit
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener

private val popupSize = IntSize(360, 600)
private const val TICK_MILLIS = 60_000L

/** 상태바 아이콘에서 여는 팝업. macOS는 SwiftUI, Windows와 SwiftUI를 쓸 수 없는 macOS는 Compose 창. */
@Composable
fun PopupWindow(
    state: AppState,
    actions: UsageActions,
    system: SystemServices,
    bounds: IntRect,
    start: PopupScreen,
    onShortcut: () -> Unit,
    onClose: () -> Unit,
    guide: GuideMemory = remember { GuideMemory() },
) {
    val dark = isDark(state.settings.theme)
    val now =
        produceState(System.currentTimeMillis(), state) {
            while (true) {
                value = System.currentTimeMillis()
                delay(TICK_MILLIS)
            }
        }
    if (MacPopup.available) {
        MacPopupWindow(bounds.topLeft, bounds.size, dark, onClose) {
            PopupContent(state, now::value, actions, system, start, onShortcut, guide)
        }
    } else {
        ComposePopup(bounds, state.settings.text.appName, onClose) {
            AppTheme(dark) { PopupContent(state, now::value, actions, system, start, onShortcut, guide) }
        }
    }
}

@Composable
private fun ComposePopup(
    bounds: IntRect,
    title: String,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) = Window(
    onCloseRequest = onClose,
    state =
        remember(bounds) {
            WindowState(
                position = WindowPosition(bounds.left.dp, bounds.top.dp),
                size = DpSize(bounds.width.dp, bounds.height.dp),
            )
        },
    title = title,
    undecorated = true,
    resizable = false,
    alwaysOnTop = true,
    onKeyEvent = closeOnEscape(onClose),
) {
    DisposableEffect(window) {
        val listener =
            object : WindowFocusListener {
                override fun windowGainedFocus(event: WindowEvent) = Unit

                override fun windowLostFocus(event: WindowEvent) = onClose()
            }
        window.addWindowFocusListener(listener)
        bringAppToFront()
        window.toFront()
        window.requestFocus()
        onDispose { window.removeWindowFocusListener(listener) }
    }
    content()
}

/** 상태바 앱의 활성화. macOS에서는 활성 앱이 아니면 창이 포커스를 못 받는 데 대한 조치. */
private fun bringAppToFront() {
    val desktop = if (Desktop.isDesktopSupported()) Desktop.getDesktop() else return
    if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) desktop.requestForeground(true)
}

/** 안쪽이 쓰지 않은 Esc로 팝업을 닫는 창의 키 처리. 열린 메뉴가 있으면 메뉴가 먼저 사용. */
internal fun closeOnEscape(onClose: () -> Unit): (KeyEvent) -> Boolean =
    { event ->
        val escape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
        if (escape) onClose()
        escape
    }

/** 테마 설정에 따른 어두운 화면 여부. */
@Composable
internal fun isDark(theme: ThemeSetting): Boolean =
    when (theme) {
        ThemeSetting.System -> isSystemInDarkTheme()
        ThemeSetting.Light -> false
        ThemeSetting.Dark -> true
    }

/** 팝업 안의 화면. */
enum class PopupScreen { Usage, Customize, Accounts, Settings, Guide, Quest, Team, Bag, Village, Dex }

/** 아래 탐색 줄의 화면. 순서는 [dawn.desktop.game.GameNav]의 탭. */
private val navScreens =
    listOf(PopupScreen.Usage, PopupScreen.Quest, PopupScreen.Team, PopupScreen.Bag, PopupScreen.Village)

/** 지금 화면을 그리는 팝업 내용. 새로 만들면 [start]에서 시작. */
@Composable
internal fun PopupContent(
    state: AppState,
    now: () -> Long,
    actions: UsageActions,
    system: SystemServices,
    start: PopupScreen = PopupScreen.Usage,
    onShortcut: () -> Unit = {},
    guide: GuideMemory = remember { GuideMemory() },
) {
    var screen by remember(start) { mutableStateOf(start) }
    var account by remember(start) { mutableStateOf<Tool?>(null) }
    val tab = remember(start) { mutableStateOf(state.settings.defaultTab) }
    val back = { screen = PopupScreen.Usage }
    val section = remember(start) { mutableIntStateOf(0) }
    val game = state.game
    // 원정대를 만들기 전에는 갈 곳이 없어 탐색 줄을 두지 않음.
    val nav: (@Composable () -> Unit)? =
        game?.let { { GameNav(navScreens.indexOf(screen).coerceAtLeast(0)) { screen = navScreens[it] } } }
    CompositionLocalProvider(LocalStrings provides state.settings.text) {
        when (screen) {
            PopupScreen.Usage -> {
                UsageScreen(
                    state.copy(hires = guide.offered(state.hires)),
                    now,
                    actions,
                    tab,
                    nav = nav,
                ) { next, tool ->
                    account = tool
                    screen = next
                }
            }

            PopupScreen.Quest, PopupScreen.Team, PopupScreen.Bag, PopupScreen.Village, PopupScreen.Dex -> {
                if (game == null || nav == null) {
                    AppScreen(state.settings.text.appName, onBack = back) {}
                } else if (screen == PopupScreen.Quest) {
                    val quest = QuestActions(actions.play, actions.challenge) { screen = PopupScreen.Dex }
                    QuestScreen(state, game, now, quest, section, nav)
                } else if (screen == PopupScreen.Team) {
                    TeamScreen(state, game, actions.play, actions.update, nav)
                } else if (screen == PopupScreen.Bag) {
                    BagScreen(game, actions.play, nav)
                } else if (screen == PopupScreen.Village) {
                    VillageScreen(game, actions.play, nav)
                } else {
                    DexScreen(game) { screen = PopupScreen.Quest }
                }
            }

            PopupScreen.Customize -> {
                CustomizeScreen(state, actions.update, back)
            }

            PopupScreen.Accounts -> {
                AccountsScreen(state, actions, account, { account = it }, back)
            }

            PopupScreen.Settings -> {
                SettingsScreen(state, actions, system, onShortcut, back)
            }

            PopupScreen.Guide -> {
                GuideScreen(state, account, guide, actions.create, back)
            }
        }
    }
}

/** 지금 마우스가 있는 화면 안의 팝업 위치와 크기. */
fun popupBoundsAtMouse(): IntRect {
    val pointer = MouseInfo.getPointerInfo()
    val screen =
        pointer?.device?.defaultConfiguration
            ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val bounds = screen.bounds
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(screen)
    val workArea =
        IntRect(
            bounds.x + insets.left,
            bounds.y + insets.top,
            bounds.x + bounds.width - insets.right,
            bounds.y + bounds.height - insets.bottom,
        )
    val click = pointer?.location?.let { IntOffset(it.x, it.y) } ?: workArea.topRight
    return popupBounds(click, workArea, popupSize)
}
