package dawn.desktop.usage

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 도구와 형식 버전마다 지어낸 표본(`resources/logs`)으로 읽기와 모르는 형식을 확인. */
@OptIn(ExperimentalPathApi::class)
class LogFormatTest {
    private val folder: Path = createTempDirectory()
    private val roots =
        UsageRoots(
            folder.resolve("claude"),
            folder.resolve("codex"),
            folder.resolve("kimi"),
            folder.resolve("grok"),
            folder.resolve("copilot"),
        )
    private val store = UsageStore(roots, folder.resolve("app/usage.json"), ZoneOffset.UTC)
    private val now = Instant.parse("2020-01-20T12:00:00Z").toEpochMilli()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun sample(name: String): String =
        checkNotNull(javaClass.getResource("/logs/$name.jsonl")) { name }.readText()

    /** [modified]는 지금보다 몇 분 전에 바뀐 파일인지. */
    private fun put(
        sample: String,
        path: String,
        modified: Long = 30,
    ) {
        val file = folder.resolve(path)
        file.parent.createDirectories()
        file.writeText(sample(sample))
        file.toFile().setLastModified(now - modified * 60_000)
    }

    private fun refresh() = runBlocking { store.refresh(now) }

    private fun total(
        snapshot: UsageSnapshot,
        tool: Tool,
    ) = snapshot.tokensByDay[tool]?.values?.sum()

    private fun known(
        tool: Tool,
        path: String,
        sample: String,
        tokens: Long?,
    ) {
        put(sample, path)
        val snapshot = refresh()
        assertEquals(tokens, total(snapshot, tool))
        assertEquals(emptySet(), snapshot.unreadable)
    }

    /** 옛 표본을 읽은 뒤 더 새로 바뀐 파일이 모르는 형식이면 읽을 수 없음이고 마지막 값은 남음. */
    private fun changed(
        tool: Tool,
        old: Pair<String, String>,
        new: Pair<String, String>,
    ) {
        put(old.second, old.first, modified = 30)
        val before = refresh()
        put(new.second, new.first, modified = 1)
        val after = refresh()
        assertEquals(setOf(tool), after.unreadable)
        assertEquals(total(before, tool), total(after, tool))
        assertEquals(before.limits, after.limits)
    }

    @Test
    fun `Claude 요청 식별자가 있는 형식`() = known(Tool.Claude, "claude/p/a.jsonl", "claude/with-request-id", 18)

    @Test
    fun `Claude 요청 식별자가 없는 형식`() = known(Tool.Claude, "claude/p/a.jsonl", "claude/without-request-id", 18)

    @Test
    fun `Claude 모르는 형식`() =
        changed(
            Tool.Claude,
            "claude/p/a.jsonl" to "claude/with-request-id",
            "claude/p/b.jsonl" to "claude/unknown",
        )

    @Test
    fun `Codex 누적값과 한도가 있는 형식`() = known(Tool.Codex, "codex/a.jsonl", "codex/info-and-limits", 18)

    @Test
    fun `Codex 한도만 있는 형식`() = known(Tool.Codex, "codex/a.jsonl", "codex/limits-only", null)

    @Test
    fun `Codex 모르는 형식`() =
        changed(Tool.Codex, "codex/a.jsonl" to "codex/info-and-limits", "codex/b.jsonl" to "codex/unknown")

    @Test
    fun `Kimi 1_4 형식`() = known(Tool.Kimi, "kimi/sessions/w/s/agents/main/wire.jsonl", "kimi/wire-1.4", 18)

    @Test
    fun `Kimi 1_5 형식과 한도 소진`() {
        known(Tool.Kimi, "kimi/sessions/w/s/agents/main/wire.jsonl", "kimi/wire-1.5", 18)
        val stop = refresh().stops.getValue(Tool.Kimi)
        assertEquals(Instant.parse("2020-01-20T11:00:01Z").toEpochMilli(), stop.at)
        assertNull(stop.resetsAt)
    }

