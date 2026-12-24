package dawn.desktop.usage

import kotlin.test.Test
import kotlin.test.assertEquals

private const val TIME = "2026-12-23T00:00:00Z"

/** 성장 토큰 계산에 필요한 캐시 읽기를 도구마다 읽는지 확인. */
class CachedTokensTest {
    @Test
    fun `Codex는 마지막 요청의 캐시 읽기를 읽는다`() {
        val usage = """{"total_tokens":100,"cached_input_tokens":60}"""
        val line =
            """{"timestamp":"$TIME","type":"event_msg","payload":{"type":"token_count",""" +
                """"info":{"total_token_usage":$usage,"last_token_usage":$usage}}}"""
        assertEquals(60, readCodexLine(line, "a.jsonl", CodexState())?.event?.cached)
    }

    @Test
    fun `Kimi와 Grok도 캐시 읽기를 읽는다`() {
        val kimi =
            """{"type":"usage.record","time":1,"usage":{"inputOther":3,"output":4,""" +
                """"inputCacheRead":5,"inputCacheCreation":6}}"""
        assertEquals(5, readKimiLine(kimi)?.events?.single()?.cached)
        val grok =
            """{"timestamp":1,"params":{"update":{"sessionUpdate":"turn_completed","prompt_id":"p",""" +
                """"usage":{"inputTokens":14,"outputTokens":4,"cachedReadTokens":5}}}}"""
        assertEquals(5, readGrokLine(grok)?.events?.single()?.cached)
    }

    @Test
    fun `Copilot은 끝낼 때의 합계에서 캐시 읽기를 읽는다`() {
        val line =
            """{"type":"session.shutdown","timestamp":"$TIME","data":{"modelMetrics":{"m":""" +
                """{"usage":{"inputTokens":20,"outputTokens":7,"cacheReadTokens":5}}}}}"""
        assertEquals(5, readCopilotLine(line, "s", 0)?.events?.single()?.cached)
    }
}
