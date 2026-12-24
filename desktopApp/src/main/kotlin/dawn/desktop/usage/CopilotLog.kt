package dawn.desktop.usage

import dawn.core.usage.LimitStop
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

private const val COPILOT_VERSION = 1L
private const val WEEKLY_CODE = "user_weekly_rate_limited"

/**
 * Copilot CLI `events.jsonl` 한 줄의 토큰 사용, 거절 기록, 형식 버전. 상관없거나 깨진 줄은 null.
 *
 * 입력 토큰은 세션을 끝낼 때의 합계에만 남으므로, 일하는 동안은 응답의 출력 토큰을 세고
 * 끝에서는 [counted](지금까지 센 수)를 뺀 나머지를 더함.
 */
fun readCopilotLine(
    line: String,
    session: String,
    counted: Long,
): LogLine? {
    val entry = jsonOf(line) ?: return null
    val type = entry["type"].text()
    val data = entry["data"].obj() ?: return null
    if (type == "session.start") {
        val version = data["version"].number()
        return LogLine(unknown = true, unsupported = true).takeIf { version != COPILOT_VERSION }
    }
    if (type != "assistant.message" && type != "session.error" && type != "session.shutdown") return null
    val at = epochMillis(entry["timestamp"].text()) ?: return unknownLine
    return when (type) {
        "assistant.message" -> message(data, at, counted)
        "session.error" -> error(data, at)
        else -> shutdown(data, session, at, counted)
    }
}

private fun message(
    data: JsonObject,
    at: Long,
    counted: Long,
): LogLine? {
    val tokens = data["outputTokens"].number() ?: return null
    val id = data["apiCallId"].text() ?: data["messageId"].text() ?: return unknownLine
    val first = (data["chunkIndex"].number() ?: 0) == 0L
    val event = TokenEvent("copilot:$id", Tool.Copilot, data["model"].text(), at, tokens)
    return LogLine(events = listOf(event), total = if (first) counted + tokens else counted)
}

private fun shutdown(
    data: JsonObject,
    session: String,
    at: Long,
    counted: Long,
): LogLine {
    val models = data["modelMetrics"].obj() ?: return unknownLine
    val totals =
        models.values.map { metric ->
            val usage = metric.obj()?.get("usage").obj()
            val input = usage?.get("inputTokens").number()
            val output = usage?.get("outputTokens").number()
            if (input == null || output == null) return unknownLine
            input + output
        }
    val total = totals.sum()
    val cached =
        models.values.sumOf {
            it
                .obj()
                ?.get("usage")
                .obj()
                ?.get("cacheReadTokens")
                .number() ?: 0
        }
    val rest = total - counted
    val model = models.keys.firstOrNull()
    val event = TokenEvent("copilot:$session:$at", Tool.Copilot, model, at, rest, minOf(cached, maxOf(rest, 0)))
    return LogLine(events = listOf(event).filter { rest > 0 }, total = maxOf(total, counted))
}

private fun error(
    data: JsonObject,
    at: Long,
): LogLine? {
    val kind = data["errorType"].text() ?: return unknownLine
    val weekly = data["errorCode"].text() == WEEKLY_CODE
    val window =
        when {
            weekly -> LimitWindow.Weekly
            kind == "quota" -> LimitWindow.Monthly
            else -> return null
        }
    val after = data["retryAfterSeconds"].number()?.let { at + it * 1000 }
    val resetsAt = after ?: nextMonth(at).takeUnless { weekly }
    return LogLine(stop = LimitStop(Tool.Copilot, at, window, resetsAt))
}

/** 다음 달 1일 00:00 UTC. */
private fun nextMonth(at: Long): Long =
    Instant
        .ofEpochMilli(at)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .with(TemporalAdjusters.firstDayOfNextMonth())
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
