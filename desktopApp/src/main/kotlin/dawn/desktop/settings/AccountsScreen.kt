package dawn.desktop.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dawn.core.usage.Tool
import dawn.desktop.AppState
import dawn.desktop.text.LocalStrings
import dawn.desktop.text.text
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppNavRow
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSwitch
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppTextField
import dawn.desktop.ui.GroupStyle
import dawn.desktop.ui.ReorderStyle
import dawn.desktop.usage.ClaudeLinkGroup
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.accountStatus
import dawn.desktop.usage.ageText
import dawn.desktop.usage.chosenFolder
import dawn.desktop.usage.monogram
import dawn.desktop.usage.toolName
import kotlinx.coroutines.flow.drop
import java.nio.file.Path

/** 도구마다 한 줄인 계정 목록. [selected]가 있으면 그 계정의 자세한 화면. */
@Composable
fun AccountsScreen(
    state: AppState,
    actions: UsageActions,
    selected: Tool?,
    onSelect: (Tool?) -> Unit,
    onBack: () -> Unit,
) {
    if (selected == null) {
        AppScreen(state.settings.text.accounts, onBack = onBack) {
            AppGroup(style = GroupStyle.List) {
                state.tools.forEach { tool ->
                    AppNavRow(monogram(tool), toolName(tool, state.settings), accountStatus(tool, state)) {
                        onSelect(tool)
                    }
                }
            }
        }
    } else {
        AppScreen(toolName(selected, state.settings), onBack = { onSelect(null) }) {
            key(selected) { Account(selected, state, actions) }
        }
    }
}

@Composable
private fun Account(
    tool: Tool,
    state: AppState,
    actions: UsageActions,
) {
    val enabled = tool !in state.settings.disabledTools
    val text = state.settings.text
    AppGroup(text.account) {
        AppText(text.displayName, dim = true)
        NameField(tool, state.settings.toolNames[tool].orEmpty(), actions.update)
        AppSwitch(text.useTool(tool.name), enabled) { on ->
            actions.update { it.copy(disabledTools = if (on) it.disabledTools - tool else it.disabledTools + tool) }
        }
    }
    if (enabled) Items(tool, state, actions.update)
    if (enabled) Folder(tool, state, actions)
    if (tool == Tool.Claude) {
        val oldest =
            state.usage
                ?.limits
                ?.filter { it.id.tool == tool }
                ?.minByOrNull { it.readAt }
        ClaudeLinkGroup(state.claudeLink, actions, oldest?.let { ageText(it, System.currentTimeMillis(), text) })
    }
}

/** 사용량 화면에 보일 이 도구의 항목. */
@Composable
private fun Items(
    tool: Tool,
    state: AppState,
    update: ((AppSettings) -> AppSettings) -> Unit,
) {
    val tools = state.tools - state.settings.disabledTools
    val limits = state.usage?.limits.orEmpty()
    val available = remember(tools, limits) { availableRows(tools, limits) }
    val group = remember(available) { available.filterTo(HashSet()) { it.startsWith("${tool.name}/") } }
    val names = rowNames(tools, limits, state.settings)
    AppGroup(state.settings.text.shownItems, style = GroupStyle.List) {
        orderedRows(state.settings.rows, available).filter { it.id in group }.forEach { row ->
            key(row.id) {
                val label = names.getValue(row.id)
                ItemRow(row, label, group, available, update, update, style = ReorderStyle.Switch)
            }
        }
    }
}

/** 읽는 기록 폴더와 다른 폴더를 고르는 칸. 터미널의 환경 변수는 Finder로 켠 앱에 없음. */
@Composable
private fun Folder(
    tool: Tool,
    state: AppState,
    actions: UsageActions,
) {
    val text = state.settings.text
    val chosen = state.settings.toolFolders[tool]
    val field = remember { TextFieldState(chosen.orEmpty()) }
    var refused by remember { mutableStateOf(false) }
    AppGroup(text.logFolder) {
        state.usage
            ?.folders
            ?.get(tool)
            ?.let { AppText(it, dim = true) }
        AppTextField(field, text.otherFolder)
        AppButton(text.useFolder, {
            val value = field.text.toString()
            refused = chosenFolder(value, Path.of(System.getProperty("user.home"))) == null
            if (!refused) {
                actions.update { it.copy(toolFolders = it.toolFolders + (tool to value)) }
                actions.refresh()
            }
        })
        if (chosen != null) {
            AppButton(text.defaultFolder, {
                field.clearText()
                actions.update { it.copy(toolFolders = it.toolFolders - tool) }
                actions.refresh()
            })
        }
        if (refused) AppText(text.folderRefused)
    }
}

/** 빈칸이면 도구 이름으로 되돌리는 계정 이름 입력칸. */
@Composable
private fun NameField(
    tool: Tool,
    saved: String,
    update: ((AppSettings) -> AppSettings) -> Unit,
) {
    val field = remember { TextFieldState(saved) }
    val save by rememberUpdatedState(update)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { name ->
            save {
                it.copy(toolNames = if (name.isBlank()) it.toolNames - tool else it.toolNames + (tool to name))
            }
        }
    }
    AppTextField(field, LocalStrings.current.nameOf(tool.name))
}
