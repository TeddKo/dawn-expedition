package dawn.core.expedition

import dawn.core.battle.BattleContent
import dawn.core.game.GameContent
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.core.world.WorldContent

/** 원정이 읽는 콘텐츠. */
data class ExpeditionContent(
    val game: GameContent,
    val battle: BattleContent,
    val world: WorldContent,
)

/** [at]에 [tool]이 쓴 성장 토큰. */
data class Spent(
    val tool: Tool,
    val at: Long,
    val tokens: Long,
)

/** [tool]이 리타이어한 구간. 끝을 모르면 [until]은 [Long.MAX_VALUE]. */
data class Rest(
    val tool: Tool,
    val from: Long,
    val until: Long,
)

/** 사용한 적이 있는 한도 창의 끝. 한도 정보 없이 달력의 주로 잡은 창은 [estimated]. */
data class EndedWindow(
    val tool: Tool,
    val window: LimitWindow,
    val resetsAt: Long,
    val estimated: Boolean = false,
)

/**
 * 기록에서 읽은 사용량.
 *
 * [spent]는 정산할 날의 처음부터 모두 담아야 함. 같은 기록을 다시 보내도 한 번만 정산.
 */
data class Usage(
    val spent: List<Spent>,
    val rests: List<Rest> = emptyList(),
    val ended: List<EndedWindow> = emptyList(),
    val zoneOffset: Long = 0,
)
