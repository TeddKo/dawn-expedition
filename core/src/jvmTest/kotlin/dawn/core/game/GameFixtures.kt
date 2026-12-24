package dawn.core.game

import dawn.core.usage.Tool
import java.io.File

internal val content =
    parseGameContent(
        File("../assets/monsters/monsters.json").readText(),
        File("../assets/keepers/keepers.json").readText(),
        File("../assets/economy/economy.json").readText(),
        File("../assets/beasts/beasts.json").readText(),
        File("../assets/bosses/bosses.json").readText(),
    )

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE
internal const val DAY_MILLIS = 24 * HOUR
internal const val TODAY = 20_000L
internal const val NOW = TODAY * DAY_MILLIS

internal fun GameState.on(command: GameCommand) = reduce(this, command, content)

internal fun firstRun(
    seed: Long = 1,
    tool: Tool = Tool.Claude,
    usedBefore: Map<Tool, Long> = emptyMap(),
) = GameState().on(
    FirstRun(
        tool = tool,
        seed = seed,
        name = "새벽",
        gender = Gender.Undisclosed,
        look = 0,
        job = "swordsman",
        trait = firstTraitCandidates(seed, content).first(),
        egg = firstEggCandidates(seed, tool, content).first(),
        now = NOW,
        day = TODAY,
        usedBefore = usedBefore,
    ),
)

internal fun GameState.collect(
    now: Long,
    speedPercent: Int = 100,
) = on(Collect(listOf(HuntPeriod(collectedAt, now, speedPercent, leader)), now, 0))

internal fun GameState.settle(
    vararg tokens: Pair<Tool, Map<Long, Long>>,
    now: Long = NOW + HOUR,
    zoneOffset: Long = 0,
) = on(Settle(tokens.toMap().mapValues { ToolUsage(it.value, beforeInstall = 0) }, now, zoneOffset))

internal fun GameState.createHero(tool: Tool) =
    on(
        CreateHero(
            tool = tool,
            name = "둘째",
            gender = Gender.Female,
            look = 1,
            job = "archer",
            trait = traitCandidates(this, tool, 0, content).first(),
            egg = eggCandidates(this, tool, content).first(),
            now = NOW + HOUR,
        ),
    )

internal fun twoHeroes(seed: Long = 1) = firstRun(seed).settle(Tool.Codex to mapOf(TODAY to 0L)).createHero(Tool.Codex)

internal fun GameState.hero(tool: Tool) = heroes.getValue(tool)

internal fun GameState.totalTokens() = heroes.values.sumOf { it.tokens.values.sum() }
