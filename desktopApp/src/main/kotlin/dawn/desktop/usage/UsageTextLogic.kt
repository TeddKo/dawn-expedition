package dawn.desktop.usage

import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Retirement
import dawn.core.usage.STALE_MILLIS
import dawn.core.usage.Tool
import dawn.core.usage.leftPercent
import dawn.core.usage.outdated
import dawn.core.usage.stale
import dawn.desktop.AppState
import dawn.desktop.REFRESH_MILLIS
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.TimeFormat
import dawn.desktop.statusbar.battleCaption
import dawn.desktop.text.Strings
import dawn.desktop.text.text
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
private const val MILLION = 1_000_000.0
private const val FULL_SPEED = 100
private const val HOURS_PER_DAY = 24

/** 큰 단위 둘까지만 쓴 남은 시간. */
fun remainingText(
    millis: Long,
    text: Strings,
): String {
    val minutes = millis / 60_000
    val parts =
        listOf(
            minutes / MINUTES_PER_DAY,
            minutes % MINUTES_PER_DAY / MINUTES_PER_HOUR,
            minutes % MINUTES_PER_HOUR,
        ).mapIndexed { unit, amount -> unit to amount }
    val first = parts.indexOfFirst { it.second > 0 }
    if (first < 0) return text.underMinute
    return text.duration(parts.drop(first).take(2).filter { it.second > 0 })
}

/** 장면 아래 한 줄. 활동, 느려졌을 때의 원정 속도, 쉬거나 임시 원정대장인 대원. */
fun partyLine(
    state: AppState,
    now: Long,
): String {
    val party = state.party
    val text = state.settings.text
    val speed = text.speed(party.speedPercent).takeIf { party.speedPercent < FULL_SPEED }
    val members =
        party.members.mapNotNull { member ->
            val name = toolName(member.tool, state.settings)
            val rest = member.retirement
            when {
                rest != null -> "$name ${restText(rest, now, text)}"
                party.acting && member.tool == party.leader -> text.actingNamed(name)
                else -> null
            }
        }
    val worn =
        state.activity.activity != Activity.Retired &&
            state.hero.health?.level == HealthLevel.Down &&
            state.pet.health?.level == HealthLevel.Down
    // 전투를 다시 보여 주는 동안에는 어디서 누구와 싸우는지를 씀.
    val doing = if (worn) text.wornOut else battleCaption(state, now) ?: text.doingNow(state.activity.activity)
    return (listOfNotNull(doing, speed) + members).joinToString(" · ")
}

/** 원정대장과 환수의 기력이 따르는 한도와 그 값. 원정대장 자리의 대원이 쉬는 중이면 빈 글. */
fun energyText(
    state: AppState,
    now: Long,
): String {
    val party = state.party
    val seat = party.leader ?: party.main
    if (party.members.any { it.tool == seat && it.retirement != null }) return ""
    val text = state.settings.text
    val hero = if (party.acting) text.actingCaptain else text.captain
    val outdated =
        state.usage
            ?.limits
            .orEmpty()
            .any { it.id.tool == seat && it.outdated(now) }
    val missing = if (outdated) text.noNewValue else text.noLinkedLimit
    return listOf(hero to state.hero.health, text.beast to state.pet.health).joinToString(" · ") { (actor, health) ->
        val reading = state.usage?.limits?.find { it.id == health?.id }
        val source =
            reading?.let {
                val name = limitName(it.id.tool, it.id.window, it.id.model, state.settings)
                "$name ${amountText(
                    leftPercent(it, now),
                    state.settings.showUsed,
                    text,
                )} (${coarseAgeText(it, now, text)})"
            }
        text.energy(actor, source ?: missing)
    }
}

/** 장면 설명에 쓰는 읽은 때. 장면을 매분 다시 그리지 않도록 시간 단위로만 바뀜. */
fun coarseAgeText(
    reading: LimitReading,
    now: Long,
    text: Strings,
): String {
    if (!reading.stale(now)) return text.withinHour
    val hours = (now - reading.readAt) / STALE_MILLIS
    return if (hours < HOURS_PER_DAY) text.oldHours(hours) else text.oldDays(hours / HOURS_PER_DAY)
}

/** 한도를 언제 읽었는지의 글. 오래된 값이면 그 표시를 덧붙임. */
fun ageText(
    reading: LimitReading,
    now: Long,
    text: Strings,
): String {
    val age = updatedText(now - reading.readAt, text)
    return if (reading.stale(now)) text.staleAge(age) else age
}

/** 쉬는 곳과 돌아오기까지의 시간. */
fun restText(
    retirement: Retirement,
    now: Long,
    text: Strings,
): String {
    val back =
        retirement.until?.let { text.backIn(remainingText((it - now).coerceAtLeast(0), text)) } ?: text.backWhenUsed
    return "${text.restPlace(retirement.window)}, $back"
}

