package dawn.desktop.settings

import androidx.compose.runtime.Composable
import dawn.core.usage.LimitReading
import dawn.core.usage.Tool
import dawn.desktop.text.text
import dawn.desktop.ui.AppReorderRow
import dawn.desktop.ui.ReorderStyle
import dawn.desktop.usage.limitName
import dawn.desktop.usage.toolName
import dawn.desktop.usage.windowLabel

/** 항목의 읽어 주는 이름과 보이는 글. */
internal fun rowNames(
    tools: List<Tool>,
    limits: List<LimitReading>,
    settings: AppSettings,
): Map<String, Pair<String, String>> =
    tools
        .flatMap { tool ->
            val name = toolName(tool, settings)
            val own =
                limits.filter { it.id.tool == tool }.map {
                    val spoken = limitName(tool, it.id.window, it.id.model, settings)
                    rowId(it.id) to (spoken to windowLabel(it.id.window, it.id.model, settings.text))
                }
            own + (tool.name to (name to name)) +
                (tokenRowId(tool) to (settings.text.tokenRow(name) to settings.text.tokens))
        }.toMap()

/**
 * [group] 안에서 순서를 바꾸고 표시 여부를 고르는 항목 한 줄.
 *
 * [change]는 되돌릴 수 있는 변경, [onStart]는 순서를 옮기기 시작할 때의 동작.
 */
@Composable
internal fun ItemRow(
    row: RowSetting,
    names: Pair<String, String>,
    group: Set<String>,
    available: List<String>,
    change: ((AppSettings) -> AppSettings) -> Unit,
    update: ((AppSettings) -> AppSettings) -> Unit,
    onStart: () -> Unit = {},
    style: ReorderStyle = ReorderStyle.Check,
) {
    val id = row.id
    AppReorderRow(
        names.first,
        row.visible,
        onCheckedChange = { visible ->
            change { current ->
                val all = orderedRows(current.rows, available)
                current.copy(rows = all.map { if (it.id == id) it.copy(visible = visible) else it })
            }
        },
        onStart = onStart,
        onMove = { delta ->
            update { it.copy(rows = moveWithin(orderedRows(it.rows, available), group, id, delta)) }
        },
        title = names.second,
        style = style,
    )
}
