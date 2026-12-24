package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

private fun period(
    from: Long,
    to: Long,
    speed: Int = 100,
    leader: Tool = Tool.Claude,
) = HuntPeriod(NOW + from, NOW + to, speed, leader)

private fun GameState.collect(
    now: Long,
    vararg periods: HuntPeriod,
) = on(Collect(periods.toList(), NOW + now, 0))

class TimeRewardTest {
    private val periods =
        arrayOf(
            period(0, 3 * HOUR),
            period(3 * HOUR, 5 * HOUR, speed = 50, leader = Tool.Codex),
            period(5 * HOUR, 7 * HOUR, speed = 0),
            period(7 * HOUR, 20 * HOUR, leader = Tool.Codex),
        )

    @Test
    fun `리타이어 구간이 끼어도 켠 동안과 꺼진 동안이 같고 12시간은 전체에 한 번만 건다`() {
        val start = twoHeroes()
        val offline = start.collect(20 * HOUR, *periods)
        var online = start
        (1..1200).forEach { online = online.collect(it * MINUTE, *periods) }
        val hours = 3 + 2 * 0.5 + 5

        assertEquals(goldPerHour(start, content) * hours, start.collect(12 * HOUR, *periods).gold, 1e-6)
        assertEquals(offline.gold, start.collect(12 * HOUR, *periods).gold, 1e-6)
        val first = start.collect(12 * HOUR, *periods)
        var minutes = start
        (1..720).forEach { minutes = minutes.collect(it * MINUTE, *periods) }
        assertEquals(first.gold, minutes.gold, 1e-6)
        Tool.entries.filter { it in start.heroes }.forEach {
            assertEquals(first.hero(it).xp, minutes.hero(it).xp, 1e-6)
        }
        assertEquals(offline.hero(Tool.Claude).xp, first.hero(Tool.Claude).xp, 1e-6)
    }

    @Test
    fun `원정대장 경험치는 구간마다 그때 이끈 캐릭터에게 간다`() {
        val start = twoHeroes()
        val after = start.collect(4 * HOUR, period(0, HOUR), period(HOUR, 4 * HOUR, leader = Tool.Codex))
        val hourly = after.hero(Tool.Claude).xp / (1 + 3 * 0.5)

        assertEquals(hourly * (3 + 0.5), after.hero(Tool.Codex).xp, 1e-6)
    }

    @Test
    fun `겹친 구간과 시계가 뒤로 간 수령은 두 번 주지 않는다`() {
        val start = twoHeroes()
        val once = start.collect(2 * HOUR, period(0, 2 * HOUR))

        assertEquals(once.gold, start.collect(2 * HOUR, period(0, 2 * HOUR), period(HOUR, 2 * HOUR)).gold, 1e-6)
        assertEquals(once.gold, once.collect(HOUR, period(0, 2 * HOUR)).gold, 1e-6)
    }
}
