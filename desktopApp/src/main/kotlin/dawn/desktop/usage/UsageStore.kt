package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import dawn.core.usage.Tool
import dawn.core.usage.withFullAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitOption
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.io.path.createDirectories
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream

private const val DAY = 24 * 60 * 60_000L
private const val BUCKET = 10 * 60_000L
private const val KEEP = 31 * DAY

/** 게임이 아직 정산하지 않은 기록을 더 남기는 기간. core가 늦은 지급을 받는 기간. */
private const val UNPAID_KEEP = 90 * DAY
private const val ACTIVE = 14 * DAY
private const val SAVE_EVERY = 10 * 60_000L

/** 모든 파일을 다시 살피는 간격. 그 사이에는 바뀐 폴더와 하루 안에 바뀐 파일만 확인. */
private const val FULL_SCAN_EVERY = 5 * 60_000L
private const val SILENT_BYTES = 4 * 1024
private const val SILENT_BIG_BYTES = 256 * 1024

/** 요청 하나의 토큰 사용. `key`가 같으면 같은 요청. */
@Serializable
data class TokenEvent(
    val key: String,
    val tool: Tool,
    val model: String?,
    val at: Long,
    val tokens: Long,
    /** [tokens] 가운데 캐시 읽기. */
    val cached: Long = 0,
)

/** 한 번 읽은 결과. `activeBuckets`는 최근 14일에 토큰을 쓴 10분 구간의 합계. */
data class UsageSnapshot(
    val limits: List<LimitReading>,
    val tokensByDay: Map<Tool, Map<LocalDate, Long>>,
    val activeBuckets: List<Long>,
    val recentTokens: Long,
    val lastUsedAt: Map<Tool, Long>,
    val specialModelAt: Map<Tool, Long>,
    val unreadable: Set<Tool>,
    val stops: Map<Tool, LimitStop> = emptyMap(),
    val recentByTool: Map<Tool, Long> = emptyMap(),
    /** 남겨 둔 요청 전부. 게임이 날짜와 시각별로 다시 셈. */
    val events: List<TokenEvent> = emptyList(),
    /** 도구마다 읽는 기록 폴더. */
    val folders: Map<Tool, String> = emptyMap(),
)

/** 도구별 기록 폴더. null이면 읽지 않는 도구. */
data class UsageRoots(
    val claude: Path,
    val codex: Path,
    val kimi: Path? = null,
    val grok: Path? = null,
    val copilot: Path? = null,
) {
    /** 도구마다 읽는 폴더를 [chosen]으로 바꾼 값. 고를 수 없게 된 폴더는 원래 값. */
    fun with(
        chosen: Map<Tool, String>,
        home: Path,
    ): UsageRoots {
        fun pick(tool: Tool) = chosen[tool]?.let { chosenFolder(it, home) }
        return UsageRoots(
            pick(Tool.Claude) ?: claude,
            pick(Tool.Codex) ?: codex,
            pick(Tool.Kimi) ?: kimi,
            pick(Tool.Grok) ?: grok,
            pick(Tool.Copilot) ?: copilot,
        )
    }

    /** 도구마다 읽는 폴더. */
    fun folders(): Map<Tool, String> =
        listOf(
            Tool.Claude to claude,
            Tool.Codex to codex,
            Tool.Kimi to kimi,
            Tool.Grok to grok,
            Tool.Copilot to copilot,
        ).mapNotNull { (tool, path) -> path?.let { tool to it.toString() } }
            .toMap()

    /** 환경 변수에서 폴더를 찾는 생성 함수 모음. */
    companion object {
        /** `CLAUDE_CONFIG_DIR`처럼 도구마다 정해진 환경 변수를 따르는 기록 폴더. */
        fun from(
            environment: Map<String, String>,
            home: Path,
        ): UsageRoots {
            fun folder(
                variable: String,
                default: String,
            ) = environment[variable]?.takeIf { it.isNotBlank() }?.let { userPath(it, home) } ?: home.resolve(default)
            return UsageRoots(
                folder("CLAUDE_CONFIG_DIR", ".claude").resolve("projects"),
                folder("CODEX_HOME", ".codex").resolve("sessions"),
                folder("KIMI_CODE_HOME", ".kimi-code"),
                folder("GROK_HOME", ".grok"),
                folder("COPILOT_HOME", ".copilot").resolve("session-state"),
            )
        }
    }
}

