package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

private const val BILLING_MESSAGE = "billing: fetched credits config"
private val grokStopPhrases = listOf("status 402", "subscription:free-usage-exhausted")
private val grokPeriods =
    mapOf("USAGE_PERIOD_TYPE_WEEKLY" to LimitWindow.Weekly, "USAGE_PERIOD_TYPE_MONTHLY" to LimitWindow.Monthly)

/**
 * Grok Build의 `updates.jsonl`과 `logs/unified.jsonl` 한 줄. 상관없거나 깨진 줄은 null.
 *
 * 429만으로는 잠깐 몰린 것과 구분할 수 없어, 오류 문구에 402나 무료 한도 소진 코드가 있는 때만 막힘.
 */
fun readGrokLine(line: String): LogLine? {
    val entry = jsonOf(line) ?: return null
    if (entry["msg"].text() == BILLING_MESSAGE) return billing(entry)
    val update = entry["params"].obj()?.get("update").obj() ?: return null
    val at = entry["timestamp"].number()?.times(1000) ?: return null
    return when (update["sessionUpdate"].text()) {
        "turn_completed" -> {
            turn(update, at)
        }

        "retry_state" -> {
            val detail = update["reason"].text() ?: update["message"].text() ?: return null
            LogLine(stop = LimitStop(Tool.Grok, at)).takeIf { grokStopPhrases.any { it in detail } }
        }

        else -> {
            null
        }
    }
}

private fun turn(
    update: JsonObject,
    at: Long,
): LogLine? {
    val usage = update["usage"].obj() ?: return null
    val input = usage["inputTokens"].number()
    val output = usage["outputTokens"].number()
    val prompt = update["prompt_id"].text()
    if (input == null || output == null || prompt == null) {
        return unknownLine.takeUnless { usage["usageIsIncomplete"] != null }
    }
    val tokens = input + output
    val model = usage["modelUsage"].obj()?.keys?.firstOrNull()
    val cached = usage["cachedReadTokens"].number() ?: 0
    return LogLine(events = listOf(TokenEvent("grok:$prompt:$tokens", Tool.Grok, model, at, tokens, cached)))
}

private fun billing(entry: JsonObject): LogLine? {
    val context = entry["ctx"].obj() ?: return unknownLine
    val config = context["config"].obj() ?: return null
    val percent = config["creditUsagePercent"] ?: return null
    val used = (percent as? JsonPrimitive)?.doubleOrNull
    val period = config["currentPeriod"].obj()
    val window = grokPeriods[period?.get("type").text()]
    val resetsAt = epochMillis(period?.get("end").text())
    val readAt = epochMillis(entry["ts"].text())
    if (used == null || window == null || resetsAt == null || readAt == null) return unknownLine
    return LogLine(limits = listOf(LimitReading(LimitId(Tool.Grok, window), used, resetsAt, readAt)))
}
