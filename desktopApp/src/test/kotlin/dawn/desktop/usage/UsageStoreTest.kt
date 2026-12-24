package dawn.desktop.usage

import com.sun.management.ThreadMXBean
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.lang.management.ManagementFactory
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.appendText
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.fileSize
import kotlin.io.path.readText
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalPathApi::class)
class UsageStoreTest {
    private val folder: Path = createTempDirectory()
    private val roots = UsageRoots(folder.resolve("claude"), folder.resolve("codex"))
    private val now = Instant.parse("2020-01-20T12:00:00Z").toEpochMilli()
    private val today = LocalDate.of(2020, 1, 20)

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun log(
        root: Path,
        name: String,
        vararg lines: String,
    ): Path {
        val file = root.resolve("p").resolve(name)
        file.parent.createDirectories()
        file.writeText(lines.joinToString("") { "$it\n" })
        return file
    }

    private fun time(minutesAgo: Long) = Instant.ofEpochMilli(now - minutesAgo * 60_000).toString()

    private fun line(
        id: String,
        minutesAgo: Long,
        tokens: Long,
        model: String = "claude-test",
    ) = claudeLine(id, "r", time(minutesAgo), model, input = tokens)

    private fun store() = UsageStore(roots, folder.resolve("app/usage.json"), ZoneOffset.UTC)

    private fun refresh(
        store: UsageStore = store(),
        at: Long = now,
    ) = runBlocking { store.refresh(at) }

    @Test
    fun `켠 채로 새로 생긴 파일과 폴더, 이어 쓴 기록은 다음 확인에서 읽는다`() {
        val first = log(roots.claude, "a.jsonl", line("m1", 1, 1))
        val empty = log(roots.claude, "empty.jsonl")
        val store = store()
        refresh(store)
        first.appendText(line("m2", 1, 2) + "\n")
        empty.appendText(line("m3", 1, 4) + "\n")
        log(roots.claude, "b.jsonl", line("m4", 1, 8))
        val folder = roots.claude.resolve("q/r").createDirectories()
        folder.resolve("c.jsonl").writeText(line("m5", 1, 16) + "\n")
        log(roots.codex, "later.jsonl")
        assertEquals(31L, refresh(store, now + 60_000).tokensByDay[Tool.Claude]?.get(today))
    }

    @Test
    fun `하루 넘게 조용하던 파일에 이어 쓴 기록은 5분 안의 전체 확인에서 읽는다`() {
        val old = log(roots.claude, "a.jsonl", line("m1", 1, 1))
        old.setLastModifiedTime(FileTime.fromMillis(now - 2 * 24 * 60 * 60_000L))
        val store = store()
        refresh(store)
        old.appendText(line("m2", 1, 2) + "\n")
        assertEquals(1L, refresh(store, now + 60_000).tokensByDay[Tool.Claude]?.get(today))
        assertEquals(3L, refresh(store, now + 5 * 60_000).tokensByDay[Tool.Claude]?.get(today))
    }

    @Test
    fun `같은 키는 합계가 가장 큰 것만 센다`() {
        log(roots.claude, "a.jsonl", line("m1", 1, 5), line("m1", 1, 9), "{깨진 usage", line("m2", 1, 1))
        log(roots.claude, "b.jsonl", line("m1", 1, 7))
        assertEquals(mapOf(today to 10L), refresh().tokensByDay[Tool.Claude])
    }

    @Test
    fun `최근 14일의 10분 구간과 최근 10분의 합계를 담는다`() {
        val day = 24 * 60L
        log(
            roots.claude,
            "a.jsonl",
            line("old", 40 * day, 1),
            line("month", 20 * day, 2),
            line("a", 63, 4),
            line("b", 61, 8),
            line("c", 9, 16),
            line("zero", 1, 0),
        )
        val snapshot = refresh()
        assertEquals(listOf(12L, 16L), snapshot.activeBuckets)
        assertEquals(16, snapshot.recentTokens)
        assertEquals(30, snapshot.tokensByDay[Tool.Claude]?.values?.sum())
        assertEquals(now - 9 * 60_000, snapshot.lastUsedAt[Tool.Claude])
    }

    @Test
    fun `늘어난 부분만 읽고 다시 켜도 합계가 같다`() {
        val file = log(roots.claude, "a.jsonl", line("m1", 1, 5))
        file.appendText(line("m2", 1, 7))
        val store = store()
        assertEquals(5, refresh(store).recentTokens)
        file.appendText("\n")
        assertEquals(12, refresh(store).recentTokens)
        assertEquals(12, refresh().recentTokens)
    }

    @Test
    fun `바뀐 기록은 10분에 한 번만 저장하고 그 전에 꺼도 잃지 않는다`() {
        val file = log(roots.claude, "a.jsonl", line("m1", 1, 5))
        val cache = folder.resolve("app/usage.json")
        val store = store()
        refresh(store)
        val first = cache.readText()
        file.appendText(line("m2", 1, 7) + "\n")
        assertEquals(12, refresh(store, now + 9 * 60_000).tokensByDay.getValue(Tool.Claude)[today])
        assertEquals(first, cache.readText())
        assertEquals(12, refresh().recentTokens)
        refresh(store, now + 10 * 60_000)
        assertTrue("m2" in cache.readText())
    }

