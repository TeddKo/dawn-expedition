package dawn.desktop.usage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import dawn.core.game.GameCommand
import dawn.core.statusbar.touringStage
import dawn.core.usage.LimitReading
import dawn.core.usage.PriorityItem
import dawn.core.usage.PriorityKind
import dawn.core.usage.Tool
import dawn.core.usage.leftPercent
import dawn.core.usage.outdated
import dawn.core.usage.paceOf
import dawn.core.usage.prioritize
import dawn.core.usage.stale
import dawn.desktop.AppState
import dawn.desktop.game.NewHero
import dawn.desktop.game.reportLine
import dawn.desktop.popup.PopupScreen
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.UsageTab
import dawn.desktop.settings.availableRows
import dawn.desktop.settings.orderedRows
import dawn.desktop.settings.rowId
import dawn.desktop.settings.tokenRowId
import dawn.desktop.statusbar.LastShot
import dawn.desktop.statusbar.drawPopupScene
import dawn.desktop.statusbar.pictureOf
import dawn.desktop.statusbar.sceneCaption
import dawn.desktop.text.LocalStrings
import dawn.desktop.text.Strings
import dawn.desktop.text.text
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppIcon
import dawn.desktop.ui.AppIconButton
import dawn.desktop.ui.AppLimitRow
import dawn.desktop.ui.AppMenuButton
import dawn.desktop.ui.AppNote
import dawn.desktop.ui.AppPicture
import dawn.desktop.ui.AppRingRow
import dawn.desktop.ui.AppScene
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppStatusLine
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppTextButton
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.AppValueRow
import dawn.desktop.ui.GroupStyle
import dawn.desktop.ui.LimitLine
import dawn.desktop.ui.MeterTone
import dawn.desktop.ui.RowClicks
import dawn.desktop.update.UpdateRows
import kotlinx.coroutines.delay
import java.awt.image.BufferedImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.imageio.ImageIO

private const val PICTURE_WIDTH = 360
private const val PICTURE_SCALE = 2
private const val SECOND_MILLIS = 1_000L

/** 사용량 화면에서 하는 일. [connectClaude]는 연결에 성공하면 true, [disconnectClaude]는 해제 결과. */
class UsageActions(
    val refresh: () -> Unit,
    val copy: () -> Unit,
    val update: ((AppSettings) -> AppSettings) -> Unit,
    val connectClaude: () -> Boolean,
    val disconnectClaude: () -> UnlinkResult,
    val quit: () -> Unit = {},
    val create: (NewHero) -> Unit = {},
    val installUpdate: () -> Unit = {},
    val play: (GameCommand) -> Unit = {},
    /** 직접 도전. null은 앞을 막은 지역 보스, 아니면 이긴 보스와 다시. */
    val challenge: (String?) -> Unit = {},
)

/**
 * 장면, 탭, 먼저 볼 것이나 도구별 전체 사용량, 아래 줄로 된 화면.
 *
 * [now]는 시각을 쓰는 내용 안에서만 호출. [clock]은 갱신까지 남은 초를 세는 시계.
 * [open]의 도구는 계정 화면에서 바로 열 계정.
 */
@Composable
fun UsageScreen(
    state: AppState,
    now: () -> Long,
    actions: UsageActions,
    tab: MutableState<UsageTab> = remember { mutableStateOf(state.settings.defaultTab) },
    clock: () -> Long = System::currentTimeMillis,
    nav: (@Composable () -> Unit)? = null,
    open: (PopupScreen, Tool?) -> Unit = { _, _ -> },
) {
    var shown by tab
    val text = state.settings.text
    AppScreen(
        header = {
            PartyScene(state, now())
            AppSegmented(
                text.view,
                listOf(text.priorityTab, text.allTab),
                shown.ordinal,
            ) { shown = UsageTab.entries[it] }
        },
        leading = { RefreshCountdown(state.refreshedAt, clock, text, actions.refresh) },
        footer = {
            if (shown == UsageTab.All) AppButton(text.customize, { open(PopupScreen.Customize, null) })
            AppIconButton(AppIcon.Copy, text.copy, actions.copy)
            AppMenuButton(AppIcon.Settings, text.more, listOf(text.accounts, text.settings, text.quit)) { index ->
                when (index) {
                    0 -> open(PopupScreen.Accounts, null)
                    1 -> open(PopupScreen.Settings, null)
                    else -> actions.quit()
                }
            }
        },
        nav = nav,
    ) {
        val at = now()
        val usage = state.usage
        GameNotes(state) { open(PopupScreen.Guide, it) }
        if (usage == null) {
            AppText(text.reading, dim = true)
        } else if (shown == UsageTab.Priority) {
            PriorityList(state, usage, at, actions) { open(PopupScreen.Accounts, it) }
        } else {
            ToolCards(state, usage, at, actions) { open(PopupScreen.Accounts, it) }
        }
        UpdateRows(state.update, text, actions.installUpdate)
    }
}

