package dawn.desktop.game

import dawn.core.expedition.EndedWindow
import dawn.core.expedition.Rest
import dawn.core.expedition.Spent
import dawn.core.expedition.Usage
import dawn.core.game.FightMode
import dawn.core.game.GameState
import dawn.core.game.PinLeader
import dawn.core.game.SetFightMode
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.settings.AppSettings
import dawn.desktop.usage.TokenEvent
import dawn.desktop.usage.UsageSnapshot
import dawn.desktop.usage.UsageStore

private const val MINUTE_MILLIS = 60_000L
private const val DAY_MILLIS = 24 * 60 * MINUTE_MILLIS
private const val RECENT_MILLIS = 10 * MINUTE_MILLIS
private const val RESUMED_MILLIS = 2 * MINUTE_MILLIS
private const val CACHE_READ_SHARE = 10
private const val MONDAY_SHIFT = 3L
private const val WEEK_DAYS = 7L

/** 성장에 세는 토큰. 캐시 읽기는 10분의 1. */
fun growthTokens(event: TokenEvent): Long {
    val cached = event.cached.coerceIn(0, event.tokens.coerceAtLeast(0))
    return event.tokens - cached + cached / CACHE_READ_SHARE
}

/** 게임이 읽는 [usage]와 기록이 있는 도구 [tools]. */
data class Feed(
    val usage: Usage,
    val tools: Set<Tool>,
)

/**
 * 끈 도구를 뺀 [snapshot]의 게임 입력. 같은 기록은 한 번.
 *
 * [state]가 있으면 core가 아직 필요한 기록만 보냄.
 */
fun feedOf(
    snapshot: UsageSnapshot,
    disabled: Set<Tool>,
    now: Long,
    zoneOffset: Long,
    memory: FeedMemory = FeedMemory(null),
    state: GameState? = null,
): Feed {
    val events = snapshot.events.filter { it.tool !in disabled }.distinctBy { it.tool to it.key }
    val limited = snapshot.limits.map { it.id.tool }.toSet()
    val tools = (events.map { it.tool } + limited + snapshot.stops.keys).toSet() - disabled
    val used =
        snapshot.limits.mapNotNull { reading ->
            val end = reading.resetsAt ?: return@mapNotNull null
            EndedWindow(reading.id.tool, reading.id.window, end)
                .takeIf { reading.id.model == null && reading.usedPercent > 0 }
        }
    val (rests, ends) = memory.remember(rests(snapshot), used, now)
    return Feed(
        Usage(
            spent =
                (state?.let { needed(events, it, zoneOffset) } ?: events)
                    .map { Spent(it.tool, it.at, growthTokens(it)) },
            rests = resumed(rests.filter { it.tool !in disabled }, events),
            ended = ends.filter { it.tool !in disabled } + weeks(events.filter { it.tool !in limited }, now),
            zoneOffset = zoneOffset,
        ),
        tools,
    )
}

/**
 * 정산이 남은 날, 다시 계산할 구간의 날, 시간대가 바뀐 도구의 모든 날의 기록.
 *
 * core는 날짜의 합계를 정산한 값과 비교하므로 날짜는 통째로 보내거나 뺌. 설치한 날 앞과 버린 날은 core가 받지 않음.
 */
private fun needed(
    events: List<TokenEvent>,
    state: GameState,
    zoneOffset: Long,
): List<TokenEvent> {
    val first = minOf(state.installDay, dayOf(state.installedAt, zoneOffset))
    val marched = state.march.at.takeIf { it > 0 } ?: state.collectedAt
    val recent = dayOf(marched - RECENT_MILLIS, zoneOffset)
    val open = events.filter { dayOf(it.at, zoneOffset).let { day -> day >= first && day > state.dayCut } }
    val totals =
        open
            .groupingBy { it.tool to dayOf(it.at, zoneOffset) }
            .fold(0L) { total, event -> total + growthTokens(event) }
    return open.filter {
        val day = dayOf(it.at, zoneOffset)
        val zone = state.zones[it.tool]
        day >= recent ||
            (zone != null && zone != zoneOffset) ||
            (totals[it.tool to day] ?: 0) > (state.seen[it.tool]?.get(day) ?: 0)
    }
}

/**
 * 도구마다 아직 정산하지 않았을 수 있는 가장 이른 시각. 끈 도구의 기록을 다시 켤 때까지 남기는 데 씀.
 *
 * 마지막으로 정산한 날의 하루 앞부터이고, 정산한 적이 없으면 설치한 때부터.
 */