    @Test
    fun `파일이 짧아지면 처음부터 다시 읽는다`() {
        val file = log(roots.claude, "a.jsonl", line("m1", 1, 5), line("m2", 1, 7))
        val store = store()
        refresh(store)
        file.writeText(line("m3", 1, 1) + "\n")
        assertEquals(13, refresh(store).recentTokens)
    }

    @Test
    fun `캐시가 깨졌으면 로그를 다시 읽는다`() {
        log(roots.claude, "a.jsonl", line("m1", 1, 5))
        folder.resolve("app").createDirectories()
        folder.resolve("app/usage.json").writeText("{")
        assertEquals(5, refresh().recentTokens)
    }

    @Test
    fun `Codex의 토큰과 마지막 한도를 담는다`() {
        fun limits(used: Int) = """"primary":{"used_percent":$used.0,"window_minutes":300,"resets_at":1}"""
        log(roots.codex, "new.jsonl", codexLine(time(1), 30, 30, limits(20)))
        log(roots.codex, "old.jsonl", codexLine(time(5), 10, 10, limits(90)))
        val store = store()
        assertEquals(40, refresh(store).recentTokens)
        assertEquals(listOf(20.0), refresh(store).limits.map { it.usedPercent })
        assertEquals(listOf(20.0), refresh().limits.map { it.usedPercent })
    }

    @Test
    fun `알아볼 수 있는 줄이 없는 파일만 있으면 읽을 수 없음이다`() {
        log(roots.codex, "a.jsonl", """{"new_format":1}""")
        assertEquals(setOf(Tool.Codex), refresh().unreadable)
        log(roots.codex, "b.jsonl", codexLine(time(1), 1, 1))
        assertEquals(emptySet(), refresh().unreadable)
    }

    @Test
    fun `특별 모델을 마지막으로 쓴 시각을 남긴다`() {
        log(roots.claude, "a.jsonl", line("m1", 30, 1, "claude-FABLE-5"), line("m2", 1, 1))
        log(roots.codex, "a.jsonl", codexLine(time(1), 1, 1))
        assertEquals(mapOf(Tool.Claude to now - 30 * 60_000), refresh().specialModelAt)
    }

    @Test
    fun `31일 넘게 바뀌지 않은 파일은 읽지 않는다`() {
        val file = log(roots.claude, "a.jsonl", line("m1", 1, 5))
        file.toFile().setLastModified(now - 32 * 24 * 60 * 60_000L)
        assertEquals(0, refresh().recentTokens)
    }

    @Test
    fun `캐시를 저장할 때 할당이 캐시 크기의 한 배 반을 넘지 않는다`() {
        val file = log(roots.claude, "a.jsonl", *Array(20_000) { line("message-$it", 1, 1) })
        val store = store()
        refresh(store)
        val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean

        fun allocated(): Long {
            val before = threads.totalThreadAllocatedBytes
            refresh(store, now + 10 * 60_000)
            return threads.totalThreadAllocatedBytes - before
        }
        val unchanged = allocated()
        file.appendText(line("last", 1, 1) + "\n")
        val saving = allocated() - unchanged
        val size = folder.resolve("app/usage.json").fileSize()
        assertTrue(saving < size * 3 / 2, "저장 할당 $saving, 캐시 $size")
    }

    @Test
    fun `도구마다 가장 늦은 거절 기록을 남기고 다시 켜도 같다`() {
        log(roots.claude, "a.jsonl", claudeRefusal(time(1), "seven_day"), claudeRefusal(time(9), "five_hour"))
        log(roots.codex, "a.jsonl", codexFailure(time(3), "\"usage_limit_exceeded\""))
        val store = store()
        val stops = refresh(store).stops
        assertEquals(LimitWindow.Weekly, stops[Tool.Claude]?.window)
        assertEquals(now - 3 * 60_000, stops[Tool.Codex]?.at)
        assertEquals(stops, refresh().stops)
        assertEquals(emptySet(), refresh(store).unreadable)
        assertEquals(null, refresh(store).lastUsedAt[Tool.Claude])
    }

    @Test
    fun `거절 기록이 없는 옛 캐시도 읽는다`() {
        folder.resolve("app").createDirectories()
        folder.resolve("app/usage.json").writeText(
            """{"files":{},"events":[],"limits":[""" +
                """{"id":{"tool":"Codex","window":"Weekly"},"usedPercent":100.0,"resetsAt":null,"readAt":1}]}""",
        )
        assertEquals(listOf(100.0), refresh().limits.map { it.usedPercent })
    }

    @Test
    fun `100퍼센트를 처음 읽은 시각을 남긴다`() {
        fun full() = """"primary":{"used_percent":100.0,"window_minutes":300,"resets_at":2000000000}"""
        log(roots.codex, "a.jsonl", codexLine(time(9), 1, 1, full()), codexLine(time(1), 2, 1, full()))
        assertEquals(listOf(now - 9 * 60_000), refresh().limits.map { it.fullAt })
    }

    @Test
    fun `설정 폴더 환경 변수를 따른다`() {
        val home = Path.of("home")
        assertEquals(
            home.resolve(".claude/projects") to home.resolve(".codex/sessions"),
            UsageRoots.from(emptyMap(), home).let { it.claude to it.codex },
        )
        assertEquals(
            Path.of("c", "projects") to Path.of("x", "sessions"),
            UsageRoots.from(mapOf("CLAUDE_CONFIG_DIR" to "c", "CODEX_HOME" to "x"), home).let { it.claude to it.codex },
        )
    }
}
