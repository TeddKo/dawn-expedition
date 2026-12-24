package dawn.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import dawn.core.usage.AlertKind
import dawn.desktop.AppState
import dawn.desktop.system.SystemServices
import dawn.desktop.text.Language
import dawn.desktop.text.text
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppIcon
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSlider
import dawn.desktop.ui.AppSwitch
import dawn.desktop.ui.AppTabs
import dawn.desktop.ui.GroupStyle
import dawn.desktop.update.UpdateRows
import dawn.desktop.usage.ClaudeLinkGroup
import dawn.desktop.usage.UsageActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val shortcuts = listOf(null, "Ctrl+Alt+D", "Ctrl+Alt+U", "Ctrl+Shift+U")

private val numberSources = listOf(NumberSource.Pet, NumberSource.Hero, NumberSource.Off)

private val tabIcons = listOf(AppIcon.Settings, AppIcon.Display, AppIcon.Alerts, AppIcon.Advanced)

private typealias Update = ((AppSettings) -> AppSettings) -> Unit

/** 일반, 표시, 알림, 고급 탭의 설정 화면. [onShortcut]은 전역 단축키를 눌렀을 때의 동작. */
@Composable
fun SettingsScreen(
    state: AppState,
    actions: UsageActions,
    system: SystemServices,
    onShortcut: () -> Unit,
    onBack: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    val saved by rememberUpdatedState(state.settings.launchAtLogin)
    val update by rememberUpdatedState(actions.update)
    var loginChanged by remember(system) { mutableStateOf(false) }
    LaunchedEffect(system) {
        val real = withContext(Dispatchers.IO) { system.launchAtLogin() }
        if (real != null && !loginChanged && real != saved) update { it.copy(launchAtLogin = real) }
    }
    val text = state.settings.text
    AppScreen(
        text.settingsTitle,
        onBack = onBack,
        header = { AppTabs(text.settingsTabsName, text.settingsTabs, tabIcons, tab) { tab = it } },
    ) {
        when (tab) {
            0 -> {
                General(state.settings, actions.update, system, onShortcut) { loginChanged = true }
                Update(state, actions)
            }

            1 -> {
                Display(state.settings, actions.update, system)
            }

            2 -> {
                Alerts(state.settings, actions.update, system)
            }

            else -> {
                Advanced(state, actions, system)
            }
        }
    }
}

@Composable
private fun General(
    settings: AppSettings,
    update: Update,
    system: SystemServices,
    onShortcut: () -> Unit,
    onLoginChanged: () -> Unit,
) {
    var loginFailed by remember { mutableStateOf(false) }
    var shortcutFailed by remember { mutableStateOf(false) }
    val text = settings.text
    AppGroup(style = GroupStyle.List) {
        AppMenuPicker(
            text.language,
            settings.language,
            Language.entries,
            {
                when (it) {
                    Language.Auto -> text.auto
                    Language.Korean -> "한국어"
                    Language.English -> "English"
                    Language.Japanese -> "日本語"
                }
            },
        ) { language -> update { it.copy(language = language) } }
    }
    AppGroup(text.startGroup, style = GroupStyle.List) {
        if (system.launchAtLoginSupported) {
            val failure = if (loginFailed) text.launchFailed else ""
            AppSwitch(text.launchAtLogin, settings.launchAtLogin, failure) { on ->
                loginFailed = !system.setLaunchAtLogin(on)
                if (!loginFailed) {
                    onLoginChanged()
                    update { it.copy(launchAtLogin = on) }
                }
            }
        }
        AppMenuPicker(
            text.firstTab,
            settings.defaultTab,
            UsageTab.entries,
            { if (it == UsageTab.Priority) text.priorityTab else text.allTab },
        ) { tab -> update { it.copy(defaultTab = tab) } }
        if (system.shortcutSupported) {
            val failure = if (shortcutFailed) text.shortcutFailed else ""
            AppMenuPicker(text.shortcut, settings.shortcut, shortcuts, { it ?: text.none }, failure) { keys ->
                shortcutFailed = !system.setShortcut(keys, onShortcut)
                update { it.copy(shortcut = keys.takeUnless { shortcutFailed }) }
            }
        }
    }
    AppGroup(text.lookGroup, style = GroupStyle.List) {
        AppMenuPicker(
            text.theme,
            settings.theme,
            ThemeSetting.entries,
            text::themeName,
        ) { theme -> update { it.copy(theme = theme) } }
        AppMenuPicker(
            text.timeFormat,
            settings.timeFormat,
            TimeFormat.entries,
            text::timeFormatName,
        ) { format -> update { it.copy(timeFormat = format) } }
    }
}

