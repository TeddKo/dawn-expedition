package dawn.core.expedition

import dawn.core.game.Front
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 자동 도전을 끈 때의 직접 도전과 재도전. */
class ManualBossTest {
    private val start =
        install(
            1,
            listOf(Tool.Claude),
        ).copy(stage = 20, tickets = 2, training = 3_000, autoBoss = false)
    private val idle = Usage(emptyList())

    @Test
    fun `직접 도전은 시각을 옮기지 않고 자동 도전과 다른 시드로 싸운다`() {
        val manual = challengeBoss(start, idle, NOW + HOUR, expedition)
        val auto = advance(start.copy(autoBoss = true), idle, NOW + 10 * MINUTE, expedition)

        assertTrue(20 in manual.cleared)
        val replay = assertNotNull(manual.march.replay)
        assertEquals(Front.Boss, replay.front)
        assertNotEquals(assertNotNull(auto.march.replay).seed, replay.seed)
        assertEquals(start.march.at, manual.march.at)
    }

    @Test
    fun `이길 가능성이 낮아 도전하지 않은 것과 싸워서 진 것을 구별한다`() {
        val weak = start.copy(stage = 100, training = 0)

        val waited = advance(weak.copy(autoBoss = true), idle, NOW + 10 * MINUTE, expedition)

        assertTrue(Front.Boss in waited.march.lost)
        assertTrue(assertNotNull(waited.march.declined) < 60)
        assertTrue(waited.march.replay?.front != Front.Boss)
        val fought = challengeBoss(waited, idle, NOW + HOUR, expedition)
        assertNull(fought.march.declined)
    }

    @Test
    fun `보스 앞이 아니거나 도전권이 없으면 그대로다`() {
        assertEquals(start.copy(tickets = 0), challengeBoss(start.copy(tickets = 0), idle, NOW, expedition))
        assertEquals(start.copy(stage = 19), challengeBoss(start.copy(stage = 19), idle, NOW, expedition))
    }

    @Test
    fun `이긴 보스와 다시 싸우면 도전권을 쓰고 증표를 받는다`() {
        val cleared = challengeBoss(start, idle, NOW + HOUR, expedition)
        val boss = cleared.slain.single()

        val again = rematchBoss(cleared, idle, boss, NOW + 2 * HOUR, expedition)

        assertEquals(cleared.tickets - 1, again.tickets)
        assertEquals(cleared.bossTokens.getValue(boss) + 1, again.bossTokens.getValue(boss))
        assertEquals(20, assertNotNull(again.march.replay).value)
        assertEquals(cleared, rematchBoss(cleared, idle, "없는 보스", NOW + 2 * HOUR, expedition))
    }
}
