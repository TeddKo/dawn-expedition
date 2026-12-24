package dawn.core.game

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue

private const val DAYS = 30
private const val STEP = 10
private const val SAVE_LIMIT = 1_000_000

// 느린 CI 기계에서도 흔들리지 않는 넉넉한 한도. 잰 값은 출력.
private const val MILLIS_LIMIT = 50.0

private class Run(
    var state: GameState,
) {
    var spent = 0.0
    var reduces = 0

    fun send(command: GameCommand) {
        val (next, time) = measureTimedValue { state.on(command) }
        state = next
        spent += time.inWholeMicroseconds / 1000.0
        reduces++
    }
}

private fun simulate(
    dailyTokens: Long,
    stageAt: (Long) -> Int,
): Run {
    val run = Run(twoHeroes())
    var tokens = 0L
    for (step in 1..DAYS * 24 * 60 / STEP) {
        val minute = step * STEP
        val now = NOW + HOUR + minute * MINUTE
        val day = (now / DAY_MILLIS)
        if (minute % (24 * 60) == 0) tokens = 0
        tokens += dailyTokens / (24 * 60 / STEP)
        run.send(Settle(mapOf(Tool.Claude to ToolUsage(mapOf(day to tokens), 0)), now, 0))
        run.send(Activity(now, mapOf(Tool.Claude to 1L), emptySet()))
        val stage = stageAt(minute / 60L)
        run.send(Collect(listOf(HuntPeriod(run.state.collectedAt, now, 100, run.state.leader, stage)), now, 0))
        run.send(Tidy(now))
        run.send(AutoSpend)
        if (step % 6 == 0) content(run, now)
        val state = run.state
        assertTrue(state.gold >= -1e-6 && state.gold.isFinite(), "gold ${state.gold}")
        assertTrue(listOf(state.shards, state.stones, state.tickets, state.keys, state.labyrinths).all { it >= 0 })
        assertTrue(state.items.values.all { it >= 0 } && state.materials.values.all { it >= -1e-6 })
        assertTrue(state.accessories.values.all { it >= 0 } && state.books >= -1e-6)
        assertTrue(state.purses.values.all { it >= -1e-6 && it.isFinite() })
    }
    return run
}

private fun content(
    run: Run,
    now: Long,
) {
    val cleared = run.state.cleared
    (10..run.state.stage step 5).firstOrNull { it !in cleared }?.let { run.send(StageResult(it, true, now)) }
    run.send(ThroneResult(run.state.gates + 1, true))
    run.send(TowerCleared(run.state.tower + 1))
    run.send(DungeonResult(Dungeon.entries[run.state.dungeonRuns % 3], true))
    run.send(LabyrinthFinished(true, now))
    run.send(WindowEnded(Tool.Claude, LimitWindow.Session, now, now / DAY_MILLIS, now))
}

class LongRunTest {
    @Test
    fun `30일을 돌려도 재화가 음수가 되지 않고 저장은 작고 빠르다`() {
        for (tokens in listOf(200_000L, 2_000_000L, 10_000_000L, 50_000_000L, 200_000_000L)) {
            val run = simulate(tokens) { hour -> minOf(480, 1 + hour.toInt()) }
            val size = encodeSave(run.state).encodeToByteArray().size
            val average = run.spent / run.reduces

            assertTrue(run.state.stage == 480, "stage ${run.state.stage}")
            assertTrue(run.state.cleared.containsAll((20..480 step 20).toList()) && run.state.thrones >= 3)
            assertTrue(run.state.tower > 0 && run.state.relics > 0 && run.state.runes.isNotEmpty())
            assertTrue(size < SAVE_LIMIT, "size $size")
            assertTrue(average < MILLIS_LIMIT, "average $average ms")
            println("tokens=$tokens size=$size average=$average ms")
        }
    }
}