@Composable
private fun Display(
    settings: AppSettings,
    update: Update,
    system: SystemServices,
) {
    val text = settings.text
    AppGroup(text.usageGroup, style = GroupStyle.List) {
        val word = { used: Boolean -> if (used) text.usedWord else text.leftWord }
        AppMenuPicker(text.usageShown, settings.showUsed, listOf(false, true), word) { used ->
            update { it.copy(showUsed = used) }
        }
        AppMenuPicker(
            text.resetTime,
            settings.exactResetTime,
            listOf(false, true),
            { if (it) text.clockTime else text.remainingTime },
        ) { exact -> update { it.copy(exactResetTime = exact) } }
        AppSwitch(text.paceMarks, settings.paceMarks) { on -> update { it.copy(paceMarks = on) } }
    }
    AppGroup(text.statusBarGroup, style = GroupStyle.List) {
        if (system.statusTextSupported) {
            AppMenuPicker(
                text.statusNumber,
                settings.numberSource,
                numberSources,
                text::numberName,
            ) { source -> update { it.copy(numberSource = source) } }
        }
        AppSwitch(text.stillPicture, settings.stillPicture) { on -> update { it.copy(stillPicture = on) } }
    }
}

@Composable
private fun Alerts(
    settings: AppSettings,
    update: Update,
    system: SystemServices,
) {
    var denied by remember { mutableStateOf<AlertKind?>(null) }
    val thresholds = settings.thresholds
    val text = settings.text
    AppGroup(text.thresholdGroup, style = GroupStyle.List) {
        Threshold(text.warningThreshold, thresholds.warning, WARNING_RANGE) { value ->
            update { it.copy(thresholds = it.thresholds.withWarning(value)) }
        }
        Threshold(text.criticalThreshold, thresholds.critical, CRITICAL_RANGE) { value ->
            update { it.copy(thresholds = it.thresholds.withCritical(value)) }
        }
    }
    if (!system.notificationsSupported) return
    val enabled = settings.alerts
    AppGroup(text.alertGroup, style = GroupStyle.List) {
        AlertKind.entries.forEach { kind ->
            AppSwitch(text.alertName(kind), kind in enabled, if (denied == kind) text.noPermission else "") { on ->
                val enable = { update { it.copy(alerts = if (on) it.alerts + kind else it.alerts - kind) } }
                if (on) {
                    system.requestNotificationPermission { granted ->
                        denied = kind.takeUnless { granted }
                        if (granted) enable()
                    }
                } else {
                    if (denied == kind) denied = null
                    enable()
                }
            }
        }
    }
}

@Composable
private fun Advanced(
    state: AppState,
    actions: UsageActions,
    system: SystemServices,
) {
    ClaudeLinkGroup(state.claudeLink, actions)
    if (system.isScreenShared() != null) {
        AppGroup(state.settings.text.privacyGroup, style = GroupStyle.List) {
            AppSwitch(state.settings.text.hideWhileSharing, state.settings.hideWhileSharing) { on ->
                actions.update { it.copy(hideWhileSharing = on) }
            }
        }
    }
}

@Composable
private fun Update(
    state: AppState,
    actions: UsageActions,
) {
    val text = state.settings.text
    AppGroup(text.updateGroup, style = GroupStyle.List) {
        AppSwitch(text.checkUpdates, state.settings.checkUpdates, text.checkUpdatesHelp) { on ->
            actions.update { it.copy(checkUpdates = on) }
        }
        UpdateRows(state.update, text, actions.installUpdate)
    }
}

/** 5 단위로 움직이는 기준 밀대. */
@Composable
private fun Threshold(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) = AppSlider(
    label,
    value.toFloat(),
    { onChange(it.roundToInt()) },
    range.first.toFloat()..range.last.toFloat(),
    steps = (range.last - range.first) / THRESHOLD_GAP - 1,
    valueText = "$value%",
)