/** 저장에 생긴 문제와 만들 수 있는 캐릭터 자리. 안내는 누를 때만 열림. */
@Composable
private fun GameNotes(
    state: AppState,
    openGuide: (Tool) -> Unit,
) {
    val text = state.settings.text
    state.saveTrouble?.let { AppNote(text.saveTrouble(it)) }
    state.report?.let { report ->
        AppNote(text.reportLine(report))
        report.note?.let { AppText(text.noteText(it.kind, it.value), dim = true) }
    }
    state.game?.defeat?.let { AppText(text.defeatText(it), dim = true) }
    state.hires.forEach { hire ->
        val line = if (hire.first) text.hireFirst else text.hireMore(toolName(hire.tool, state.settings))
        AppNote(line, monogram(hire.tool), text.hireStart) { openGuide(hire.tool) }
    }
}

/** 다음 갱신까지 남은 초. 매초 바뀌는 값은 이 함수 안에서만 읽음. */
@Composable
private fun RefreshCountdown(
    refreshedAt: Long?,
    clock: () -> Long,
    text: Strings,
    refresh: () -> Unit,
) {
    val countdown by produceState(countdownText(refreshedAt, clock(), text), refreshedAt, text) {
        while (true) {
            value = countdownText(refreshedAt, clock(), text)
            delay(SECOND_MILLIS)
        }
    }
    AppTextButton(countdown, text.refresh, refresh)
}

/** 클립보드에 복사할 사용량 그림. 사용자가 붙인 계정 이름 대신 도구 이름을 사용. */
fun usagePicture(
    state: AppState,
    now: Long,
    dark: Boolean,
): BufferedImage {
    val hidden = state.copy(settings = state.settings.copy(toolNames = emptyMap()))
    val png =
        renderPicture(PICTURE_WIDTH * PICTURE_SCALE, Density(PICTURE_SCALE.toFloat())) { onHeight ->
            AppTheme(dark) {
                AppPicture(onHeight) {
                    CompositionLocalProvider(LocalStrings provides hidden.settings.text) {
                        AppText(hidden.settings.text.usageTitle)
                        PartyScene(
                            hidden.copy(settings = hidden.settings.copy(stillPicture = true)),
                            now,
                            copied = true,
                        )
                        hidden.usage?.let { ToolCards(hidden, it, now, actions = null) {} }
                    }
                }
            }
        }
    return ImageIO.read(png.inputStream())
}

/** 내용의 높이를 잰 뒤 그 높이로 다시 그린 PNG. */
private fun renderPicture(
    width: Int,
    density: Density,
    content: @Composable (onHeight: (Int) -> Unit) -> Unit,
): ByteArray {
    var height = 0
    val measure = ImageComposeScene(width, width * 8, density) { content { height = it } }
    try {
        measure.render()
    } finally {
        measure.close()
    }
    val scene = ImageComposeScene(width, height, density) { content {} }
    try {
        return checkNotNull(scene.render().encodeToData()).bytes
    } finally {
        scene.close()
    }
}

/** 원정대가 지금 하는 일을 보여주는 움직이는 장면과 그 아래 한 줄. */
@Composable
private fun PartyScene(
    state: AppState,
    now: Long,
    copied: Boolean = false,
) {
    val picture = pictureOf(state, 0, dark = false, stage = touringStage(now), now = now)
    val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
    // 같은 프레임의 모습은 한 번만 계산해 비교와 그리기에 함께 씀.
    val shots = remember(picture, hour) { LastShot(picture, hour) }
    val draw: DrawScope.(Int) -> Unit = remember(shots) { { drawPopupScene(picture, it, hour, shots.at(it)) } }
    val label = listOf(sceneCaption(state, now), energyText(state, now)).filter { it.isNotEmpty() }
    AppScene(label.joinToString(" · "), !state.settings.stillPicture, shots::at, draw)
    val line = partyLine(state, now)
    if (copied) AppText(line, dim = true) else AppStatusLine(line)
}

