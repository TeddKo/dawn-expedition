package dawn.core.battle

import kotlinx.serialization.Serializable

/** 다음 전투로 넘기는 상태. [hp]는 최대 체력의 1/100% 단위이고 0이면 쓰러짐. */
@Serializable
data class Vitals(
    val hp: Int,
    val energy: Int,
)

/**
 * 전투 하나에만 붙는 규칙.
 *
 * [timeLimit]는 틱. [enemyRevive]는 적마다, [petRevive]는 전투에 한 번 환수가 바로 되살아남. [start]의 번호는 아군의 id.
 */
@Serializable
data class BattleRules(
    val timeLimit: Int? = null,
    val allyHealPercent: Int = 100,
    val enemyRevive: Boolean = false,
    val petRevive: Boolean = false,
    val start: Map<String, Vitals> = emptyMap(),
)

/** 졌을 때의 원인. */
@Serializable
enum class DefeatCode { BossHealed, BigSkill, TimeUp, Element, NoHealer, Weak }

/** 원인과 화면 문구에 끼워 넣을 값. */
@Serializable
data class DefeatReason(
    val code: DefeatCode,
    val values: Map<String, String> = emptyMap(),
)
