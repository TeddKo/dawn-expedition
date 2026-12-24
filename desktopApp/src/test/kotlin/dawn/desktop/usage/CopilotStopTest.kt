package dawn.desktop.usage

import dawn.core.usage.LimitWindow
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CopilotStopTest {
    private val at = Instant.parse("2020-12-20T10:00:00Z").toEpochMilli()

    private fun stop(data: String) =
        readCopilotLine("""{"timestamp":"2020-12-20T10:00:00Z","type":"session.error","data":{$data}}""", "s", 0)?.stop

    @Test
    fun `월 할당량 소진은 다음 달 1일에 끝난다`() {
        val stop = stop(""""errorType":"quota","message":"made up"""")
        assertEquals(LimitWindow.Monthly, stop?.window)
        assertEquals(Instant.parse("2021-01-01T00:00:00Z").toEpochMilli(), stop?.resetsAt)
    }

    @Test
    fun `주간 제한은 알려 준 시간 뒤에 끝난다`() {
        val stop = stop(""""errorType":"rate_limit","errorCode":"user_weekly_rate_limited","retryAfterSeconds":60""")
        assertEquals(LimitWindow.Weekly to at + 60_000, stop?.window to stop?.resetsAt)
    }

    @Test
    fun `잠깐 몰림과 세션 상한은 막힘이 아니다`() {
        assertNull(stop(""""errorType":"rate_limit","errorCode":"rate_limited""""))
        assertNull(stop(""""errorType":"capacity""""))
        assertNull(stop(""""errorType":"session_limits""""))
    }

    @Test
    fun `Grok은 크레딧 소진과 무료 한도만 막힘이다`() {
        fun grok(message: String) =
            readGrokLine(
                """{"timestamp":1,"method":"_x.ai/session/update","params":{"update":""" +
                    """{"sessionUpdate":"retry_state","type":"failed","message":"$message"}}}""",
            )?.stop
        assertEquals(1000, grok("API error (status 402 Payment Required): made up")?.at)
        assertEquals(1000, grok("subscription:free-usage-exhausted: made up")?.at)
        assertNull(grok("API error (status 429 Too Many Requests): made up"))
    }
}