    @Test
    fun `Kimi 모르는 형식`() =
        changed(
            Tool.Kimi,
            "kimi/sessions/w/s/agents/main/wire.jsonl" to "kimi/wire-1.5",
            "kimi/sessions/w/t/agents/main/wire.jsonl" to "kimi/unknown",
        )

    @Test
    fun `Kimi 복제한 대화의 같은 요청은 한 번만 센다`() {
        put("kimi/wire-1.4", "kimi/sessions/w/s/agents/main/wire.jsonl")
        put("kimi/wire-1.4", "kimi/sessions/w/fork/agents/main/wire.jsonl")
        assertEquals(18, total(refresh(), Tool.Kimi))
    }

    @Test
    fun `Grok 사용량이 있는 형식`() = known(Tool.Grok, "grok/sessions/c/s/updates.jsonl", "grok/updates-usage", 18)

    @Test
    fun `Grok 사용량이 없는 옛 형식`() = known(Tool.Grok, "grok/sessions/c/s/updates.jsonl", "grok/updates-old", null)

    @Test
    fun `Grok 주간 크레딧`() {
        put("grok/billing-weekly", "grok/logs/unified.jsonl")
        val reading = refresh().limits.single()
        assertEquals(LimitWindow.Weekly to 42.5, reading.id.window to reading.usedPercent)
        assertEquals(Instant.parse("2020-01-26T00:00:00Z").toEpochMilli(), reading.resetsAt)
    }

    @Test
    fun `Grok 월간 크레딧`() {
        put("grok/billing-monthly", "grok/logs/unified.jsonl")
        assertEquals(
            LimitWindow.Monthly,
            refresh()
                .limits
                .single()
                .id.window,
        )
    }

    @Test
    fun `Grok 옛 결제 형식은 한도 없이 읽는다`() {
        put("grok/billing-legacy", "grok/logs/unified.jsonl")
        val snapshot = refresh()
        assertEquals(emptyList(), snapshot.limits)
        assertEquals(emptySet(), snapshot.unreadable)
    }

    @Test
    fun `Grok 모르는 형식`() =
        changed(
            Tool.Grok,
            "grok/sessions/c/s/updates.jsonl" to "grok/updates-usage",
            "grok/sessions/c/t/updates.jsonl" to "grok/unknown",
        )

    @Test
    fun `Grok 하위 에이전트 기록은 부모에 든 값이라 세지 않는다`() {
        put("grok/updates-usage", "grok/sessions/c/sub/updates.jsonl")
        folder.resolve("grok/sessions/c/sub/summary.json").writeText("""{"session_kind":"subagent"}""")
        assertNull(total(refresh(), Tool.Grok))
    }

    @Test
    fun `Copilot 1 형식은 메시지와 종료 합계를 겹치지 않게 센다`() = known(Tool.Copilot, "copilot/s/events.jsonl", "copilot/events-v1", 27)

    @Test
    fun `Copilot 모르는 형식`() =
        changed(
            Tool.Copilot,
            "copilot/s/events.jsonl" to "copilot/events-v1",
            "copilot/t/events.jsonl" to "copilot/unknown",
        )

    @Test
    fun `모르는 형식 뒤에 알아보는 기록이 더 새로 생기면 다시 읽는다`() {
        put("kimi/unknown", "kimi/sessions/w/t/agents/main/wire.jsonl", modified = 30)
        put("kimi/wire-1.5", "kimi/sessions/w/s/agents/main/wire.jsonl", modified = 1)
        assertEquals(emptySet(), refresh().unreadable)
    }

    private fun write(
        path: String,
        modified: Long,
        vararg lines: String,
    ) {
        val file = folder.resolve(path)
        file.parent.createDirectories()
        file.writeText(lines.joinToString("") { "$it\n" })
        file.toFile().setLastModified(now - modified * 60_000)
    }

    /** 이름이 모두 바뀌어 어떤 표시에도 걸리지 않는 지어낸 대화 기록. */
    private val renamed = List(100) { """{"kind":"reply","stats":{"spent":$it},"pad":"0123456789"}""" }

