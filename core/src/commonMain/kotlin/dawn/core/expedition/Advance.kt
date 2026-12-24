package dawn.core.expedition

import dawn.core.game.Activity
import dawn.core.game.AutoSpend
import dawn.core.game.ClaimRecords
import dawn.core.game.Collect
import dawn.core.game.FightMode
import dawn.core.game.Fighter
import dawn.core.game.GameCommand
import dawn.core.game.GameState
import dawn.core.game.HuntPeriod
import dawn.core.game.Note
import dawn.core.game.NoteKind
import dawn.core.game.OVERLAP_MILLIS
import dawn.core.game.Settle
import dawn.core.game.Tidy
import dawn.core.game.ToolUsage
import dawn.core.game.WindowEnded
import dawn.core.game.fighters
import dawn.core.game.reduce
import dawn.core.usage.Tool
import kotlin.math.abs

private const val MINUTE_MILLIS = 60_000L
private const val SETTLE_MILLIS = 10 * MINUTE_MILLIS
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val DAY_MILLIS = 24 * HOUR_MILLIS
private const val CAP_MILLIS = 12 * HOUR_MILLIS
private const val RECENT_MILLIS = 10 * MINUTE_MILLIS
private const val NOTES_KEPT = 100
private const val FULL_SPEED = 100

/**
 * [now]까지의 원정. 분 단위의 절대 시각마다 계산해 나눠 불러도 같은 상태.
 *
 * 1분에 한 판, 10분마다 별빛 정산과 보스 도전, 한 시간마다 수령과 자동 소비와 콘텐츠.
 * 한 번에 12시간을 넘는 공백은 처음 12시간의 시간 보상만 주고 지금으로 건너뜀. 토큰 별빛과 리셋 꾸러미는 모두 지급.
 * 첫 실행 전이면 그대로. 시계가 뒤로 가면 쌓인 보상만 받고 지급한 시각 뒤부터 다시 지급하며,
 * 하루 넘게 되돌렸으면 그 시각이 새 기준.
 */
fun advance(
    state: GameState,
    usage: Usage,
    now: Long,
    content: ExpeditionContent,
): GameState {
    if (state.heroes.isEmpty()) return state
    val target = now.floorDiv(MINUTE_MILLIS) * MINUTE_MILLIS
    val start = if (state.march.at == 0L) state.collectedAt.floorDiv(MINUTE_MILLIS) * MINUTE_MILLIS else state.march.at
    if (target == start) return state
    val run = Run(state, usage, start, content)
    if (target < start) {
        run.collect()
        if (start - target <= DAY_MILLIS) return run.result(start)
        return run.result(target).copy(collectedAt = target)
    }
    var time = start
    while (time < minOf(target, start + CAP_MILLIS)) {
        time += MINUTE_MILLIS
        run.minute(time)
    }
    if (time < target) run.skip(target)
    return run.result(target)
}