private fun UsageActions.clicks() =
    RowClicks(
        amount = { update { it.copy(showUsed = !it.showUsed) } },
        time = { update { it.copy(exactResetTime = !it.exactResetTime) } },
    )

/** 한 줄의 값. [spoken]은 설명 글의 앞에 두는 전체 이름. */
private fun limitLine(
    settings: AppSettings,
    reading: LimitReading,
    now: Long,
    name: String,
    spoken: String,
): LimitLine {
    val zone = ZoneId.systemDefault()
    val text = settings.text
    val left = leftPercent(reading, now)
    val pace = paceOf(reading, now)
    val tone =
        when {
            left <= settings.thresholds.critical -> MeterTone.Critical
            left <= settings.thresholds.warning -> MeterTone.Warning
            else -> MeterTone.Good
        }
    if (reading.outdated(now)) {
        return LimitLine(
            name = name,
            ratio = 0f,
            tone = MeterTone.Warning,
            amount = "—",
            time = text.reset,
            help =
                listOf(spoken, text.noValueAfterReset, ageText(reading, now, text), text.claudeRefreshHelp)
                    .joinToString(" · "),
            spoken = spoken,
            mark = null,
        )
    }
    val help =
        listOfNotNull(
            spoken,
            amountText(left, settings.showUsed, text),
            resetText(reading.resetsAt, now, settings.exactResetTime, settings.timeFormat, zone, text),
            pace?.runsOutAt?.let { text.runsOut(remainingText((it - now).coerceAtLeast(0), text)) },
            ageText(reading, now, text),
        ).joinToString(" · ")
    return LimitLine(
        name = name,
        ratio = ratio(left, settings),
        tone = tone,
        amount = "${if (settings.showUsed) 100 - left else left}%",
        time = shortResetText(reading.resetsAt, now, settings.exactResetTime, settings.timeFormat, zone, text),
        help = help,
        spoken = spoken,
        mark = pace?.takeIf { settings.paceMarks }?.let { ratio(100 - it.evenUsedPercent.toInt(), settings) },
    )
}

@Composable
private fun PriorityList(
    state: AppState,
    usage: UsageSnapshot,
    now: Long,
    actions: UsageActions,
    openAccount: (Tool) -> Unit,
) {
    val items = prioritize(usage.limits, state.settings.thresholds, now)
    val text = state.settings.text
    if (items.isEmpty() && usage.limits.isNotEmpty()) AppText(text.allFine, dim = true)
    PrioritySection(text.runningOut, PriorityKind.RunningOut, items, state.settings, now, actions)
    PrioritySection(text.useItOrLoseIt, PriorityKind.UseItOrLoseIt, items, state.settings, now, actions)
    val problems =
        (state.tools - state.settings.disabledTools).mapNotNull { tool ->
            when {
                tool in usage.unreadable -> {
                    tool to text.recordUnreadable
                }

                tool == Tool.Claude && state.claudeLink != LinkStatus.Connected -> {
                    tool to text.limitLink(text.link(state.claudeLink))
                }

                usage.limits.any { it.id.tool == tool && tool == Tool.Claude && it.stale(now) } -> {
                    tool to text.limitStale
                }

                else -> {
                    null
                }
            }
        }
    if (problems.isNotEmpty()) {
        AppGroup(text.needsCheck, style = GroupStyle.Plain) {
            problems.forEach { (tool, reason) ->
                AppNote(
                    text.problem(toolName(tool, state.settings), reason),
                    monogram(tool),
                    text.check,
                ) { openAccount(tool) }
            }
        }
    }
    PrioritySection(text.usedUp, PriorityKind.UsedUp, items, state.settings, now, actions)
}