    private fun renamedFiles(
        tool: Tool,
        old: Pair<String, String>,
        folderName: String,
    ) {
        put(old.second, old.first, modified = 30)
        refresh()
        write("$folderName/x.jsonl", 2, *renamed.toTypedArray())
        assertEquals(emptySet(), refresh().unreadable, "새 파일 하나")
        write("$folderName/y.jsonl", 1, *renamed.toTypedArray())
        assertEquals(setOf(tool), refresh().unreadable)
    }

    @Test
    fun `Claude 표시까지 바뀐 새 파일이 이어지면 읽을 수 없음이다`() =
        renamedFiles(Tool.Claude, "claude/p/a.jsonl" to "claude/with-request-id", "claude/p")

    @Test
    fun `Codex 표시까지 바뀐 새 파일이 이어지면 읽을 수 없음이다`() =
        renamedFiles(Tool.Codex, "codex/a.jsonl" to "codex/info-and-limits", "codex")

    @Test
    fun `Codex 모르는 토큰 줄 뒤의 turn_context는 읽은 것으로 치지 않는다`() {
        put("codex/info-and-limits", "codex/a.jsonl", modified = 30)
        val turn = """{"timestamp":"2020-01-20T11:00:00.000Z","type":"turn_context","payload":{"model":"gpt-test"}}"""
        write("codex/b.jsonl", 1, turn, sample("codex/unknown").trim(), turn)
        assertEquals(setOf(Tool.Codex), refresh().unreadable)
    }

    private fun copilot(
        type: String,
        data: String,
        minute: Int,
    ) = """{"timestamp":"2020-01-20T11:0$minute:00.000Z","type":"$type","data":{$data}}"""

    /** 첫 실행(메시지 4, 종료 27) 뒤에 이어서 메시지 3을 더 쓰고 [input]+3으로 끝낸 세션의 합계. */
    private fun resumed(input: Long): Long? {
        fun message(
            id: String,
            tokens: Int,
            minute: Int,
        ) = copilot("assistant.message", """"apiCallId":"$id","outputTokens":$tokens""", minute)

        fun shutdown(
            input: Long,
            output: Int,
            minute: Int,
        ) = copilot(
            "session.shutdown",
            """"modelMetrics":{"gpt-test":{"usage":{"inputTokens":$input,"outputTokens":$output}}}""",
            minute,
        )
        write(
            "copilot/s/events.jsonl",
            1,
            message("c1", 4, 0),
            shutdown(20, 7, 1),
            copilot("session.resume", "", 2),
            message("c2", 3, 3),
            shutdown(input, 3, 4),
        )
        return total(refresh(), Tool.Copilot)
    }

    @Test
    fun `Copilot 종료 합계가 이어서 쌓이면 늘어난 만큼만 센다`() {
        assertEquals(40, resumed(input = 37))
    }

    @Test
    fun `Copilot 종료 합계가 이어 연 구간만이어도 두 번 세지 않는다`() {
        // 구간만이면 실제 합계는 27 + 구간(입력 + 출력 3).
        assertEquals(30, resumed(input = 10))
    }

    @Test
    fun `새 도구의 폴더 환경 변수를 따른다`() {
        val home = Path.of("home")
        val roots = UsageRoots.from(emptyMap(), home)
        assertEquals(home.resolve(".kimi-code"), roots.kimi)
        assertEquals(home.resolve(".grok"), roots.grok)
        assertEquals(home.resolve(".copilot/session-state"), roots.copilot)
        val moved = UsageRoots.from(mapOf("KIMI_CODE_HOME" to "k", "GROK_HOME" to "g", "COPILOT_HOME" to "c"), home)
        assertEquals(
            Triple(Path.of("k"), Path.of("g"), Path.of("c", "session-state")),
            Triple(moved.kimi, moved.grok, moved.copilot),
        )
    }
}
