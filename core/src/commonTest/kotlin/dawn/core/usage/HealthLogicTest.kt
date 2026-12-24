package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HealthLogicTest {
    private val now = 1_000_000L

    private fun reading(
        used: Double,
        window: LimitWindow = LimitWindow.Session,
        tool: Tool = Tool.Claude,
        model: String? = null,
        resetsAt: Long? = now + 1,
    ) = LimitReading(LimitId(tool, window, model), used, resetsAt, readAt = 5)

    private fun health(
        choice: LimitChoice,
        vararg readings: LimitReading,
        tool: Tool = Tool.Claude,
    ) = healthOf(choice, tool, readings.toList(), Thresholds(), now)

    @Test
    fun `창 길이로 한도 종류를 가른다`() {
        assertEquals(LimitWindow.Session, windowOf(300))
        assertEquals(LimitWindow.Weekly, windowOf(10_080))
        assertNull(windowOf(60))
    }

    @Test
    fun `남은 비율은 올림하고 0에서 100 사이다`() {
        assertEquals(58, leftPercent(reading(42.4), now))
        assertEquals(0, leftPercent(reading(120.0), now))
        assertEquals(100, leftPercent(reading(-3.0), now))
        assertEquals(1, leftPercent(reading(99.6), now))
        assertEquals(71, leftPercent(reading(0.29 * 100), now))
    }

    @Test
    fun `리셋 시각이 지나면 가득 찬다`() {
        assertEquals(100, leftPercent(reading(90.0, resetsAt = now), now))
        val health = health(LimitChoice(LimitWindow.Session), reading(90.0, resetsAt = now - 1))
        assertEquals(100, health?.leftPercent)
        assertNull(health?.resetsAt)
    }

    @Test
    fun `남은 비율로 단계를 정한다`() {
        val levels =
            listOf(69.0, 70.0, 90.0, 100.0).map {
                health(LimitChoice(LimitWindow.Session), reading(it))?.level
            }
        assertEquals(listOf(HealthLevel.Healthy, HealthLevel.Tired, HealthLevel.Critical, HealthLevel.Down), levels)
    }

    @Test
    fun `보여줄 도구의 한도를 따른다`() {
        val claude = reading(10.0)
        val codex = reading(20.0, tool = Tool.Codex)
        val choice = LimitChoice(window = LimitWindow.Session)
        assertEquals(Tool.Codex, health(choice, claude, codex, tool = Tool.Codex)?.id?.tool)
        assertNull(health(choice, claude, tool = Tool.Codex))
    }

    @Test
    fun `고른 창이 없으면 같은 도구의 모델 구분 없는 다른 창을 쓴다`() {
        val choice = LimitChoice(LimitWindow.Session)
        val spark = reading(10.0, LimitWindow.Weekly, Tool.Codex, model = "spark")
        val weekly = reading(20.0, LimitWindow.Weekly, Tool.Codex)
        assertEquals(weekly.id, health(choice, spark, weekly, tool = Tool.Codex)?.id)
        assertNull(health(choice, spark, reading(1.0), tool = Tool.Codex))
    }

    @Test
    fun `고른 모델 한도가 없으면 같은 창을 먼저 쓴다`() {
        val choice = LimitChoice(LimitWindow.Weekly, model = "spark")
        val session = reading(10.0, tool = Tool.Codex)
        val weekly = reading(20.0, LimitWindow.Weekly, Tool.Codex)
        val spark = reading(30.0, LimitWindow.Weekly, Tool.Codex, model = "spark")
        assertEquals(spark.id, health(choice, session, weekly, spark, tool = Tool.Codex)?.id)
        assertEquals(weekly.id, health(choice, session, weekly, tool = Tool.Codex)?.id)
    }
}
