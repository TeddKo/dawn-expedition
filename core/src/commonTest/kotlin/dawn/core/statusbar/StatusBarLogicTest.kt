package dawn.core.statusbar

import dawn.core.statusbar.Activity.BossFight
import dawn.core.statusbar.Activity.Growth
import dawn.core.statusbar.Activity.Hunting
import dawn.core.statusbar.Activity.Onslaught
import dawn.core.statusbar.Activity.Patrol
import dawn.core.statusbar.Activity.Resting
import dawn.core.statusbar.Activity.Retired
import dawn.core.statusbar.Activity.Upkeep
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MIN = 60_000L
private const val NOW = 1_000 * MIN
private const val USUAL = 1_000L

class StatusBarLogicTest {
    private fun input(
        tokens: Long = USUAL,
        quiet: Long? = 0,
        boss: Boolean = false,
        growth: Long? = null,
        now: Long = NOW,
        retired: Boolean = false,
    ) = ActivityInput(tokens, USUAL, quiet?.let { now - it }, boss, growth, now, retired)

    private fun at(input: ActivityInput) = activityOf(input, null).activity

    @Test
    fun `평소 속도는 10분 구간의 중앙값이고 30개 전에는 200만이다`() {
        assertEquals(2_000_000, usualPace(List(29) { 5L }))
        assertEquals(15, usualPace((1L..30L).shuffled(kotlin.random.Random(1))))
        assertEquals(16, usualPace((1L..31L).toList()))
    }

    @Test
    fun `최근 10분의 토큰으로 맹공 사냥 순찰을 가른다`() {
        assertEquals(Onslaught, at(input(tokens = 2 * USUAL)))
        assertEquals(Hunting, at(input(tokens = 2 * USUAL - 1)))
        assertEquals(Hunting, at(input(tokens = USUAL / 2)))
        assertEquals(Patrol, at(input(tokens = USUAL / 2 - 1)))
        assertEquals(Patrol, at(input(tokens = 0)))
    }

    @Test
    fun `마지막 사용 시각으로 정비와 휴식을 가른다`() {
        assertEquals(Hunting, at(input(quiet = 10 * MIN)))
        assertEquals(Upkeep, at(input(quiet = 10 * MIN + 1)))
        assertEquals(Upkeep, at(input(quiet = 30 * MIN)))
        assertEquals(Resting, at(input(quiet = 30 * MIN + 1)))
        assertEquals(Resting, at(input(quiet = null)))
    }

    @Test
    fun `맹공 사냥 순찰 사이는 2분이 지나야 바뀐다`() {
        val hunting = ActivityState(Hunting, NOW)
        val later = input(tokens = 2 * USUAL, now = NOW + 2 * MIN - 1)
        assertEquals(hunting, activityOf(later, hunting))
        assertEquals(
            ActivityState(Onslaught, NOW + 2 * MIN),
            activityOf(input(tokens = 2 * USUAL, now = NOW + 2 * MIN), hunting),
        )
        assertEquals(hunting, activityOf(input(now = NOW + 5 * MIN), hunting))
    }

    @Test
    fun `보스전 성장 정비 휴식으로는 바로 바뀐다`() {
        val hunting = ActivityState(Hunting, NOW)
        assertEquals(BossFight, activityOf(input(boss = true, growth = NOW), hunting).activity)
        assertEquals(Growth, activityOf(input(growth = NOW), hunting).activity)
        assertEquals(Upkeep, activityOf(input(quiet = 11 * MIN), hunting).activity)
        assertEquals(Resting, activityOf(input(quiet = 31 * MIN), hunting).activity)
        assertEquals(Patrol, activityOf(input(tokens = 0), ActivityState(Upkeep, NOW)).activity)
    }

    @Test
    fun `성장은 10초 뒤에 끝난다`() {
        val growth = ActivityState(Growth, NOW)
        assertEquals(growth, activityOf(input(growth = NOW, now = NOW + 9_999), growth))
        assertEquals(Hunting, activityOf(input(growth = NOW, now = NOW + 10_000), growth).activity)
    }

    @Test
    fun `리타이어는 보스전과 성장 다음이고 토큰 활동보다 앞이다`() {
        assertEquals(Retired, at(input(tokens = 2 * USUAL, retired = true)))
        assertEquals(Retired, at(input(quiet = null, retired = true)))
        assertEquals(BossFight, at(input(boss = true, retired = true)))
        assertEquals(Growth, at(input(growth = NOW, retired = true)))
        assertEquals(Retired, activityOf(input(retired = true), ActivityState(Hunting, NOW)).activity)
    }

    @Test
    fun `시계가 뒤로 가도 멈추지 않는다`() {
        assertEquals(Hunting, at(input(quiet = -5 * MIN)))
        assertEquals(Hunting, at(input(growth = NOW + MIN)))
        val future = ActivityState(Onslaught, NOW + 60 * MIN)
        assertEquals(ActivityState(Hunting, NOW), activityOf(input(), future))
    }
}
