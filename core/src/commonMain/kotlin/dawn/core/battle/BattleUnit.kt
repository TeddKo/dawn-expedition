package dawn.core.battle

import kotlinx.serialization.Serializable

/** 편. */
@Serializable
enum class Side { Ally, Enemy }

/** 줄. */
@Serializable
enum class Row { Front, Back }

/** 역할. 수호는 앞줄의 피해 감소, 공격은 뒷줄의 공격 증가, 치유는 공격 대신 회복. */
@Serializable
enum class Role { Guard, Attack, Healer }

/** 신성력 규칙을 정하는 종류. */
@Serializable
enum class UnitKind { Hero, Pet, Monster, Boss }

/** 속성. 선언 순서대로 다음 속성에 강함. */
@Serializable
enum class Element { Forest, Crystal, Thunder, Wind, Flame }

/** 체력, 공격, 행동 간격(틱). */
@Serializable
data class Stats(
    val hp: Long,
    val attack: Long,
    val interval: Int = BattleTuning.INTERVAL,
)

/** 장비, 특성, 성격, 스킬 레벨이 더한 백분율과 조건부 효과. */
@Serializable
data class Mods(
    val attack: Int = 0,
    val hp: Int = 0,
    val interval: Int = 0,
    val taken: Int = 0,
    val crit: Int = 0,
    val heal: Int = 0,
    val skill: Int = 0,
    val stagger: Int = 0,
    val passives: List<Passive> = emptyList(),
) {
    /** 항목별 합. */
    operator fun plus(other: Mods): Mods =
        Mods(
            attack + other.attack,
            hp + other.hp,
            interval + other.interval,
            taken + other.taken,
            crit + other.crit,
            heal + other.heal,
            skill + other.skill,
            stagger + other.stagger,
            passives + other.passives,
        )
}

/**
 * 전투에 나가는 한 명.
 *
 * [skills]는 앞선 것이 먼저 나가는 순서. 치유는 체력이 [healBelow]% 아래인 아군이 없으면 공격.
 * [art]는 보스와 포획한 마물의 그림 이름.
 */
@Serializable
data class BattleUnit(
    val id: String,
    val side: Side,
    val row: Row,
    val kind: UnitKind,
    val role: Role,
    val element: Element,
    val stats: Stats,
    val skills: List<Skill> = emptyList(),
    val passives: List<Passive> = emptyList(),
    val mods: Mods = Mods(),
    val energyMax: Int = 100,
    val breakthrough: Int = 0,
    val healBelow: Int = 100,
    val art: String? = null,
) {
    /** 체력과 공격을 [percent]로 바꾼 값. */
    fun scaled(percent: Long): BattleUnit =
        copy(stats = stats.copy(hp = stats.hp * percent / 100, attack = stats.attack * percent / 100))

    /** 능력치 절반의 원정대원. */
    fun asMember(): BattleUnit = scaled(BattleTuning.MEMBER_PERCENT)
}
