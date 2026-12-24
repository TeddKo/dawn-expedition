package dawn.desktop.game

import dawn.core.battle.BattleRules
import dawn.core.battle.Encounter
import dawn.core.battle.stageEnemies
import dawn.core.expedition.teamOf
import dawn.core.game.CreateHero
import dawn.core.game.FirstRun
import dawn.core.game.Front
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.Replay
import dawn.core.game.Settle
import dawn.core.game.ToolUsage
import dawn.core.game.eggCandidates
import dawn.core.game.fighters
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.game.traitCandidates
import dawn.core.statusbar.Activity
import dawn.core.usage.Tool
import dawn.desktop.statusbar.ActorLook
import dawn.desktop.statusbar.PartyActor
import dawn.desktop.statusbar.Reel
import dawn.desktop.statusbar.StatusBarPicture

private const val NOW = 20_000L * 24 * 60 * 60_000L

val testAssets by lazy { loadGameAssets() }

/** [tools]의 캐릭터가 있는 원정대. */
fun partyState(
    tools: List<Tool> = listOf(Tool.Claude),
    seed: Long = 5,
): GameState {
    val content = testAssets.content
    val scope = GameScope(testAssets, GameState(seed = seed))
    scope.send(
        FirstRun(
            tools.first(),
            seed,
            "Ari",
            Gender.Female,
            0,
            content.jobs.first(),
            firstTraitCandidates(seed, content).first(),
            firstEggCandidates(seed, tools.first(), content).first(),
            NOW,
            NOW / (24 * 60 * 60_000L),
            emptyMap(),
        ),
    )
    for ((i, tool) in tools.withIndex().drop(1)) {
        scope.send(Settle(mapOf(tool to ToolUsage(mapOf(NOW / (24 * 60 * 60_000L) to 0L), 0)), NOW, 0))
        scope.send(
            CreateHero(
                tool,
                "Bo$i",
                Gender.Male,
                1,
                content.jobs[i % content.jobs.size],
                traitCandidates(scope.state, tool, 0, content).first(),
                eggCandidates(scope.state, tool, content).first(),
                NOW,
            ),
        )
    }
    return scope.state
}

/** 진짜 편성과 [stage]의 적으로 만든 전투 하나. [power]는 아군 체력과 공격의 백분율. */
class Scene(
    val stage: Int,
    val view: GameView,
) {
    val replay get() = checkNotNull(view.replay)
    val reel: Reel get() = checkNotNull(view.reel)

    fun picture(activity: Activity = Activity.Hunting): StatusBarPicture {
        val cast = view.reelCast
        val blank = ActorLook(null, null, false)
        return StatusBarPicture(
            activity = activity,
            frame = 0,
            number = 58,
            dark = false,
            hero = blank,
            pet = blank,
            stage = stage,
            sprites = cast[0].sprite to cast[1].sprite,
            others = cast.drop(2).map { PartyActor(it.sprite, blank) },
            reel = view.reel,
        )
    }
}

fun replayAt(
    stage: Int,
    tools: List<Tool> = listOf(Tool.Claude),
    power: Long = 100,
): Scene {
    val state = partyState(tools)
    val allies =
        teamOf(state, fighters(state, tools.associateWith { 1L }, emptySet()), testAssets.expedition)
            .map { it.scaled(power) }
    val foes = testAssets.expedition.battle.stageEnemies(stage, state.seed, 0)
    val replay = Replay(NOW, Front.Stage, stage, 7, Encounter(allies, foes, BattleRules(), emptyList()))
    val shown = state.copy(stage = stage, march = state.march.copy(replay = replay))
    val view = gameViewOf(shown, dawn.core.expedition.Usage(emptyList()), NOW, testAssets, null)
    return Scene(stage, view)
}
