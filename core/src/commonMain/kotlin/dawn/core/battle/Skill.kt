package dawn.core.battle

import kotlinx.serialization.Serializable

/** 효과의 종류. 백분율 값은 1/100% 단위. */
@Serializable
enum class ActionKind {
    Damage,
    Dot,
    Burn,
    Bleed,
    Heal,
    Regen,
    Shield,
    Taken,
    Attack,
    Interval,
    Crit,
    Evade,
    Miss,
    HealCut,
    Stun,
    Delay,
    Stagger,
    StaggerRestore,
    Cleanse,
    Immune,
    Purge,
    ShieldBreak,
    Energy,
    Reflect,
    Lifesteal,
    DrainDamage,
    Guard,
    Taunt,
    Revive,
    SelfCost,
    Hide,
    Command,
    Seal,
    ResetCooldown,
    ElementShift,
    Summon,
    Pull,
    ResetOnKill,
    ReflectAll,
}

/** 약한 타격을 막는 껍질을 뜻하는 [ActionKind.Reflect]의 값. */
const val SHELL = -1

/** 효과의 대상. 주인 기준. */
@Serializable
enum class Target {
    Self,
    AllyWeakest,
    AllyWeakestTwo,
    AllyNext,
    AllyTwo,
    AllyFront,
    AllyBack,
    AllyAll,
    FoeOne,
    FoeTwo,
    FoeFront,
    FoeBack,
    FoeBackOne,
    FoeAll,
    FoeRandom,
    FoeWeakest,
    FoePierce,
    FoeSide,
    FoeHeroes,
    FoeSameElement,
    Attacker,
    FoeSideAll,
}

/** 효과 하나. [ticks]가 0이면 전투 끝까지이거나 즉시. */
@Serializable
data class Action(
    val kind: ActionKind,
    val target: Target,
    val value: Int = 0,
    val ticks: Int = 0,
    val times: Int = 1,
    val max: Int = 0,
    val bossTicks: Int = 0,
    val onKill: Boolean = false,
    val onBreak: Boolean = false,
    val atEnd: Int = 0,
    val whileShielded: Boolean = false,
)

/**
 * 스킬 하나.
 *
 * [cost]는 신성력, [cooldown]은 틱. [below]가 0보다 크면 체력이 그 백분율 이하일 때만 사용.
 */
@Serializable
data class Skill(
    val name: String,
    val actions: List<Action>,
    val cost: Int = 0,
    val cooldown: Int = 0,
    val telegraph: Boolean = false,
    val below: Int = 0,
)

/** 조건부 지속 효과의 종류. */
@Serializable
enum class PassiveKind {
    FrontTaken,
    EarlyTaken,
    LowHpAttack,
    BackAttack,
    FirstHit,
    BossDamage,
    AreaDamage,
    DotDamage,
    TeamHeal,
    StartShield,
    TeamInterval,
    PetSkill,
    ShieldedTaken,
    CastAttack,
    StaggerDealt,
    Counter,
    LowHpLifesteal,
    ShieldedFoe,
    Crit,
    Interval,
    Execute,
    Evade,
    DownedBoss,
    ActionSkill,
    ManyFoes,
    TeamCooldown,
    DottedFoeWeak,
    KillAttack,
    Overheal,
    HealAttack,
    PotionTaken,
    BurnedTaken,
    LateAttack,
    ControlledFoe,
    MixedElements,
    LowHpTaken,
    WeakElementTaken,
    ExtraAction,
    Unseen,
    FrontAttack,
    SelfLateAttack,
    AllyDownAttack,
    LoneElement,
    Steady,
    FirstHitTaken,
    LateStart,
    BurnSpread,
    ShieldBurst,
    FirstCastTwice,
    HealShield,
    StartEnergy,
}

/** 지속 효과 하나. [limit]는 조건이나 상한의 값. */
@Serializable
data class Passive(
    val kind: PassiveKind,
    val value: Int,
    val limit: Int = 0,
)
