package dawn.core.expedition

import dawn.core.game.GameState
import dawn.core.game.ToolUsage
import dawn.core.usage.Tool

private const val DAY_MILLIS = 24 * 60 * 60_000L

/** 시각 순서로 훑는 사용 기록. 부르는 시각은 늘어나기만 해야 함. */
internal class TokenLog(
    private val usage: Usage,
    state: GameState,
) {
    private val spent = usage.spent.sortedBy { it.at }
    private val installedAt = state.installedAt
    private val installZone = state.installZone ?: usage.zoneOffset
    private val dayCut = state.dayCut
    private var counted = 0
    private var from = 0
    private var to = 0
    private val window = LongArray(Tool.entries.size)
    private val days = mutableMapOf<Tool, MutableMap<Long, Long>>()
    private val early = mutableMapOf<Tool, Long>()

    /** ([after], [until]] 사이의 도구별 토큰. */
    fun between(
        after: Long,
        until: Long,
    ): Map<Tool, Long> {
        while (to < spent.size && spent[to].at <= until) {
            window[spent[to].tool.ordinal] += spent[to].tokens
            to++
        }
        while (from < to && spent[from].at <= after) {
            window[spent[from].tool.ordinal] -= spent[from].tokens
            from++
        }
        return Tool.entries.filter { window[it.ordinal] > 0 }.associateWith { window[it.ordinal] }
    }

    /**
     * [until] 전까지의 도구와 날짜별 합계. 늦게 읽은 기록도 담음.
     *
     * 설치 전 기록은 설치한 시간대에서 설치한 날의 것만 담아 시간대를 옮겨도 같은 기록.
     */
    fun totals(until: Long): Map<Tool, ToolUsage> {
        val zone = usage.zoneOffset
        while (counted < spent.size && spent[counted].at < until) {
            val item = spent[counted++]
            val day = (item.at + zone).floorDiv(DAY_MILLIS)
            val earlier = item.at < installedAt
            if (day <= dayCut || (earlier && dayAt(item.at) != dayAt(installedAt))) continue
            val own = days.getOrPut(item.tool) { mutableMapOf() }
            own[day] = (own[day] ?: 0) + item.tokens
            val installDay = (installedAt + zone).floorDiv(DAY_MILLIS)
            if (earlier && day == installDay) early[item.tool] = (early[item.tool] ?: 0) + item.tokens
        }
        return days.mapValues { (tool, own) -> ToolUsage(own.toMap(), early[tool] ?: 0) }
    }

    private fun dayAt(at: Long) = (at + installZone).floorDiv(DAY_MILLIS)
}
