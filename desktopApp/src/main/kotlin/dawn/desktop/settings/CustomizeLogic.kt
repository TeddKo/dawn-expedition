package dawn.desktop.settings

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.Tool

/** 저장한 순서를 유지하고 새 항목을 보이는 상태로 뒤에 붙인 목록. 지금 없는 항목의 설정도 유지. */
fun orderedRows(
    saved: List<RowSetting>,
    available: List<String>,
): List<RowSetting> {
    val known = saved.mapTo(HashSet()) { it.id }
    return saved + available.filterNot { it in known }.map { RowSetting(it, visible = true) }
}

/** 한 항목을 [to] 자리로 옮긴 목록. 범위를 벗어나면 그대로. */
fun moveRow(
    rows: List<RowSetting>,
    from: Int,
    to: Int,
): List<RowSetting> {
    if (from !in rows.indices || to !in rows.indices) return rows
    return rows.toMutableList().apply { add(to, removeAt(from)) }
}

/** [group]에 속한 항목끼리의 순서에서 [delta]칸 옮긴 목록. */
fun moveWithin(
    rows: List<RowSetting>,
    group: Set<String>,
    id: String,
    delta: Int,
): List<RowSetting> {
    val members = rows.map { it.id }.filter { it in group }
    val target = members.getOrNull(members.indexOf(id) + delta) ?: return rows
    return moveRow(rows, rows.indexOfFirst { it.id == id }, rows.indexOfFirst { it.id == target })
}

/** 한도 항목의 식별자. */
fun rowId(id: LimitId): String = listOfNotNull(id.tool.name, id.window.name, id.model).joinToString("/")

/** 도구의 토큰 항목 식별자. */
fun tokenRowId(tool: Tool): String = "${tool.name}/tokens"

/** 도구마다 도구, 한도, 토큰 순서의 항목 식별자. */
fun availableRows(
    tools: List<Tool>,
    limits: List<LimitReading>,
): List<String> =
    tools.flatMap { tool ->
        val own = limits.filter { it.id.tool == tool }.sortedBy { it.id.window }
        listOf(tool.name) + own.map { rowId(it.id) } + tokenRowId(tool)
    }
