package dawn.desktop.usage

import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 기록 한 줄에서 읽은 것.
 *
 * [unknown]은 사용량이 있어야 할 자리의 모양이 다른 줄, [unsupported]는 파일 전체를 읽지 않아야 하는 형식 버전.
 * [total]과 [model]은 파일마다 이어서 기억하는 누적값과 모델명.
 */
data class LogLine(
    val events: List<TokenEvent> = emptyList(),
    val limits: List<LimitReading> = emptyList(),
    val stop: LimitStop? = null,
    val total: Long? = null,
    val model: String? = null,
    val unknown: Boolean = false,
    val unsupported: Boolean = false,
)

internal val unknownLine = LogLine(unknown = true)

/** JSON 객체 한 줄. 깨졌거나 객체가 아니면 null. */
internal fun jsonOf(line: String): JsonObject? =
    try {
        Json.parseToJsonElement(line) as? JsonObject
    } catch (_: IllegalArgumentException) {
        null
    }

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject

internal fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun JsonElement?.number(): Long? = (this as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
