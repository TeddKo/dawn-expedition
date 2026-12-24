package dawn.core.expedition

import dawn.core.battle.parseBattleContent
import dawn.core.game.CreateHero
import dawn.core.game.FirstRun
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.Settle
import dawn.core.game.ToolUsage
import dawn.core.game.eggCandidates
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.game.parseGameContent
import dawn.core.game.reduce
import dawn.core.game.traitCandidates
import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import dawn.core.world.parseWorldContent
import java.io.File

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE
internal const val TODAY = 20_000L
internal const val NOW = TODAY * 24 * 60 * MINUTE

private fun asset(path: String) = File("../assets/$path").readText()

internal val expedition by lazy {
    ExpeditionContent(
        game =
            parseGameContent(
                asset("monsters/monsters.json"),
                asset("keepers/keepers.json"),
                asset("economy/economy.json"),
                asset("beasts/beasts.json"),
                asset("bosses/bosses.json"),
            ),
        battle =
            parseBattleContent(
                asset("keepers/keepers.json"),
                asset("monsters/monsters.json"),
                asset("beasts/beasts.json"),
                asset("bosses/bosses.json"),
                asset("bosses/phases.json"),
                asset("world/boss_skills.json"),
            ),
        world = parseWorldContent(asset("world/lands.json"), asset("world/parts.json")),
    )
}

internal fun install(
    seed: Long,
    tools: List<Tool>,
): GameState {
    val content = expedition.game
    val job = content.jobs[(seed % content.jobs.size).toInt()]
    var state =
        reduce(
            GameState(),
            FirstRun(
                tool = tools.first(),
                seed = seed,
                name = "새벽",
                gender = Gender.Undisclosed,
                look = 0,
                job = job,
                trait = firstTraitCandidates(seed, content).first(),
                egg = firstEggCandidates(seed, tools.first(), content).first(),
                now = NOW,
                day = TODAY,
                usedBefore = emptyMap(),
            ),
            content,
        )
    for (tool in tools.drop(1)) {
        state = reduce(state, Settle(mapOf(tool to ToolUsage(mapOf(TODAY to 0L), 0)), NOW, 0), content)
        val create =
            CreateHero(
                tool = tool,
                name = "둘째",
                gender = Gender.Female,
                look = 1,
                job = content.jobs[((seed + tool.ordinal) % content.jobs.size).toInt()],
                trait = traitCandidates(state, tool, 0, content).first(),
                egg = eggCandidates(state, tool, content).first(),
                now = NOW,
            )
        state = reduce(state, create, content)
    }
    return state
}

/** 하루 [daily] 토큰을 낮의 몇 구간에 나눠 쓴 기록. */
internal fun randomUsage(
    seed: Long,
    days: Int,
    daily: Long,
    tools: List<Tool>,
): Usage {
    val random = WorldRandom(seed, "usage")
    val spent =
        (0 until days).flatMap { day ->
            tools.flatMap { tool ->
                val start = NOW + (day * 24 + 9 + random.below(6)) * 60 * MINUTE
                List(12) { i -> Spent(tool, start + i * (3 + random.below(9)) * MINUTE, daily / 12 / tools.size) }
            }
        }
    return Usage(spent)
}

/** 앱이 켜져 있던 것처럼 12시간을 넘지 않게 나눠 [until]까지 진행. */
internal fun live(
    state: GameState,
    usage: Usage,
    until: Long,
): GameState {
    var next = state
    var time = if (state.march.at == 0L) state.collectedAt else state.march.at
    while (time < until) {
        time = minOf(until, time + 12 * HOUR)
        next = advance(next, usage, time, expedition)
    }
    return next
}
