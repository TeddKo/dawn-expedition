package dawn.desktop.game

import dawn.core.usage.Tool
import dawn.desktop.statusbar.reelOf
import dawn.desktop.usage.TokenEvent
import dawn.desktop.usage.UsageSnapshot
import kotlin.test.Test
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.measureTime
import kotlin.time.measureTimedValue

private const val MINUTE = 60_000L
private const val DAY = 24 * 60 * MINUTE
private const val NOW = 20_000 * DAY + 12 * 60 * MINUTE

/** 켜 둔 채 쉬는 동안 1분마다 하는 일의 시간. 한도는 느린 CI에 맞춘 넉넉한 값이고 잰 값을 출력. */
class IdleCostTest {
    @Test
    fun `31일 기록이 있어도 1분의 일은 가볍고 전투 장면은 한 번만 만든다`() {
        val events =
            (0 until 93_000).map {
                TokenEvent("$it", Tool.entries[it % 5], "m", NOW - 31 * DAY + it * (31 * DAY / 93_000), 10_000)
            }
        val snapshot =
            UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet(), events = events)
        val state = partyState(Tool.entries)
        val scope = GameScope(testAssets, state)
        val memory = FeedMemory(null)
        var view: GameView? = null
        var first: GameView? = null

        fun minute(at: Long) {
            val feed = feedOf(snapshot, emptySet(), at, 0, memory, scope.state)
            scope.play(feed.usage, at)
            view = gameViewOf(scope.state, feed.usage, at, testAssets, view)
        }
        minute(NOW)
        val times = (1..30).map { measureTime { minute(NOW + it * MINUTE) } }.sorted()
        first = view
        val same = measureTime { minute(NOW + 30 * MINUTE) }
        val replay = checkNotNull(view?.replay)
        val (reel, build) = measureTimedValue { reelOf(replay) { "kkamu-1" } }
        println(
            "idle minute median=${times[15]} p95=${times[28]} unchanged=$same " +
                "reel build=$build beats=${reel.beats.size}",
        )
        assertSame(first?.reel, view.reel)
        assertTrue(times[15].inWholeMilliseconds < 1_000, "median ${times[15]}")
    }
}
