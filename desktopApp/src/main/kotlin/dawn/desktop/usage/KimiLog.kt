package dawn.desktop.usage

import dawn.core.usage.LimitStop
import dawn.core.usage.Tool

private const val KIMI_MAJOR = "1"
private const val KIMI_QUOTA_ERROR = "APIProviderQuotaExhaustedError"

/**
 * Kimi Code `wire.jsonl` 한 줄의 토큰 사용, 할당량 소진, 형식 버전. 상관없거나 깨진 줄은 null.
 *
 * 복제한 대화에 같은 요청이 다시 적히므로 파일 이름 없이 시각, 모델, 토큰 수로 구분.
 */
fun readKimiLine(line: String): LogLine? {
    val entry = jsonOf(line) ?: return null
    return when (entry["type"].text()) {
        "metadata" -> {
            val version = entry["protocol_version"].text()
            LogLine(unknown = true, unsupported = true).takeIf { version?.substringBefore('.') != KIMI_MAJOR }
        }

        "usage.record" -> {
            val at = entry["time"].number()
            val usage = entry["usage"].obj()
            val counts = listOf("inputOther", "output").map { usage?.get(it).number() }
            if (at == null || counts.any { it == null }) return unknownLine
            val cached = listOf("inputCacheRead", "inputCacheCreation").map { usage?.get(it).number() ?: 0 }
            val all = counts.filterNotNull() + cached
            val model = entry["model"].text()
            val key = "kimi:$at:$model:${all.joinToString(":")}"
            LogLine(events = listOf(TokenEvent(key, Tool.Kimi, model, at, all.sum(), cached.first())))
        }

        "turn.ended" -> {
            val at = entry["time"].number() ?: return null
            if (entry["error"].obj()?.get("name").text() != KIMI_QUOTA_ERROR) return null
            LogLine(stop = LimitStop(Tool.Kimi, at))
        }

        else -> {
            null
        }
    }
}
