package dawn.desktop.game

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MINUTE = 60_000L
private const val NOW = 20_000 * 24 * 60 * MINUTE

class PlaceholderPartyTest {
    private val used = mapOf(Tool.Claude to NOW - MINUTE, Tool.Codex to NOW - 2 * MINUTE)

    private fun party(
        vararg full: Tool,
        pin: Tool? = null,
    ) = placeholderParty(
        pin,
        Tool.entries.toSet(),
        full.map { LimitReading(LimitId(it, LimitWindow.Session), 100.0, NOW + 60 * MINUTE, NOW, NOW) },
        emptyMap(),
        used.mapValues { it.value + if (it.key in full) -5 * MINUTE else 0 },
        NOW,
        recentTokens = mapOf(Tool.Claude to 1L, Tool.Codex to 2L),
    )

    @Test
    fun `최근에 많이 쓴 도구가 앞서고 고정하면 고정이 앞선다`() {
        assertEquals(listOf(Tool.Codex, Tool.Claude), party().shown)
        assertEquals(Tool.Claude, party(pin = Tool.Claude).leader)
    }

    @Test
    fun `리타이어한 도구는 빠지고 속도가 줄며 고정 도구는 임시 대장이 대신한다`() {
        val party = party(Tool.Claude, pin = Tool.Claude)
        assertEquals(Triple(Tool.Codex, true, 50), Triple(party.leader, party.acting, party.speedPercent))
    }
}
