package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CodexLogTest {
    private val at = Instant.parse(TIME).toEpochMilli()

    private fun tokens(lines: List<String>): List<Long> {
        var state = CodexState()
        return lines.mapNotNull { line ->
            val read = readCodexLine(line, "a.jsonl", state)
            state = read?.state ?: state
            read?.event?.tokens
        }
    }

    @Test
    fun `누적값의 차이를 쓰고 같은 값은 세지 않는다`() {
        val lines = listOf(codexLine(TIME, 100, 100), codexLine(TIME, 100, 100), codexLine(TIME, 130, 30))
        assertEquals(listOf(100L, 30L), tokens(lines))
    }

    @Test
    fun `값이 줄면 마지막 요청만큼만 센다`() {
        assertEquals(listOf(100L, 40L), tokens(listOf(codexLine(TIME, 100, 100), codexLine(TIME, 40, 40))))
        val interleaved = listOf(codexLine(TIME, 500, 500), codexLine(TIME, 300, 20), codexLine(TIME, 520, 20))
        assertEquals(listOf(500L, 20L, 20L), tokens(interleaved))
    }

    @Test
    fun `모델명은 턴 정보에서 가져오고 키는 파일과 시각과 누적값으로 만든다`() {
        val turn = """{"timestamp":"$TIME","type":"turn_context","payload":{"model":"gpt-test"}}"""
        val state = readCodexLine(turn, "a.jsonl", CodexState())?.state ?: CodexState()
        assertEquals(
            TokenEvent("a.jsonl:$at:100", Tool.Codex, "gpt-test", at, 100),
            readCodexLine(codexLine(TIME, 100, 100), "a.jsonl", state)?.event,
        )
    }

    @Test
    fun `한도는 창 길이로 정하고 이름이 있으면 모델 한도로 둔다`() {
        val limits =
            """"limit_name":"Spark","primary":{"used_percent":12.5,"window_minutes":10080,"resets_at":2000},""" +
                """"secondary":{"used_percent":3.0,"window_minutes":300,"resets_at":1000}"""
        assertEquals(
            listOf(
                LimitReading(LimitId(Tool.Codex, LimitWindow.Weekly, "Spark"), 12.5, 2_000_000, at),
                LimitReading(LimitId(Tool.Codex, LimitWindow.Session, "Spark"), 3.0, 1_000_000, at),
            ),
            readCodexLine(codexLine(TIME, null, 0, limits), "a.jsonl", CodexState())?.limits,
        )
        val unknown = """"limit_name":null,"primary":{"used_percent":1.0,"window_minutes":60},"secondary":null"""
        assertEquals(emptyList(), readCodexLine(codexLine(TIME, 1, 1, unknown), "a.jsonl", CodexState())?.limits)
    }

    @Test
    fun `깨진 줄과 다른 종류의 줄은 건너뛴다`() {
        assertNull(readCodexLine("""{"payload":{"type":"token_count"""", "a.jsonl", CodexState()))
        val message = """{"timestamp":"$TIME","type":"response_item","payload":{"type":"message"}}"""
        assertNull(readCodexLine(message, "a.jsonl", CodexState()))
    }

    @Test
    fun `한도 초과로 끝난 작업만 거절 기록이다`() {
        fun stop(info: String) = readCodexLine(codexFailure(TIME, info), "a.jsonl", CodexState())?.stop
        assertEquals(LimitStop(Tool.Codex, at), stop("\"usage_limit_exceeded\""))
        assertNull(stop("\"rate_limit_exceeded\""))
        assertNull(stop("\"server_overloaded\""))
        assertNull(stop("""{"usage_limit_exceeded":{}}"""))
        val done = """{"timestamp":"$TIME","type":"event_msg","payload":{"type":"task_complete","error":null}}"""
        assertNull(readCodexLine(done, "a.jsonl", CodexState()))
    }

    private companion object {
        const val TIME = "2030-01-02T03:04:05.006Z"
    }
}

fun codexFailure(
    time: String,
    info: String,
): String =
    """{"timestamp":"$time","type":"event_msg",""" +
        """"payload":{"type":"task_complete","error":{"codex_error_info":$info}}}"""

fun codexLine(
    time: String,
    total: Long?,
    last: Long,
    limits: String? = null,
): String {
    val info =
        total?.let {
            """{"total_token_usage":{"total_tokens":$it},"last_token_usage":{"total_tokens":$last}}"""
        }
    return """{"timestamp":"$time","type":"event_msg",""" +
        """"payload":{"type":"token_count","info":$info,"rate_limits":${limits?.let { "{$it}" }}}}"""
}
