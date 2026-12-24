package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

internal val claudeWindows = mapOf("five_hour" to LimitWindow.Session, "seven_day" to LimitWindow.Weekly)

/** 상태줄 연결 스크립트가 저장한 Claude 한도 읽기. 파일이 없거나 깨졌으면 빈 목록. */
fun readStatuslineLimits(file: Path): List<LimitReading> {
    val root =
        try {
            Json.parseToJsonElement(Files.readString(file)) as? JsonObject
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return emptyList()
    val readAt = (root["at"] as? JsonPrimitive)?.longOrNull ?: return emptyList()
    return claudeWindows.mapNotNull { (name, window) ->
        val limit = root[name] as? JsonObject ?: return@mapNotNull null
        val used = (limit["used_percentage"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val resetsAt = (limit["resets_at"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
        LimitReading(LimitId(Tool.Claude, window), used, resetsAt * 1000, readAt * 1000)
    }
}
