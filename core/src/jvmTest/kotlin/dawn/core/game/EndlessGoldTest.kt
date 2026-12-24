package dawn.core.game

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 오래 켠 뒤 남는 골드의 쓰임. */
class EndlessGoldTest {
    private val late =
        firstRun()
            .let { run -> run.copy(heroes = run.heroes.mapValues { it.value.copy(xp = 1e9) }) }
            .copy(
                stage = 480,
                thrones = 4,
                training = 2_200,
                facilities = Facility.entries.associateWith { 10 },
            ).let { it.copy(gold = goldPerHour(it, content) * 100) }

    @Test
    fun `결말을 본 뒤 단련이 48시간분을 넘으면 단련 몫은 마을 사업에 들어간다`() {
        val after = late.on(AutoSpend)

        assertEquals(late.training, after.training)
        assertEquals(0.0, after.purses[Sink.Training] ?: 0.0)
        assertTrue(after.projects > late.projects || after.projectPaidHours > late.projectPaidHours)
    }

    @Test
    fun `결말 전에는 단련 몫을 계속 모은다`() {
        val before = late.copy(thrones = 3)

        val after = before.on(AutoSpend)

        assertTrue((after.purses[Sink.Training] ?: 0.0) > 0.0)
    }
}
