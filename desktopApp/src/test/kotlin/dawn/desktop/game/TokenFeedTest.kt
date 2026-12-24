package dawn.desktop.game

import dawn.core.expedition.Rest
import dawn.core.game.FirstRun
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.decodeSave
import dawn.core.game.encodeSave
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.settings.AppSettings
import dawn.desktop.usage.TokenEvent
import dawn.desktop.usage.UsageSnapshot
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
private const val INSTALL = 20_000 * DAY + 9 * HOUR + 3 * MINUTE

class TokenFeedTest {
    private val assets = loadGameAssets()
    private val content = assets.content

    private fun event(
        at: Long,
        tokens: Long = 2_000_000,
        tool: Tool = Tool.Claude,
        cached: Long = 0,
    ) = TokenEvent("$tool:$at:$tokens", tool, "m", at, tokens, cached)

    private fun usage(
        events: List<TokenEvent>,
        now: Long,
        limits: List<LimitReading> = emptyList(),
    ): UsageSnapshot {
        val seen = events.filter { it.at < now }
        return UsageSnapshot(
            limits,
            emptyMap(),
            emptyList(),
            0,
            seen.groupBy { it.tool }.mapValues { (_, own) -> own.maxOf { it.at } },
            emptyMap(),
            emptySet(),
            events = seen,
        )
    }

    private fun begin(
        events: List<TokenEvent> = emptyList(),
        now: Long = INSTALL,
        zone: Long = 0,
        limits: List<LimitReading> = emptyList(),
    ): GameState {
        val scope = GameScope(assets, GameState(seed = 5))
        val feed = feedOf(usage(events, now, limits), emptySet(), now, zone)
        scope.send(
            FirstRun(
                Tool.Claude,
                5,
                "Ari",
                Gender.Female,
                0,
                content.jobs.first(),
                firstTraitCandidates(5, content).first(),
                firstEggCandidates(5, Tool.Claude, content).first(),
                now,
                (now + zone) / DAY,
                usedBefore(feed, now, zone),
            ),
        )
        return scope.state
    }

    private fun GameState.fed(
        events: List<TokenEvent>,
        now: Long,
        zone: Long = 0,
        limits: List<LimitReading> = emptyList(),
        settings: AppSettings = AppSettings(),
        memory: FeedMemory = FeedMemory(null),
    ): GameState {
        val scope = GameScope(assets, this)
        scope.control(settings, now)
        scope.play(feedOf(usage(events, now, limits), settings.disabledTools, now, zone, memory).usage, now)
        return scope.state
    }

    private val GameState.light get() = heroes.getValue(Tool.Claude).starlight

    @Test
    fun `성장 토큰은 캐시 읽기를 십분의 일로 센다`() {
        assertEquals(1_100, growthTokens(event(0, tokens = 2_000, cached = 1_000)))
    }

    @Test
    fun `설치 전 사용량은 성장에 들어가지 않는다`() {
        val before = listOf(event(INSTALL - 2 * DAY), event(INSTALL - HOUR))
        val state = begin(before).fed(before, INSTALL + 3 * HOUR)
        assertEquals(0, state.light)
        val after = before + event(INSTALL + HOUR)
        assertEquals(100, begin(before).fed(after, INSTALL + 3 * HOUR).light)
    }

    @Test
    fun `같은 사용량을 어떻게 나눠 받아도 상태가 같다`() {
        val random = Random(1)
        val events =
            (1..300).map {
                val tool = if (random.nextInt(4) == 0) Tool.Codex else Tool.Claude
                event(INSTALL - HOUR + random.nextLong(30 * HOUR), random.nextLong(1, 3_000_000), tool)
            }
        val end = INSTALL + 30 * HOUR
        val whole = generateSequence(INSTALL + 11 * HOUR) { it + 11 * HOUR }.takeWhile { it < end } + end
        val expected = whole.fold(begin(events)) { state, now -> state.fed(events, now) }
        repeat(5) {
            var state = begin(events)
            var now = INSTALL
            while (now < end) {
                now = minOf(end, now + random.nextLong(1, 3 * HOUR))
                state = state.fed(events, now)
                if (random.nextBoolean()) state = checkNotNull(decodeSave(encodeSave(state)))
            }
            assertEquals(expected, state)
        }
        assertTrue(expected.light > 0 && expected.gold > 0)
    }

