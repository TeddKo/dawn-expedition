package dawn.desktop.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import dawn.core.usage.LimitChoice
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.AppState
import dawn.desktop.game.Presence
import dawn.desktop.text.Strings
import dawn.desktop.text.text
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.GroupStyle
import dawn.desktop.ui.ReorderStyle
import dawn.desktop.usage.toolName
import dawn.desktop.usage.windowLabel

/** 사용량 화면 항목의 순서와 표시 여부, 메인 AI 도구와 캐릭터에 연결할 한도를 바꾸는 화면. */
@Composable
fun CustomizeScreen(
    state: AppState,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    var previous by remember { mutableStateOf<AppSettings?>(null) }
    val settings = state.settings
    val latest by rememberUpdatedState(settings)
    val remembered = { previous = latest }
    val change: ((AppSettings) -> AppSettings) -> Unit = {
        remembered()
        update(it)
    }
    val undo = {
        previous?.let { last ->
            update {
                it.copy(
                    leaderTool = last.leaderTool,
                    presence = last.presence,
                    assignment = last.assignment,
                    rows = last.rows,
                )
            }
        }
        previous = null
    }
    val limits = state.usage?.limits.orEmpty()
    val tools = remember(state.detected, settings.disabledTools) { state.tools - settings.disabledTools }
    val available = remember(tools, limits) { availableRows(tools, limits) }
    val rows = orderedRows(settings.rows, available)
    val names = rowNames(tools, limits, settings)
    val toolIds = remember(tools) { tools.mapTo(HashSet()) { it.name } }
    val text = settings.text

    AppScreen(
        text.customize,
        onBack = onBack,
        onUndo = undo,
        leading = { AppButton(text.undo, undo, enabled = previous != null) },
        footer = { AppButton(text.done, onBack) },
    ) {
        rows
            .mapNotNull { row ->
                tools.firstOrNull { it.name == row.id }?.let { it to row }
            }.forEach { (tool, header) ->
                key(tool) {
                    ItemRow(
                        header,
                        names.getValue(header.id),
                        toolIds,
                        available,
                        change,
                        update,
                        remembered,
                        ReorderStyle.Header,
                    )
                    val group =
                        remember(available) { available.filterTo(HashSet()) { it.startsWith("${tool.name}/") } }
                    AppGroup {
                        rows.filter { it.id in group }.forEach { row ->
                            key(row.id) {
                                ItemRow(row, names.getValue(row.id), group, available, change, update, remembered)
                            }
                        }
                    }
                }
            }
        AppGroup(text.characterGroup, style = GroupStyle.List) {
            LeaderControls(settings, tools, change)
            ActorChoice(text.captain, text, settings.assignment.hero, limits) { choice ->
                change { it.copy(assignment = it.assignment.copy(hero = choice)) }
            }
            ActorChoice(text.beast, text, settings.assignment.pet, limits) { choice ->
                change { it.copy(assignment = it.assignment.copy(pet = choice)) }
            }
        }
    }
}

/** 메인 AI 도구와 도구마다의 출전. Customize와 팀 화면이 함께 씀. */
@Composable
fun LeaderControls(
    settings: AppSettings,
    tools: List<Tool>,
    change: ((AppSettings) -> AppSettings) -> Unit,
) {
    val text = settings.text
    val toolLabel = remember(settings.toolNames) { { tool: Tool -> toolName(tool, settings) } }
    AppMenuPicker(
        text.mainTool,
        settings.leaderTool?.takeIf { it in tools },
        listOf(null) + tools,
        { tool -> tool?.let(toolLabel) ?: text.auto },
    ) { tool -> change { it.copy(leaderTool = tool) } }
    tools.forEach { tool ->
        key(tool) {
            val options = if (tool == settings.leaderTool) Presence.entries - Presence.Rest else Presence.entries
            AppMenuPicker(
                text.presenceOf(toolLabel(tool)),
                settings.presence[tool]?.takeIf { it in options } ?: Presence.Auto,
                options,
                text::presenceName,
            ) { presence -> change { it.copy(presence = it.presence + (tool to presence)) } }
        }
    }
}

@Composable
private fun ActorChoice(
    actor: String,
    text: Strings,
    choice: LimitChoice,
    limits: List<LimitReading>,
    onChange: (LimitChoice) -> Unit,
) {
    val selected = choice.window to choice.model
    val options =
        remember(limits, selected) {
            val modelLimits = limits.map { it.id }.filter { it.model != null }.map { it.window to it.model }
            val shared = listOf(LimitWindow.Session, LimitWindow.Weekly) + limits.map { it.id.window }
            (shared.map { it to null as String? } + modelLimits + selected).distinct()
        }
    AppMenuPicker(
        text.limitOf(actor),
        selected,
        options,
        { (window, model) -> windowLabel(window, model, text) },
    ) { (window, model) -> onChange(choice.copy(window = window, model = model)) }
}