/**
 * 기록을 늘어난 부분만 읽고 최근 31일의 사용을 `cacheFile`에 남기는 저장소.
 *
 * 앱 버전이 [version]으로 바뀌면 모르는 줄이 있던 파일은 처음부터 다시 읽음.
 * 저장하기 전에 꺼지면 다음 실행에서 그만큼 다시 읽으므로 10분에 한 번만 저장.
 */
class UsageStore(
    private val roots: UsageRoots,
    private val cacheFile: Path,
    private val zone: ZoneId,
    private val version: String = System.getProperty("jpackage.app-version").orEmpty(),
    private val home: Path = Path.of(System.getProperty("user.home")),
) {
    private val mutex = Mutex()
    private val files = mutableMapOf<String, FileState>()
    private val events = mutableMapOf<String, TokenEvent>()
    private val limits = mutableMapOf<LimitId, LimitReading>()
    private val stops = mutableMapOf<Tool, LimitStop>()
    private val specials = specialMatches()
    private var loaded = false
    private var unsaved = false
    private var savedAt: Long? = null
    private var scannedAt: Long? = null

    /** 마지막으로 읽은 폴더 목록. 값은 그때 폴더가 바뀐 시각. */
    private val folders = mutableMapOf<Path, Folder>()
    private var picked = emptyMap<Tool, String>()
    private var reading = roots
    private var sources = sources()

    /**
     * 새로 늘어난 기록을 읽은 `now` 시점의 사용량.
     *
     * [keepFrom]이나 도구별 [unpaid] 뒤의 기록은 31일이 지나도 남김. [unpaid]는 90일까지.
     */
    suspend fun refresh(
        now: Long,
        keepFrom: Long = now,
        unpaid: Map<Tool, Long> = emptyMap(),
        chosen: Map<Tool, String> = emptyMap(),
    ): UsageSnapshot =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                if (!loaded) load()
                if (chosen != picked) {
                    picked = chosen
                    reading = roots.with(chosen, home)
                    sources = sources()
                    scannedAt = null
                }
                // 앱이 오래 꺼져 있었으면 마지막 정산 뒤의 기록까지 읽음.
                val common = minOf(now - KEEP, keepFrom)
                val since = { tool: Tool -> minOf(common, maxOf(unpaid[tool] ?: now, now - UNPAID_KEEP)) }
                val look = { tool: Tool, file: Path, attributes: BasicFileAttributes ->
                    if (attributes.lastModifiedTime().toMillis() >= since(tool)) {
                        ensureActive()
                        if (read(tool, file, attributes)) unsaved = true
                    }
                }
                // 시계를 되돌렸으면 다시 전부 살핌.
                if (scannedAt?.let { now - it in 0 until FULL_SCAN_EVERY } == true) {
                    scanChanged(now, look)
                } else {
                    if (scanAll(since, look)) unsaved = true
                    scannedAt = now
                }
                if (events.values.removeAll { it.at < since(it.tool) }) unsaved = true
                if (unsaved && now - (savedAt ?: 0) >= SAVE_EVERY) {
                    save()
                    unsaved = false
                    savedAt = now
                }
                snapshot(now)
            }
        }

    /** 도구마다 읽을 폴더와 파일 이름. 하위 에이전트의 Grok 기록은 부모 기록에 합산되어 제외. */
    private fun sources(): List<Source> {
        fun named(name: String) = { file: Path -> file.fileName.toString() == name }
        val jsonl = { file: Path -> file.fileName.toString().endsWith(".jsonl") }
        return listOfNotNull(
            Source(Tool.Claude, reading.claude, jsonl),
            Source(Tool.Codex, reading.codex, jsonl),
            reading.kimi?.let { Source(Tool.Kimi, it.resolve("sessions"), named("wire.jsonl")) },
            reading.grok?.let { root ->
                Source(Tool.Grok, root.resolve("sessions")) {
                    named("updates.jsonl")(it) && !subagent(it.toFile())
                }
            },
            reading.grok?.let { Source(Tool.Grok, it.resolve("logs"), named("unified.jsonl")) },
            reading.copilot?.let { Source(Tool.Copilot, it, named("events.jsonl")) },
        )
    }

    /** 모든 폴더를 다시 읽고 사라졌거나 오래된 파일의 상태를 지움. 지웠으면 true. */
    private fun scanAll(
        since: (Tool) -> Long,
        look: (Tool, Path, BasicFileAttributes) -> Unit,
    ): Boolean {
        folders.clear()
        val seen = mutableSetOf<String>()
        sources.forEach { source ->
            walk(source, source.root) { tool, file, attributes ->
                if (attributes.lastModifiedTime().toMillis() >= since(tool)) seen += file.toString()
                look(tool, file, attributes)
            }
        }
        return files.keys.retainAll(seen)
    }

    /**
     * 파일이 생기거나 없어진 폴더와 하루 안에 바뀐 파일만 확인.
     *
     * 기록 파일은 만 개를 넘기도 해 매번 전부 살피면 쉬는 동안의 CPU를 가장 많이 씀.
     */
    private fun scanChanged(
        now: Long,
        look: (Tool, Path, BasicFileAttributes) -> Unit,
    ) {
        for ((path, folder) in folders.toList()) {
            try {
                val modified = Files.getLastModifiedTime(path)
                if (modified == folder.modified) continue
                folders[path] = Folder(folder.source, modified)
                Files.newDirectoryStream(path).use { children ->
                    for (child in children) {
                        val attributes = Files.readAttributes(child, BasicFileAttributes::class.java)
                        if (attributes.isDirectory) {
                            if (child !in folders) walk(folder.source, child, look)
                        } else if (attributes.isRegularFile && folder.source.wanted(child)) {
                            look(folder.source.tool, child, attributes)
                        }
                    }
                }
            } catch (_: IOException) {
                folders.remove(path)
            }
        }
        files
            .filterValues { it.modifiedAt >= now - DAY }
            .forEach { (path, state) ->
                val file = Path.of(path)
                try {
                    look(state.tool, file, Files.readAttributes(file, BasicFileAttributes::class.java))
                } catch (_: IOException) {
                    // 지워진 파일의 상태는 다음 전체 확인에서 지움.
                }
            }
    }

    private fun walk(
        source: Source,
        start: Path,
        look: (Tool, Path, BasicFileAttributes) -> Unit,
    ) {
        val visitor =
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(
                    dir: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    folders[dir] = Folder(source, attrs.lastModifiedTime())
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(
                    file: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    if (attrs.isRegularFile && source.wanted(file)) look(source.tool, file, attrs)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(
                    file: Path,
                    exc: IOException,
                ) = FileVisitResult.CONTINUE

                override fun postVisitDirectory(
                    dir: Path,
                    exc: IOException?,
                ) = FileVisitResult.CONTINUE
            }
        Files.walkFileTree(start, setOf(FileVisitOption.FOLLOW_LINKS), Int.MAX_VALUE, visitor)
    }

    private fun subagent(updates: File): Boolean {
        val summary = File(updates.parentFile, "summary.json")
        val kind =
            try {
                summary.takeIf { it.isFile }?.let { jsonOf(it.readText())?.get("session_kind").text() }
            } catch (_: IOException) {
                null
            }
        return kind?.startsWith("subagent") == true
    }

    private fun read(
        tool: Tool,
        file: Path,
        attributes: BasicFileAttributes,
    ): Boolean {
        val path = file.toString()
        val size = attributes.size()
        val old = files[path]?.takeIf { it.offset <= size } ?: FileState(tool)
        if (size == old.offset) {
            // 빈 파일도 기억해, 폴더가 바뀌지 않아도 이어 쓰는 것을 확인.
            files.getOrPut(path) { old.copy(modifiedAt = attributes.lastModifiedTime().toMillis()) }
            return false
        }
        var state = old
        var lastUnknown: Boolean? = null
        val offset =
            try {
                readLines(file, old.offset, marksOf(tool)) { bytes, start, end ->
                    if (state.unsupported) {
                        lastUnknown = true
                        return@readLines
                    }
                    // 한 줄에 메모리가 모자라도 그 줄만 건너뛰고 다시 읽지 않음.
                    val read =
                        try {
                            parse(tool, bytes.decodeToString(start, end), file, state)
                        } catch (_: OutOfMemoryError) {
                            null
                        } ?: return@readLines
                    val used = read.events.isNotEmpty() || read.limits.isNotEmpty() || read.stop != null
                    if (tool != Tool.Codex || read.unknown || used) lastUnknown = read.unknown
                    state =
                        state.copy(
                            recognized = state.recognized || !read.unknown,
                            total = read.total ?: state.total,
                            unsupported = read.unsupported,
                            model = read.model ?: state.model,
                        )
                    read.events.forEach(::add)
                    read.limits.forEach(::add)
                    read.stop?.let(::add)
                }
            } catch (_: IOException) {
                return false
            }
        val modified = file.toFile().lastModified()
        files[path] =
            state.copy(
                offset = offset,
                modifiedAt = modified,
                goodAt = if (lastUnknown == false) modified else state.goodAt,
                unknownAt =
                    when (lastUnknown) {
                        true -> modified
                        false -> 0
                        null -> state.unknownAt
                    },
            )
        return offset != old.offset
    }

    private fun parse(
        tool: Tool,
        line: String,
        file: Path,
        state: FileState,
    ): LogLine? =
        when (tool) {
            Tool.Claude -> {
                claudeLine(line)
            }

            Tool.Codex -> {
                val name = file.fileName.toString()
                val read = readCodexLine(line, name, CodexState(state.total, state.model))
                when {
                    read != null -> {
                        LogLine(
                            events = listOfNotNull(read.event),
                            limits = read.limits,
                            stop = read.stop,
                            total = read.state.total,
                            model = read.state.model,
                        )
                    }

                    codexUnknown(line, name) -> {
                        unknownLine
                    }

                    else -> {
                        null
                    }
                }
            }

            Tool.Kimi -> {
                readKimiLine(line)
            }

            Tool.Grok -> {
                readGrokLine(line)
            }

            Tool.Copilot -> {
                readCopilotLine(line, file.parent.fileName.toString(), state.total)
            }
        }

    /** 토큰이 0인 줄은 모르는 모양의 사용량일 수 있어 다시 확인. */
    private fun claudeLine(line: String): LogLine? {
        val event = readClaudeLine(line)
        val stop = readClaudeStop(line)
        return when {
            stop == null && (event == null || event.tokens == 0L) && claudeUnknown(line) -> unknownLine
            event != null || stop != null -> LogLine(events = listOfNotNull(event), stop = stop)
            else -> null
        }
    }

    private fun marksOf(tool: Tool): LineMarks =
        when (tool) {
            Tool.Claude -> CLAUDE_MARKS
            Tool.Codex -> CODEX_MARKS
            Tool.Kimi -> KIMI_MARKS
            Tool.Grok -> GROK_MARKS
            Tool.Copilot -> COPILOT_MARKS
        }

    /**
     * 모르는 형식의 파일이 알아본 파일보다 새로 바뀐 도구.
     *
     * Claude와 Codex는 읽은 파일 가운데 알아본 것이 하나도 없는 때와, 마지막으로 알아본 뒤에 바뀐 파일에서
     * 사용량이 나오지 않는 때도 포함. 나머지 도구는 사용량 없는 파일이 흔해 제외.
     */
    private fun unreadable(): Set<Tool> =
        files.values
            .filter { it.offset > 0 }
            .groupBy { it.tool }
            .filter { (tool, states) ->
                val main = tool == Tool.Claude || tool == Tool.Codex
                val silent = main && states.none { it.recognized }
                silent || (main && newestSilent(states)) || states.maxOf { it.unknownAt } > states.maxOf { it.goodAt }
            }.keys

    // shortcut: 응답 전에 끝낸 큰 대화 둘도 걸림. 다음 응답을 읽으면 풀리고, 이어 쓴 옛 파일은 잡지 못함.
    private fun newestSilent(states: List<FileState>): Boolean {
        val good = states.maxOf { it.goodAt }
        if (good == 0L) return false
        val silent = states.filter { it.goodAt == 0L && it.modifiedAt > good && it.offset >= SILENT_BYTES }
        return silent.size >= 2 || silent.any { it.offset >= SILENT_BIG_BYTES }
    }

    /** 같은 요청은 가장 큰 값을 처음 시각에 셈. 날이 바뀐 뒤의 줄로 두 날에 정산하지 않음. */
    private fun add(event: TokenEvent) {
        val old = events[event.key]
        if (event.tokens <= (old?.tokens ?: 0)) return
        events[event.key] = event.copy(at = minOf(event.at, old?.at ?: event.at))
    }

    private fun add(reading: LimitReading) {
        val previous = limits[reading.id]
        if (reading.readAt >= (previous?.readAt ?: reading.readAt)) limits[reading.id] = withFullAt(previous, reading)
    }

    private fun add(stop: LimitStop) {
        if (stop.at >= (stops[stop.tool]?.at ?: stop.at)) stops[stop.tool] = stop
    }

    /** 사용 기록은 수만 건이므로 한 번만 훑고, 날짜는 하루가 바뀔 때만 다시 계산. */
    private fun snapshot(now: Long): UsageSnapshot {
        val tokensByDay = mutableMapOf<Tool, MutableMap<LocalDate, Long>>()
        val buckets = sortedMapOf<Long, Long>()
        val lastUsedAt = mutableMapOf<Tool, Long>()
        val specialModelAt = mutableMapOf<Tool, Long>()
        val recentByTool = mutableMapOf<Tool, Long>()
        var day = LocalDate.EPOCH
        var dayFrom = 0L
        var dayTo = 0L
        for (event in events.values) {
            val at = event.at
            val tool = event.tool
            if (at < dayFrom || at >= dayTo) {
                day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
                dayFrom = day.atStartOfDay(zone).toInstant().toEpochMilli()
                dayTo =
                    day
                        .plusDays(1)
                        .atStartOfDay(zone)
                        .toInstant()
                        .toEpochMilli()
            }
            tokensByDay.getOrPut(tool) { mutableMapOf() }.merge(day, event.tokens, Long::plus)
            if (at > now - ACTIVE) buckets.merge(at.floorDiv(BUCKET), event.tokens, Long::plus)
            lastUsedAt.merge(tool, at, ::maxOf)
            recentByTool.merge(tool, if (at > now - BUCKET) event.tokens else 0, Long::plus)
            if (at > (specialModelAt[tool] ?: Long.MIN_VALUE) && special(event)) specialModelAt[tool] = at
        }
        return UsageSnapshot(
            limits = limits.values.toList(),
            tokensByDay = tokensByDay,
            activeBuckets = buckets.values.toList(),
            recentTokens = recentByTool.values.sum(),
            lastUsedAt = lastUsedAt,
            specialModelAt = specialModelAt,
            unreadable = unreadable(),
            stops = stops.toMap(),
            recentByTool = recentByTool,
            events = events.values.toList(),
            folders = reading.folders(),
        )
    }

    private fun special(event: TokenEvent): Boolean =
        specials.any {
            event.model?.contains(it, ignoreCase = true) ==
                true
        }

    @OptIn(ExperimentalSerializationApi::class)
    private fun load() {
        loaded = true
        val cache =
            try {
                cacheFile.inputStream().buffered().use { Json.decodeFromStream<Cache>(it) }
            } catch (_: IOException) {
                return
            } catch (_: IllegalArgumentException) {
                return
            }
        files.putAll(
            if (cache.version == version) {
                cache.files
            } else {
                cache.files.mapValues { (_, it) ->
                    if (it.unsupported || it.unknownAt > 0) FileState(it.tool, modifiedAt = it.modifiedAt) else it
                }
            },
        )
        cache.events.associateByTo(events) { it.key }
        cache.limits.associateByTo(limits) { it.id }
        cache.stops.associateByTo(stops) { it.tool }
    }

    /** 저장에 실패하면 다음 실행에서 기록을 다시 읽음. */
    @OptIn(ExperimentalSerializationApi::class)
    private fun save() {
        val cache = Cache(files, events.values.toList(), limits.values.toList(), stops.values.toList(), version)
        try {
            cacheFile.parent?.createDirectories()
            val temporary = cacheFile.resolveSibling("${cacheFile.fileName}.tmp")
            temporary.outputStream().buffered().use { Json.encodeToStream(cache, it) }
            Files.move(temporary, cacheFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            return
        }
    }

    private companion object {
        val CLAUDE_MARKS = LineMarks("\"input_tokens\"", "\"quotaLimits\"", "\"type\":\"assistant\"")
        val CODEX_MARKS = LineMarks("token_count", "turn_context", "usage_limit_exceeded")
        val KIMI_MARKS = LineMarks("usage.record", "turn.ended", "protocol_version")
        val GROK_MARKS = LineMarks("turn_completed", "retry_state", "billing: fetched credits config")
        val COPILOT_MARKS = LineMarks("assistant.message\"", "session.shutdown", "session.error", "session.start")
    }
}

/** 사용자가 적은 경로. 앞의 `~`는 [home]. */
fun userPath(
    value: String,
    home: Path,
): Path {
    val inHome = value == "~" || value.startsWith("~/") || value.startsWith("~\\")
    return if (inHome) home.resolve(value.drop(2)) else Path.of(value)
}

/** 설정에서 고를 수 있는 폴더. 있는 폴더의 전체 경로만 받고, 홈 폴더와 드라이브 전체는 훑는 양이 커서 제외. */
fun chosenFolder(
    value: String,
    home: Path,
): Path? =
    try {
        userPath(value.trim(), home).takeIf {
            it.isAbsolute && it.parent != null && it.normalize() != home.normalize() && Files.isDirectory(it)
        }
    } catch (_: InvalidPathException) {
        null
    }

/** 도구 하나의 기록을 두는 폴더와 읽을 파일. */
private class Source(
    val tool: Tool,
    val root: Path,
    val wanted: (Path) -> Boolean,
)

private class Folder(
    val source: Source,
    val modified: FileTime,
)

@Serializable
private data class FileState(
    val tool: Tool,
    val offset: Long = 0,
    val recognized: Boolean = false,
    val total: Long = 0,
    val model: String? = null,
    val goodAt: Long = 0,
    val unknownAt: Long = 0,
    val modifiedAt: Long = 0,
    val unsupported: Boolean = false,
)

@Serializable
private data class Cache(
    val files: Map<String, FileState>,
    val events: List<TokenEvent>,
    val limits: List<LimitReading>,
    val stops: List<LimitStop> = emptyList(),
    val version: String = "",
)

@Serializable
private data class SpecialModel(
    val label: String,
    val match: String,
)

private fun specialMatches(): List<String> {
    val text =
        checkNotNull(UsageStore::class.java.getResource("/models/special.json")) { "특별 모델 파일 없음" }.readText()
    return Json.decodeFromString<List<SpecialModel>>(text).map { it.match }
}