/** 계정 목록의 상태 글. */
fun accountStatus(
    tool: Tool,
    state: AppState,
): String {
    val usage = state.usage
    val text = state.settings.text
    return when {
        tool in state.settings.disabledTools -> text.off
        usage != null && tool in usage.unreadable -> text.recordUnreadable
        tool == Tool.Claude -> text.link(state.claudeLink)
        usage == null -> text.loading
        tool in usage.tokensByDay || usage.limits.any { it.id.tool == tool } -> text.connected
        else -> text.noRecord
    }
}

/** 다음 갱신까지 남은 초. 아직 한 번도 읽지 않았으면 읽는 중. */
fun countdownText(
    refreshedAt: Long?,
    now: Long,
    text: Strings,
): String {
    if (refreshedAt == null) return text.refreshing
    val left = (refreshedAt + REFRESH_MILLIS - now).coerceIn(0, REFRESH_MILLIS)
    return text.refreshIn((left + 999) / 1_000)
}

/** 언제 읽은 값인지의 글. */
fun updatedText(
    age: Long,
    text: Strings,
): String = if (age < 60_000) text.justUpdated else text.updatedAgo(remainingText(age, text))

/** 열에 넣는 짧은 리셋 글. 남은 시간, `exact`면 오늘은 시각만, 다른 날은 날짜와 시각. */
fun shortResetText(
    resetsAt: Long?,
    now: Long,
    exact: Boolean,
    format: TimeFormat,
    zone: ZoneId,
    text: Strings,
): String {
    if (resetsAt == null) return "—"
    if (resetsAt <= now) return text.reset
    if (!exact) return remainingText(resetsAt - now, text)
    val at = Instant.ofEpochMilli(resetsAt).atZone(zone)
    val sameDay = at.toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val pattern = (if (sameDay) "" else "M/d ") + text.timePattern(format)
    return DateTimeFormatter.ofPattern(pattern, text.locale).format(at)
}

/** 사용자가 붙인 이름, 없으면 도구 이름. */
fun toolName(
    tool: Tool,
    settings: AppSettings,
): String = settings.toolNames[tool] ?: tool.name

/** 도구 이름을 뺀 한도 이름. */
fun windowLabel(
    window: LimitWindow,
    model: String?,
    text: Strings,
): String = listOfNotNull(text.window(window), model).joinToString(" · ")

/** 도구를 나타내는 두 글자 표시. 도구마다 다름. */
fun monogram(tool: Tool): String =
    when (tool) {
        Tool.Claude -> "Cl"
        Tool.Codex -> "Cx"
        Tool.Kimi -> "Km"
        Tool.Grok -> "Gk"
        Tool.Copilot -> "Cp"
    }

/** 도구, 창, 모델로 만든 한도 이름. */
fun limitName(
    tool: Tool,
    window: LimitWindow,
    model: String?,
    settings: AppSettings,
): String = "${toolName(tool, settings)} ${windowLabel(window, model, settings.text)}"

/** 설정에 따른 남은 비율 또는 사용 비율. */
fun amountText(
    leftPercent: Int,
    showUsed: Boolean,
    text: Strings,
): String = if (showUsed) text.used(100 - leftPercent) else text.left(leftPercent)

/** 리셋까지 남은 시간, `exact`면 리셋 시각. */
fun resetText(
    resetsAt: Long?,
    now: Long,
    exact: Boolean,
    format: TimeFormat,
    zone: ZoneId,
    text: Strings,
): String {
    if (resetsAt == null) return text.noResetTime
    if (resetsAt <= now) return text.reset
    if (!exact) return text.resetsIn(remainingText(resetsAt - now, text))
    val pattern = DateTimeFormatter.ofPattern("${text.datePattern} ${text.timePattern(format)}", text.locale)
    return text.resetsAt(pattern.format(Instant.ofEpochMilli(resetsAt).atZone(zone)))
}

/** 천 단위 이상을 K와 M으로 줄인 토큰 수. */
fun tokenText(tokens: Long): String =
    when {
        tokens >= MILLION -> "%.1fM".format(Locale.US, tokens / MILLION)
        tokens >= 1_000 -> "%.1fK".format(Locale.US, tokens / 1_000.0)
        else -> tokens.toString()
    }

/** 오늘을 포함한 최근 `days`일의 토큰 합계. */
fun tokensWithin(
    byDay: Map<LocalDate, Long>,
    today: LocalDate,
    days: Long,
): Long = byDay.filterKeys { it > today.minusDays(days) && it <= today }.values.sum()