fun unpaidSince(state: GameState): Map<Tool, Long> {
    if (state.heroes.isEmpty()) return emptyMap()
    return Tool.entries.associateWith { tool ->
        state.seen[tool]
            ?.keys
            ?.maxOrNull()
            ?.let { (it - 1) * DAY_MILLIS } ?: state.installedAt
    }
}

/** 게임이 아직 정산하지 않은 기록까지 읽는 사용량. 앱이 오래 꺼져 있었으면 마지막 정산 뒤의 기록까지. */
suspend fun UsageStore.refreshFor(
    game: GameStore,
    now: Long,
    chosen: Map<Tool, String> = emptyMap(),
): UsageSnapshot {
    val state = game.load() ?: return refresh(now, chosen = chosen)
    val settled = state.march.at.takeIf { it > 0 }
    return refresh(now, settled?.minus(2 * DAY_MILLIS) ?: now, unpaidSince(state), chosen)
}

/** 다 쓴 공통 한도와 거절 기록의 구간. */
private fun rests(snapshot: UsageSnapshot): List<Rest> =
    snapshot.limits
        .filter { it.id.model == null && it.usedPercent >= 100 }
        .map { Rest(it.id.tool, it.fullAt ?: it.readAt, it.resetsAt ?: Long.MAX_VALUE) } +
        snapshot.stops.values.mapNotNull { stop -> stop.resetsAt?.let { Rest(stop.tool, stop.at, it) } }

/** 막힌 뒤에도 토큰이 기록되면 거기서 끝. */
private fun resumed(
    rests: List<Rest>,
    events: List<TokenEvent>,
): List<Rest> {
    if (rests.isEmpty()) return rests
    // 구간이 수백 개까지 쌓이므로 도구별로 한 번 정렬해 찾음.
    val times = events.groupBy { it.tool }.mapValues { (_, own) -> LongArray(own.size) { own[it].at }.apply { sort() } }
    return rests.mapNotNull { rest ->
        val own = times[rest.tool]
        val again =
            own?.let {
                val found = it.binarySearch(rest.from + RESUMED_MILLIS + 1)
                it.getOrNull(if (found >= 0) found else -found - 1)
            }
        rest.copy(until = minOf(rest.until, again ?: rest.until)).takeIf { it.until > it.from }
    }
}

/** 한도 정보가 없는 도구는 사용한 주(월요일 시작, UTC)가 끝나면 주간 창 하나. */
private fun weeks(
    events: List<TokenEvent>,
    now: Long,
): Set<EndedWindow> =
    events
        .mapNotNull {
            val week = (it.at.floorDiv(DAY_MILLIS) + MONDAY_SHIFT).floorDiv(WEEK_DAYS)
            val end = ((week + 1) * WEEK_DAYS - MONDAY_SHIFT) * DAY_MILLIS
            EndedWindow(it.tool, LimitWindow.Weekly, end, estimated = true).takeIf { end <= now }
        }.toSet()

private fun dayOf(
    at: Long,
    zoneOffset: Long,
) = (at + zoneOffset).floorDiv(DAY_MILLIS)

/** 첫 실행에 넘기는, 설치한 날 지금까지의 도구별 성장 토큰. 기록이 있는 도구는 모두 포함. */
fun usedBefore(
    feed: Feed,
    now: Long,
    zoneOffset: Long,
): Map<Tool, Long> {
    val today = dayOf(now, zoneOffset)
    return feed.tools.associateWith { tool ->
        feed.usage.spent
            .filter { it.tool == tool && it.at < now && dayOf(it.at, zoneOffset) == today }
            .sumOf { it.tokens }
    }
}

/** 설정의 원정대장 고정과 출전을 게임에 반영. */
fun GameScope.control(
    settings: AppSettings,
    now: Long,
) {
    val pinned = settings.leaderTool?.takeIf { it in state.heroes && it !in settings.disabledTools }
    if (pinned != state.pinned) send(PinLeader(pinned, now))
    for (tool in state.heroes.keys) {
        val mode =
            when {
                tool in settings.disabledTools -> FightMode.Rest
                settings.presence[tool] == Presence.Always -> FightMode.Always
                settings.presence[tool] == Presence.Rest -> FightMode.Rest
                else -> FightMode.Auto
            }
        if ((state.modes[tool] ?: FightMode.Auto) != mode) send(SetFightMode(tool, mode))
    }
}
