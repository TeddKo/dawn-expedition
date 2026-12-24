package dawn.core.game

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun GameState.hunt(hours: Int): GameState {
    var state = this
    repeat(hours / 12) { state = state.collect(state.collectedAt + 12 * HOUR) }
    return state
}

private fun GameState.atLevel(level: Int): GameState {
    var state = copy(stage = 120)
    while (heroLevel(state, Tool.Claude, content) < level) state = state.collect(state.collectedAt + HOUR)
    return state
}

class GrowthTest {
    @Test
    fun `레벨에 따라 직업 기술과 단계가 열린다`() {
        assertEquals(listOf(JobUnlock.Effect), jobUnlocks(4))
        assertEquals(listOf(JobUnlock.Effect, JobUnlock.Skill), jobUnlocks(14))
        assertEquals(JobUnlock.entries.toList(), jobUnlocks(30))
        assertEquals(listOf(1, 1, 2, 2, 3), listOf(1, 9, 10, 29, 30).map { petStage(it) })
        assertEquals(1, levelOf(1.9, 60))
        assertEquals(2, levelOf(2.0, 60))
        assertEquals(60, levelOf(1e12, 60))
    }

    @Test
    fun `특성 자리는 1 15 30에 열리고 24시간 뒤 자동으로 고른다`() {
        val state = firstRun().atLevel(15)
        val slot = state.hero(Tool.Claude).traits[1]

        assertEquals(2, state.hero(Tool.Claude).traits.size)
        assertNull(slot.chosen)
        assertEquals(3, slot.candidates.distinct().size)
        assertTrue(state.hero(Tool.Claude).traits[0].chosen !in slot.candidates)
        val auto = state.collect(slot.openedAt + 24 * HOUR).hero(Tool.Claude).traits[1]
        assertEquals(slot.candidates.first(), auto.chosen)
        assertEquals(
            3,
            state
                .atLevel(30)
                .hero(Tool.Claude)
                .traits.size,
        )
    }

    @Test
    fun `고른 특성과 전직은 한 번만 무료로 바꾼다`() {
        val state = firstRun().atLevel(15)
        val slot = state.hero(Tool.Claude).traits[1]
        val changed =
            state
                .on(
                    ChooseTrait(Tool.Claude, 1, slot.candidates[0]),
                ).on(ChooseTrait(Tool.Claude, 1, slot.candidates[1]))

        assertEquals(slot.candidates[1], changed.hero(Tool.Claude).traits[1].chosen)
        assertEquals(changed, changed.on(ChooseTrait(Tool.Claude, 1, slot.candidates[2])))
        val path = state.on(ChoosePath(Tool.Claude, 1)).on(ChoosePath(Tool.Claude, 0))
        assertEquals(
            0,
            path
                .hero(Tool.Claude)
                .paths
                .getValue("swordsman")
                .chosen,
        )
        assertEquals(path, path.on(ChoosePath(Tool.Claude, 1)))
        val auto = state.collect(state.collectedAt + 24 * HOUR)
        assertEquals(
            0,
            auto
                .hero(Tool.Claude)
                .paths
                .getValue("swordsman")
                .chosen,
        )
    }

    @Test
    fun `별조각 30개로 후보를 다시 뽑는다`() {
        val state = firstRun().atLevel(15)

        assertEquals(state, state.on(RerollTraits(Tool.Claude, 1)))
        val rich = state.copy(shards = 30).on(RerollTraits(Tool.Claude, 1))
        assertEquals(0, rich.shards)
        assertNotEquals(state.hero(Tool.Claude).traits[1].candidates, rich.hero(Tool.Claude).traits[1].candidates)
    }

    @Test
    fun `직업은 하루 한 번 바꾸고 레벨과 고른 전직을 잃지 않는다`() {
        val state = firstRun().atLevel(15).on(ChoosePath(Tool.Claude, 1))
        val archer = state.on(ChangeJob(Tool.Claude, "archer", TODAY, state.collectedAt))

        assertEquals("archer", archer.hero(Tool.Claude).job)
        assertEquals(state.hero(Tool.Claude).xp, archer.hero(Tool.Claude).xp)
        assertNotNull(archer.hero(Tool.Claude).paths["archer"])
        assertEquals(archer, archer.on(ChangeJob(Tool.Claude, "bard", TODAY, state.collectedAt)))
        val back = archer.on(ChangeJob(Tool.Claude, "swordsman", TODAY + 1, state.collectedAt))
        assertEquals(
            1,
            back
                .hero(Tool.Claude)
                .paths
                .getValue("swordsman")
                .chosen,
        )
    }

    @Test
    fun `모습은 언제든 바꾸고 동료 자리는 5와 15스테이지에 열린다`() {
        val state = firstRun().hunt(24).settle(Tool.Claude to mapOf(TODAY to 8_000_000L))
        val other = state.pets.keys.first { it != state.hero(Tool.Claude).mainPet }

        assertEquals(Gender.Male, state.on(SetAppearance(Tool.Claude, Gender.Male, 1)).hero(Tool.Claude).gender)
        assertEquals(state, state.on(SetCompanion(0, other)))
        val open = state.copy(stage = 5).on(SetCompanion(0, other))
        assertEquals(listOf(other), companionsOf(open).map { it.species })
        assertEquals(open, open.on(SetCompanion(1, other)))
        assertEquals(open, open.on(SetCompanion(0, state.hero(Tool.Claude).mainPet)))
    }

    @Test
    fun `리셋 꾸러미는 도구와 창과 리셋 시각마다 한 번만 준다`() {
        val at = NOW + 2 * HOUR
        val session = WindowEnded(Tool.Claude, LimitWindow.Session, at, TODAY, at)
        val once = firstRun().on(session)
        val hourly = 60 * 1.045

        assertEquals(2 * hourly, once.gold, 1e-6)
        assertEquals(once, once.on(session))
        assertEquals(once, once.on(session.copy(resetsAt = at + 5 * MINUTE, now = at + HOUR)))
        assertEquals(4 * hourly, once.on(session.copy(resetsAt = at + 6 * MINUTE, now = at + HOUR)).gold, 1e-6)
        assertEquals(firstRun(), firstRun().on(session.copy(now = at - 1)))
        assertEquals(firstRun(), firstRun().on(session.copy(resetsAt = NOW - 1)))
        val weekly = once.on(WindowEnded(Tool.Claude, LimitWindow.Weekly, at, TODAY, at))
        val second = weekly.on(WindowEnded(Tool.Codex, LimitWindow.Weekly, at, TODAY, at))
        assertEquals(listOf(100, 3), listOf(weekly.shards, weekly.tickets))
        assertEquals(listOf(100, 6), listOf(second.shards, second.tickets))
        assertEquals(26 * hourly, second.gold, 1e-6)
    }
}
