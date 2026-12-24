package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ClockBackTest {
    private val ahead = NOW + 100 * DAY_MILLIS

    @Test
    fun `앞서간 시계가 돌아오면 미궁 충전 시각을 지금으로 당긴다`() {
        val state = firstRun().copy(stage = 100, labyrinthAt = ahead)

        assertEquals(NOW, state.on(LabyrinthFinished(false, NOW)).labyrinthAt)
    }

    @Test
    fun `앞서간 직업 변경일은 다음 날 풀린다`() {
        val start = firstRun()
        val hero = start.hero(Tool.Claude).copy(jobChangedDay = TODAY + 100)
        val state = start.copy(heroes = mapOf(Tool.Claude to hero))
        val after =
            state
                .on(ChangeJob(Tool.Claude, "archer", TODAY, NOW))
                .on(ChangeJob(Tool.Claude, "archer", TODAY + 1, NOW + DAY_MILLIS))

        assertEquals("archer", after.hero(Tool.Claude).job)
    }

    @Test
    fun `앞서간 원정대장 시각은 10분 뒤 풀린다`() {
        val state = twoHeroes().copy(leaderSince = ahead)
        val busy = mapOf(Tool.Codex to 1L)
        val after =
            state
                .on(Activity(NOW + HOUR, busy, emptySet()))
                .on(Activity(NOW + HOUR + 11 * MINUTE, busy, emptySet()))

        assertEquals(Tool.Codex, after.leader)
    }

    @Test
    fun `앞서간 특성 자리는 하루 뒤 자동으로 고른다`() {
        val start = firstRun()
        val slot = TraitSlot(ahead, content.traits.take(3))
        val state = start.copy(heroes = mapOf(Tool.Claude to start.hero(Tool.Claude).copy(traits = listOf(slot))))
        val after = state.collect(NOW + HOUR).collect(NOW + 26 * HOUR)

        assertNotNull(
            after
                .hero(Tool.Claude)
                .traits
                .first()
                .chosen,
        )
    }
}