internal class Run(
    var game: GameState,
    private val usage: Usage,
    start: Long,
    val content: ExpeditionContent,
) {
    var march = game.march
    var time = start
    private val tokens = TokenLog(usage, game)
    var recent: Map<Tool, Long> = emptyMap()
    var retired: Set<Tool> = emptySet()
    private var cached: Triple<GameState, List<Fighter>, Team>? = null

    fun send(command: GameCommand) {
        val gold = game.gold
        game = reduce(game, command, content.game)
        if (game.gold > gold) march = march.copy(earned = march.earned + (game.gold - gold))
    }

    fun note(
        kind: NoteKind,
        value: Long,
    ) {
        val last = march.notes.lastOrNull()
        val merged =
            kind == NoteKind.Stage && last?.kind == kind && last.at / HOUR_MILLIS == time / HOUR_MILLIS
        val kept = if (merged) march.notes.dropLast(1) else march.notes
        march = march.copy(notes = (kept + Note(time, kind, value)).takeLast(NOTES_KEPT))
    }

    fun team(): Team {
        val lineup = fighters(game, recent, retired)
        val held = cached
        if (held != null && held.first === game && held.second == lineup) return held.third
        val team = Team(teamOf(game, lineup, content))
        cached = Triple(game, lineup, team)
        return team
    }

    fun look(at: Long) {
        time = at
        val began = at - MINUTE_MILLIS
        recent = tokens.between(at - RECENT_MILLIS, at)
        retired =
            usage.rests
                .filter { it.from <= began && began < it.until }
                .map { it.tool }
                .toSet()
    }

    fun minute(at: Long) {
        look(at)
        val began = at - MINUTE_MILLIS
        send(Activity(at, recent, retired))
        val speed = speed()
        travel(HuntPeriod(began, at, speed, game.leader))
        val units = march.units + speed
        march = march.copy(units = units % FULL_SPEED)
        if (units >= FULL_SPEED) hunt()
        if (at % SETTLE_MILLIS == 0L) {
            settle()
            challenge()
        }
        if (at % HOUR_MILLIS == 0L) hour()
    }

    fun result(at: Long): GameState = game.copy(march = march.copy(at = at))

    private fun speed(): Int {
        val counted = game.heroes.keys.filter { game.modes[it] != FightMode.Rest || it == game.pinned }
        if (counted.isEmpty() || fighters(game, recent, retired).isEmpty()) return 0
        return FULL_SPEED * counted.count { it !in retired } / counted.size
    }

    private fun travel(period: HuntPeriod) {
        val last = march.pending.lastOrNull()
        val joins =
            last != null &&
                last.end == period.start &&
                last.speedPercent == period.speedPercent &&
                last.leader == period.leader
        val pending =
            if (joins) march.pending.dropLast(1) + last.copy(end = period.end) else march.pending + period
        march = march.copy(pending = pending)
    }

    private fun settle() {
        val totals = tokens.totals(time)
        val moved = totals.keys.any { game.zones[it].let { zone -> zone != null && zone != usage.zoneOffset } }
        val news =
            game.installZone == null ||
                moved ||
                totals.any { (tool, days) ->
                    days.days.any { (day, total) -> day > game.dayCut && total > (game.seen[tool]?.get(day) ?: 0) }
                }
        if (!news) return
        send(Settle(totals, time, usage.zoneOffset))
    }

    /** 지금까지 쌓인 구간의 수령. */
    fun collect() {
        if (march.pending.isEmpty()) return
        send(Collect(march.pending, time, usage.zoneOffset))
        march = march.copy(pending = emptyList())
    }

    /** [to]까지 시간 보상 없이 건너뜀. 그 사이의 토큰과 꾸러미는 지급. */
    fun skip(to: Long) {
        collect()
        val skipped = to - time
        game = game.copy(collectedAt = to, labyrinthAt = game.labyrinthAt?.plus(skipped))
        look(to)
        send(Activity(to, recent, retired))
        settle()
        bundles()
    }

    private fun bundles() {
        usage.ended
            .filter { it.resetsAt <= time && it.resetsAt > game.bundleCut && !covered(it) }
            .sortedBy { it.resetsAt }
            .forEach {
                val day = (it.resetsAt + usage.zoneOffset).floorDiv(DAY_MILLIS)
                send(WindowEnded(it.tool, it.window, it.resetsAt, day, time, it.estimated))
            }
    }

    private fun covered(window: EndedWindow): Boolean =
        window.estimated &&
            usage.ended.any {
                !it.estimated &&
                    it.tool == window.tool &&
                    it.window == window.window &&
                    abs(it.resetsAt - window.resetsAt) <= OVERLAP_MILLIS
            }

    private fun hour() {
        bundles()
        send(Collect(march.pending, time, usage.zoneOffset))
        march = march.copy(pending = emptyList())
        send(Tidy(time))
        send(AutoSpend)
        dungeons()
        labyrinth()
        tower()
        abyss()
        lands()
        send(ClaimRecords)
    }
}
