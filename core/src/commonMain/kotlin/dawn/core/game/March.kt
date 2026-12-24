package dawn.core.game

import dawn.core.battle.BattleResult
import dawn.core.battle.DefeatReason
import dawn.core.battle.Encounter
import dawn.core.battle.Vitals
import dawn.core.battle.fight
import kotlinx.serialization.Serializable

/** 원정이 막힌 곳의 종류. */
@Serializable
enum class Front { Stage, Boss, Throne, Tower, Labyrinth, Dungeon, Abyss, Land }

/** 알릴 만한 일의 종류. */
@Serializable
enum class NoteKind { Stage, Boss, Defeat, Difficulty, Tower, Labyrinth, Abyss, Land }

/** 알릴 만한 일 하나. [value]는 스테이지, 층, 횟수처럼 종류에 따른 수. */
@Serializable
data class Note(
    val at: Long,
    val kind: NoteKind,
    val value: Long,
)

/** 다시 볼 수 있는 마지막 전투. 같은 편성과 [seed]라 결과가 같음. */
@Serializable
data class Replay(
    val at: Long,
    val front: Front,
    val value: Int,
    val seed: Long,
    val encounter: Encounter,
) {
    /** 기록까지 다시 계산한 결과. [watch]는 틱마다의 상태. */
    fun fight(watch: ((Int, List<Vitals>) -> Unit)? = null): BattleResult =
        fight(encounter.allies, encounter.enemies, seed, encounter.rules, watch)
}

/**
 * 원정의 진행.
 *
 * [at]까지 계산함. [units]는 한 판에 못 미친 진행, [lost]는 진 곳마다 그때의 팀 세기,
 * [pending]은 아직 수령하지 않은 구간.
 */
@Serializable
data class March(
    /** 지금까지 원정에서 번 골드의 합. 쓴 골드는 빼지 않음. */
    val earned: Double = 0.0,
    val at: Long = 0,
    val units: Int = 0,
    val lost: Map<Front, Long> = emptyMap(),
    /** 지역 보스에게 도전하지 않고 미룬 때의 어림한 승률(백분율). 싸웠으면 null. */
    val declined: Int? = null,
    val pending: List<HuntPeriod> = emptyList(),
    val replay: Replay? = null,
    val defeat: DefeatReason? = null,
    val notes: List<Note> = emptyList(),
)
