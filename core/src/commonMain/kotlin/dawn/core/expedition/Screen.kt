package dawn.core.expedition

import dawn.core.battle.DefeatCode
import dawn.core.game.Fighter
import dawn.core.game.GameState
import dawn.core.game.Note
import dawn.core.game.Replay
import dawn.core.game.fighters

/**
 * 화면에 보일 원정의 지금.
 *
 * [difficulty]는 0~3, [land]는 0~5, [step]은 지역 안의 1~20. [bossWaiting]은 지역 보스 앞.
 */
data class Screen(
    val difficulty: Int,
    val land: Int,
    val step: Int,
    val stage: Int,
    val fighters: List<Fighter>,
    val bossWaiting: Boolean,
    val replay: Replay?,
    val defeat: DefeatCode?,
    val notes: List<Note>,
)

/** [advance]한 상태의 화면 값. [since] 뒤의 일만 [Screen.notes]에 담음. */
fun screen(
    state: GameState,
    usage: Usage,
    now: Long,
    since: Long,
    content: ExpeditionContent,
): Screen {
    val rule = content.game.economy.stages
    val local = (state.stage - 1) % rule.perDifficulty
    val run = Run(state, usage, now, content)
    run.look(now)
    return Screen(
        difficulty = (state.stage - 1) / rule.perDifficulty,
        land = local / rule.region,
        step = local % rule.region + 1,
        stage = state.stage,
        fighters = fighters(state, run.recent, run.retired),
        bossWaiting = state.stage % rule.region == 0 && state.stage !in state.cleared,
        replay = state.march.replay,
        defeat = state.march.defeat?.code,
        notes = state.march.notes.filter { it.at > since },
    )
}
