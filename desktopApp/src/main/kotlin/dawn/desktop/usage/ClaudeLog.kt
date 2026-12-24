package dawn.desktop.usage

import dawn.core.usage.LimitStop
import dawn.core.usage.Tool
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.format.DateTimeParseException

private val LOG_JSON =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

/** Claude Code 기록 한 줄의 토큰 사용. 사용량이 없거나 깨진 줄과 API 오류 줄은 null. */
fun readClaudeLine(line: String): TokenEvent? {
    val entry = decodeLog<ClaudeLine>(line) ?: return null
    if (entry.isApiErrorMessage) return null
    val message = entry.message ?: return null
    val usage = message.usage ?: return null
    val id = message.id ?: return null
    val at = epochMillis(entry.timestamp) ?: return null
    val key = listOfNotNull(id, entry.requestId).joinToString(" ")
    val tokens = usage.input + usage.output + usage.cacheWrite + usage.cacheRead
    return TokenEvent(key, Tool.Claude, message.model, at, tokens, usage.cacheRead)
}

/**
 * 한도 초과로 거절당한 줄의 거절 기록. 다른 줄은 null.
 *
 * 추가 사용량으로 이어 가는 거절, 한도 정보가 없는 일시 제한, 모델 전용 한도는 제외.
 */
fun readClaudeStop(line: String): LimitStop? {
    if ("\"quotaLimits\"" !in line) return null
    val entry = decodeLog<ClaudeLine>(line) ?: return null
    val quota = entry.quotaLimits ?: return null
    if (!entry.isApiErrorMessage || entry.error != "rate_limit") return null
    if (quota.status != "rejected" || quota.isUsingOverage == true) return null
    val window = claudeWindows[quota.rateLimitType] ?: return null
    val at = epochMillis(entry.timestamp) ?: return null
    return LimitStop(Tool.Claude, at, window, quota.resetsAt?.times(1000))
}

/**
 * 토큰 사용이 있어야 할 응답 줄인데 읽지 못하는 모양인지 여부.
 *
 * 오류 줄과 도구가 스스로 만든 `<synthetic>` 응답은 제외.
 */
fun claudeUnknown(line: String): Boolean {
    if ("\"<synthetic>\"" in line) return false
    val entry = jsonOf(line) ?: return false
    if (entry["type"].text() != "assistant" || entry["isApiErrorMessage"].toString() == "true") return false
    if (entry["message"].obj()?.get("model").text() == "<synthetic>") return false
    val usage = entry["message"].obj()?.get("usage").obj()
    val counted = usage?.get("input_tokens") != null || usage?.get("output_tokens") != null
    return !counted || readClaudeLine(line) == null
}

/** 모르는 필드를 버리고 해석한 기록 한 줄. 형식이 다르면 null. */
internal inline fun <reified T> decodeLog(line: String): T? =
    try {
        LOG_JSON.decodeFromString<T>(line)
    } catch (_: IllegalArgumentException) {
        null
    }

/** ISO 8601 시각의 epoch 밀리초. 없거나 형식이 다르면 null. */
internal fun epochMillis(timestamp: String?): Long? =
    try {
        timestamp?.let { Instant.parse(it).toEpochMilli() }
    } catch (_: DateTimeParseException) {
        null
    }

@Serializable
private data class ClaudeLine(
    val timestamp: String? = null,
    val requestId: String? = null,
    val message: ClaudeMessage? = null,
    val isApiErrorMessage: Boolean = false,
    val error: String? = null,
    val quotaLimits: ClaudeQuota? = null,
)

@Serializable
private data class ClaudeQuota(
    val status: String? = null,
    val isUsingOverage: Boolean? = null,
    val resetsAt: Long? = null,
    val rateLimitType: String? = null,
)

@Serializable
private data class ClaudeMessage(
    val id: String? = null,
    val model: String? = null,
    val usage: ClaudeUsage? = null,
)

@Serializable
private data class ClaudeUsage(
    @SerialName("input_tokens") val input: Long = 0,
    @SerialName("output_tokens") val output: Long = 0,
    @SerialName("cache_creation_input_tokens") val cacheWrite: Long = 0,
    @SerialName("cache_read_input_tokens") val cacheRead: Long = 0,
)