@Composable
private fun PrioritySection(
    title: String,
    kind: PriorityKind,
    items: List<PriorityItem>,
    settings: AppSettings,
    now: Long,
    actions: UsageActions,
) {
    val own = items.filter { it.kind == kind }
    if (own.isEmpty()) return
    AppGroup(title, style = GroupStyle.Plain) {
        own.forEach { item ->
            val id = item.reading.id
            val account = toolName(id.tool, settings)
            val name = windowLabel(id.window, id.model, settings.text)
            val line = limitLine(settings, item.reading, now, name, "$account $name")
            val amount = amountText(item.leftPercent, settings.showUsed, settings.text)
            val dim = kind == PriorityKind.UsedUp
            val title = "$account · ${ageText(item.reading, now, settings.text)}"
            AppRingRow(line.copy(amount = amount), title, monogram(id.tool), dim, actions.clicks())
        }
    }
}

/** 도구별 카드. [actions]가 null이면 누를 것이 없는 그림용. */
@Composable
private fun ToolCards(
    state: AppState,
    usage: UsageSnapshot,
    now: Long,
    actions: UsageActions?,
    openAccount: (Tool) -> Unit,
) {
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val tools = state.tools - state.settings.disabledTools
    val text = state.settings.text
    val rows = orderedRows(state.settings.rows, availableRows(tools, usage.limits))
    val visible = rows.filter { it.visible }.map { it.id }
    val limitsByRow = usage.limits.associateBy { rowId(it.id) }
    visible.mapNotNull { id -> tools.firstOrNull { it.name == id } }.forEach { tool ->
        AppGroup(tool.name, monogram(tool)) {
            val account = state.settings.toolNames[tool] ?: text.defaultAccount
            AppText(account, dim = true)
            val own = usage.limits.filter { it.id.tool == tool }
            own.minByOrNull { it.readAt }?.let { AppText(text.limitAge(ageText(it, now, text)), dim = true) }
            if (tool in usage.unreadable) AppValueRow(text.record, text.unreadableKept)
            if (actions != null && tool == Tool.Claude && own.any { it.stale(now) }) AppNote(text.claudeRefreshHelp)
            visible.filter { it.startsWith("${tool.name}/") }.forEach { id ->
                limitsByRow[id]?.let {
                    val name = windowLabel(it.id.window, it.id.model, text)
                    val spoken = limitName(tool, it.id.window, it.id.model, state.settings)
                    AppLimitRow(limitLine(state.settings, it, now, name, spoken), actions?.clicks())
                }
                if (id == tokenRowId(tool)) Tokens(usage, tool, today, text)
            }
            val empty = usage.limits.none { it.id.tool == tool }
            val unlinked = tool == Tool.Claude && state.claudeLink != LinkStatus.Connected
            if (actions != null && (empty || unlinked)) MissingLimit(tool, state.claudeLink, openAccount)
        }
    }
}

@Composable
private fun Tokens(
    usage: UsageSnapshot,
    tool: Tool,
    today: LocalDate,
    text: Strings,
) {
    val byDay = usage.tokensByDay[tool]
    when {
        byDay == null -> {
            AppValueRow(text.tokens, if (tool in usage.unreadable) text.unreadable else text.noRecentRecord)
        }

        else -> {
            listOf(text.today to 1L, text.week to 7L, text.month to 30L).forEach { (name, days) ->
                val tokens = tokensWithin(byDay, today, days)
                val unread = tokens == 0L && tool in usage.unreadable
                AppValueRow(name, if (unread) text.unreadable else text.tokenCount(tokens, tokenText(tokens)))
            }
        }
    }
}

/** 읽은 한도가 없거나 연결이 필요한 이유 한 줄. */
@Composable
private fun MissingLimit(
    tool: Tool,
    link: LinkStatus,
    openAccount: (Tool) -> Unit,
) {
    val text = LocalStrings.current
    if (tool == Tool.Kimi || tool == Tool.Copilot) {
        AppNote(text.limitOnlyWhenBlocked(tool.name))
    } else if (tool != Tool.Claude) {
        AppNote(text.limitAfterUse(tool.name))
    } else if (link == LinkStatus.Connected) {
        AppNote(text.limitAfterAnswer)
    } else {
        AppNote(text.limitLink(text.link(link)), button = text.connect) { openAccount(tool) }
    }
}

private fun ratio(
    leftPercent: Int,
    settings: AppSettings,
): Float = (if (settings.showUsed) 100 - leftPercent else leftPercent) / 100f
