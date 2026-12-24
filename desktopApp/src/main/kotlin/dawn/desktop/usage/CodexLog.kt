package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import dawn.core.usage.Tool
import dawn.core.usage.windowOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 파일 하나를 이어 읽는 데 필요한 마지막 누적값과 모델명. */
data class CodexState(
    val total: Long = 0,
    val model: String? = null,
)

/** Codex 기록 한 줄에서 읽은 것. */
data class CodexLine(
    val state: CodexState,
    val event: TokenEvent? = null,
    val limits: List<LimitReading> = emptyList(),
    val stop: LimitStop? = null,
)

/**
 * Codex 기록 한 줄의 토큰 사용, 한도, 거절 기록. 상관없거나 깨진 줄은 null.
 *
 * 한 파일에 누적값 여러 개가 섞이면 값이 줄거나 크게 뛰므로, 누적값 차이는 마지막 요청의 토큰을 넘지 않게 사용.
 */
fun readCodexLine(
    line: String,
    file: String,
    state: CodexState,
): CodexLine? {
    val entry = decodeLog<CodexEntry>(line) ?: return null
    val payload = entry.payload ?: return null
    if (entry.type == "turn_context") return CodexLine(state.copy(model = payload.model))
    val at = epochMillis(entry.timestamp) ?: return null
    if (payload.type == "task_complete") {
        return CodexLine(state, stop = LimitStop(Tool.Codex, at)).takeIf { payload.outOfUsage() }
    }
    if (payload.type != "token_count") return null
    val limits = payload.rateLimits?.readings(at).orEmpty()
    val info = payload.info ?: return CodexLine(state, limits = limits)
    val total = info.total.tokens
    val tokens =
        when {
            total == state.total -> 0
            total > state.total -> minOf(total - state.total, info.last.tokens)
            else -> info.last.tokens
        }
    val cached = minOf(info.last.cached, tokens)
    val event = TokenEvent("$file:$at:$total", Tool.Codex, state.model, at, tokens, cached).takeIf { tokens > 0 }
    return CodexLine(state.copy(total = total), event, limits)
}

/** 토큰 수를 알리는 줄인데 읽지 못하는 모양인지 여부. */
fun codexUnknown(
    line: String,
    file: String,
): Boolean =
    jsonOf(line)
        ?.get("payload")
        .obj()
        ?.get("type")
        .text() == "token_count" &&
        readCodexLine(line, file, CodexState()) == null

private fun CodexPayload.outOfUsage(): Boolean {
    val info = (error as? JsonObject)?.get("codex_error_info") as? JsonPrimitive
    return info?.content == "usage_limit_exceeded"
}

private fun CodexLimits.readings(at: Long): List<LimitReading> =
    listOfNotNull(primary, secondary).mapNotNull { limit ->
        windowOf(limit.minutes)?.let {
            LimitReading(LimitId(Tool.Codex, it, name), limit.usedPercent, limit.resetsAt?.times(1000), at)
        }
    }

@Serializable
private data class CodexEntry(
    val timestamp: String? = null,
    val type: String? = null,
    val payload: CodexPayload? = null,
)

@Serializable
private data class CodexPayload(
    val type: String? = null,
    val model: String? = null,
    val info: CodexInfo? = null,
    @SerialName("rate_limits") val rateLimits: CodexLimits? = null,
    val error: JsonElement? = null,
)

@Serializable
private data class CodexInfo(
    @SerialName("total_token_usage") val total: CodexTokens,
    @SerialName("last_token_usage") val last: CodexTokens,
)

@Serializable
private data class CodexTokens(
    @SerialName("total_tokens") val tokens: Long,
    @SerialName("cached_input_tokens") val cached: Long = 0,
)

@Serializable
private data class CodexLimits(
    @SerialName("limit_name") val name: String? = null,
    val primary: CodexLimit? = null,
    val secondary: CodexLimit? = null,
)

@Serializable
private data class CodexLimit(
    @SerialName("used_percent") val usedPercent: Double,
    @SerialName("window_minutes") val minutes: Long,
    @SerialName("resets_at") val resetsAt: Long? = null,
)
