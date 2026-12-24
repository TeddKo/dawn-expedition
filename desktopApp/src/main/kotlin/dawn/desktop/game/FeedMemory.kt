package dawn.desktop.game

import dawn.core.expedition.EndedWindow
import dawn.core.expedition.Rest
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption

private const val VERSION = 1
private const val REST_KEPT_MILLIS = 31 * 24 * 60 * 60_000L

/** core가 늦은 꾸러미를 받는 기간. */
private const val END_KEPT_MILLIS = 90 * 24 * 60 * 60_000L

@Serializable
private data class SavedRest(
    val tool: Tool,
    val from: Long,
    val until: Long,
)

@Serializable
private data class SavedEnd(
    val tool: Tool,
    val window: LimitWindow,
    val resetsAt: Long,
)

@Serializable
private data class Saved(
    val version: Int = VERSION,
    val rests: List<SavedRest> = emptyList(),
    val ends: List<SavedEnd> = emptyList(),
    val mark: Mark? = null,
)

private val KEYS = setOf("version", "rests", "ends", "mark")

/**
 * 기록에서 다시 만들 수 없는 몇 가지를 [file]에 남김. null이면 메모리에만.
 *
 * 한도 값은 새 값이 옛 창을 덮어쓰므로, 본 창의 끝은 90일, 리타이어 구간은 31일 동안 보관.
 * [mark]는 마지막으로 팝업을 본 때의 숫자. 한 스레드에서만 부름.
 *
 * 저장 파일과 같은 보호. 지금 읽지 못하면 쓰지 않고 다음에 다시 읽으며, 새 버전이 쓴 파일은 그대로 두고,
 * 깨진 파일은 `feed.broken-*.json`으로 남김.
 */
class FeedMemory(
    private val file: Path?,
) {
    /** 읽은 기억. null이면 아직 읽지 못했거나 쓰면 안 되는 파일. */
    private var saved: Saved? = read()

    var mark: Mark?
        get() = current()?.mark
        set(value) {
            current()?.let { keep(it.copy(mark = value)) }
        }

    private fun current(): Saved? = saved ?: read().also { saved = it }

    private fun read(): Saved? {
        val path = file ?: return Saved()
        return try {
            decode(path, Files.readString(path))
        } catch (_: NoSuchFileException) {
            Saved()
        } catch (_: CharacterCodingException) {
            setAside(path)
        } catch (_: IOException) {
            null
        }
    }

    private fun decode(
        path: Path,
        text: String,
    ): Saved? =
        try {
            val entries = Json.parseToJsonElement(text).jsonObject
            val newer =
                (entries["version"]?.jsonPrimitive?.intOrNull ?: VERSION) > VERSION ||
                    entries.keys.any { it !in KEYS }
            if (newer) null else Json.decodeFromString<Saved>(text)
        } catch (_: IllegalArgumentException) {
            setAside(path)
        }

    /** 깨진 파일을 옮김. 옮기지 못하면 덮어쓰지 않도록 null. */
    private fun setAside(path: Path): Saved? =
        try {
            Files.move(path, path.resolveSibling("feed.broken-${System.currentTimeMillis()}.json"))
            Saved()
        } catch (_: IOException) {
            null
        }

    /** 지금 읽은 창의 끝과 리타이어 구간을 더하고, 남아 있는 것 모두. 끝을 모르는 구간은 저장하지 않음. */
    fun remember(
        rests: List<Rest>,
        ends: List<EndedWindow>,
        now: Long,
    ): Pair<List<Rest>, List<EndedWindow>> {
        val saved = current() ?: return rests to ends
        val (open, closed) = rests.partition { it.until == Long.MAX_VALUE }
        val periods =
            (saved.rests + closed.map { SavedRest(it.tool, it.from, it.until) })
                .filter { it.until > now - REST_KEPT_MILLIS }
                .groupBy { it.tool to it.until }
                .map { (_, same) -> same.minBy { it.from } }
                .sortedWith(compareBy({ it.from }, { it.tool }))
        val windows =
            (saved.ends + ends.map { SavedEnd(it.tool, it.window, it.resetsAt) })
                .filter { it.resetsAt > now - END_KEPT_MILLIS }
                .distinct()
                .sortedWith(compareBy({ it.resetsAt }, { it.tool }, { it.window }))
        keep(saved.copy(rests = periods, ends = windows))
        return periods.map { Rest(it.tool, it.from, it.until) } + open to
            windows.map { EndedWindow(it.tool, it.window, it.resetsAt) }
    }

    private fun keep(next: Saved) {
        if (next == saved) return
        saved = next
        val path = file ?: return
        try {
            Files.createDirectories(path.parent)
            val temporary = path.resolveSibling("${path.fileName}.tmp")
            Files.writeString(temporary, Json.encodeToString(Saved.serializer(), next))
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // 다음에 값이 바뀌면 다시 씀.
        }
    }
}