    @Test
    fun `꺼져 있던 동안의 사용량은 다음에 모두 정산하고 골드는 상한까지만 준다`() {
        val events = listOf(event(INSTALL + DAY), event(INSTALL + 2 * DAY))
        // 한도 정보가 있는 도구로 두어 주간 꾸러미 골드를 뺌.
        val limits = listOf(LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly), 1.0, INSTALL + 30 * DAY, INSTALL))
        val state = begin().fed(events, INSTALL + 3 * DAY, limits = limits)
        assertEquals(200, state.light)
        val half = begin().fed(events, INSTALL + 12 * HOUR, limits = limits)
        assertTrue(state.gold <= half.gold * 1.2, "${state.gold} ${half.gold}")
    }

    @Test
    fun `한도를 다 쓴 도구만 있으면 리셋까지 원정이 멈춘다`() {
        val full = LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 100.0, INSTALL + 5 * HOUR, INSTALL, INSTALL)
        val state = begin()
        val resting = state.fed(emptyList(), INSTALL + 4 * HOUR, limits = listOf(full))
        assertEquals(state.gold, resting.gold)
        assertTrue(state.fed(emptyList(), INSTALL + 4 * HOUR).gold > state.gold)
    }

    @Test
    fun `한도 정보가 없는 도구는 사용한 주가 끝나면 주간 꾸러미를 받는다`() {
        val events = listOf(event(INSTALL + HOUR, tool = Tool.Kimi))
        val state = begin().fed(events, INSTALL + 2 * HOUR).fed(events, INSTALL + 8 * DAY)
        assertEquals(listOf(Tool.Kimi to LimitWindow.Weekly), state.bundles.map { it.tool to it.window })
    }

    @Test
    fun `주간 창을 알던 도구는 한도 정보가 없어져도 그 기간을 다시 받지 않는다`() {
        val events = (0 until 40 * 24).map { event(INSTALL + it * HOUR + 1, tokens = 300_000) }
        val first = INSTALL + 3 * DAY

        fun limits(now: Long): List<LimitReading> {
            val end = first + ((now - first).floorDiv(7 * DAY) + 1) * 7 * DAY
            return listOf(LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly), 40.0, end, now))
        }
        for (days in listOf(30, 12, 8)) {
            val memory = FeedMemory(null)
            var state = begin()
            var now = INSTALL
            while (now < INSTALL + days * DAY) {
                now += 6 * HOUR
                state = state.fed(events, now, limits = limits(now), memory = memory)
            }
            val lost = state.fed(events, now + HOUR, memory = memory)
            assertEquals(state.bundles, lost.bundles, "$days")
            var later = lost
            repeat(20 * 4) {
                now += 6 * HOUR
                later = later.fed(events, now, memory = memory)
            }
            val ends = later.bundles.map { it.resetsAt }.sorted()
            assertTrue(ends.zipWithNext().all { (a, b) -> b - a >= 6 * DAY }, "$days $ends")
        }
    }

    @Test
    fun `같은 기록을 두 번 받아도 한 번만 센다`() {
        val one = event(INSTALL + HOUR)
        assertEquals(100, begin().fed(listOf(one, one), INSTALL + 3 * HOUR).light)
    }

    @Test
    fun `앱이 꺼진 동안 끝난 창은 다시 켜도 꾸러미를 받고 한 번만이다`() {
        val file = Files.createTempDirectory("feed").resolve("feed.json")
        val window = LimitReading(LimitId(Tool.Codex, LimitWindow.Weekly), 10.0, INSTALL + 5 * HOUR, INSTALL)
        val state = begin().fed(emptyList(), INSTALL + HOUR, limits = listOf(window), memory = FeedMemory(file))
        val next = window.copy(resetsAt = INSTALL + 8 * DAY, readAt = INSTALL + 9 * HOUR)
        val later = state.fed(emptyList(), INSTALL + 10 * HOUR, limits = listOf(next), memory = FeedMemory(file))
        val again = later.fed(emptyList(), INSTALL + 11 * HOUR, limits = listOf(next), memory = FeedMemory(file))
        assertEquals(1, again.bundles.size)
        assertEquals(100, again.shards)
    }

    @Test
    fun `새 한도 값이 와도 앞의 리타이어 구간은 남는다`() {
        val file = Files.createTempDirectory("feed").resolve("feed.json")
        val full = LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 100.0, INSTALL + 5 * HOUR, INSTALL, INSTALL)
        feedOf(usage(emptyList(), INSTALL + MINUTE, listOf(full)), emptySet(), INSTALL + MINUTE, 0, FeedMemory(file))
        val fresh = full.copy(usedPercent = 3.0, resetsAt = INSTALL + 10 * HOUR, readAt = INSTALL + 6 * HOUR)
        val later =
            feedOf(
                usage(emptyList(), INSTALL + 6 * HOUR, listOf(fresh)),
                emptySet(),
                INSTALL + 6 * HOUR,
                0,
                FeedMemory(file),
            )
        assertEquals(listOf(Rest(Tool.Claude, INSTALL, INSTALL + 5 * HOUR)), later.usage.rests)
    }

    @Test
    fun `설정의 원정대장과 출전이 게임에 반영된다`() {
        val settings = AppSettings(leaderTool = Tool.Claude, presence = mapOf(Tool.Claude to Presence.Always))
        val state = begin().fed(emptyList(), INSTALL + HOUR, settings = settings)
        assertEquals(Tool.Claude, state.pinned)
        assertEquals(dawn.core.game.FightMode.Always, state.modes[Tool.Claude])
    }
}
