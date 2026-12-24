package dawn.desktop.usage

import dawn.core.usage.LimitStop
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ClaudeLogTest {
    @Test
    fun `메시지와 요청 식별자를 키로 쓰고 네 가지 토큰을 더한다`() {
        assertEquals(
            TokenEvent("m1 r1", Tool.Claude, "claude-test", Instant.parse(TIME).toEpochMilli(), 10, cached = 4),
            readClaudeLine(claudeLine("m1", "r1", TIME, "claude-test", 1, 2, 3, 4)),
        )
    }

    @Test
    fun `요청 식별자가 없으면 메시지 식별자만 키로 쓴다`() {
        assertEquals("m1", readClaudeLine(claudeLine("m1", null, TIME, input = 1))?.key)
    }

    @Test
    fun `깨진 줄과 사용량이 없는 줄은 건너뛴다`() {
        assertNull(readClaudeLine("""{"message":{"usage":"""))
        assertNull(readClaudeLine("""{"timestamp":"$TIME","message":{"id":"m1","content":"usage"}}"""))
        assertNull(readClaudeLine("""{"timestamp":"어제","message":{"id":"m1","usage":{"input_tokens":1}}}"""))
    }

    @Test
    fun `한도로 거절한 줄은 거절 기록이고 토큰 사용이 아니다`() {
        val line = claudeRefusal(TIME, "five_hour")
        assertEquals(
            LimitStop(Tool.Claude, Instant.parse(TIME).toEpochMilli(), LimitWindow.Session, 2_000_000),
            readClaudeStop(line),
        )
        assertNull(readClaudeLine(line))
        assertEquals(LimitWindow.Weekly, readClaudeStop(claudeRefusal(TIME, "seven_day"))?.window)
    }

    @Test
    fun `모델 한도, 추가 사용, 일시 제한은 거절 기록이 아니다`() {
        assertNull(readClaudeStop(claudeRefusal(TIME, "seven_day_opus")))
        assertNull(readClaudeStop(claudeRefusal(TIME, "five_hour", overage = true)))
        assertNull(readClaudeStop(claudeRefusal(TIME, "five_hour", status = "allowed")))
        assertNull(readClaudeStop(claudeRefusal(TIME, null)))
        assertNull(readClaudeStop(claudeLine("m1", "r1", TIME, input = 1)))
    }

    private companion object {
        const val TIME = "2030-01-02T03:04:05.006Z"
    }
}

fun claudeRefusal(
    time: String,
    type: String?,
    status: String = "rejected",
    overage: Boolean = false,
): String {
    val quota =
        type
            ?.let {
                ""","quotaLimits":{"status":"$status","isUsingOverage":$overage,"resetsAt":2000,"rateLimitType":"$it"}"""
            }.orEmpty()
    return """{"type":"assistant","timestamp":"$time","isApiErrorMessage":true,"error":"rate_limit"$quota,""" +
        """"message":{"id":"e1","model":"<synthetic>","usage":{"input_tokens":0,"output_tokens":0}}}"""
}

fun claudeLine(
    id: String,
    requestId: String?,
    time: String,
    model: String = "claude-test",
    input: Long = 0,
    output: Long = 0,
    cacheWrite: Long = 0,
    cacheRead: Long = 0,
): String {
    val request = requestId?.let { """"requestId":"$it",""" }.orEmpty()
    return """{"type":"assistant","timestamp":"$time",$request"message":{"id":"$id","model":"$model",""" +
        """"usage":{"input_tokens":$input,"output_tokens":$output,""" +
        """"cache_creation_input_tokens":$cacheWrite,"cache_read_input_tokens":$cacheRead,"speed":null}}}"""
}
