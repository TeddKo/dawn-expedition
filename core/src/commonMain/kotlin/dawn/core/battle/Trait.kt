package dawn.core.battle

import kotlinx.serialization.Serializable

private const val STAT_CAP = 30
private const val TICKS = BattleTuning.TICKS_PER_SECOND

/** 특성이 붙는 대상. [owner]는 팀 효과를 한 번만 주는 원정대장 자신. */
@Serializable
data class TraitScope(
    val owner: Boolean = false,
    val pets: Boolean = false,
    val role: Role? = null,
    val element: Element? = null,
    val breakthrough: Int = 0,
) {
    internal fun covers(unit: BattleUnit): Boolean =
        (!owner || unit.kind == UnitKind.Hero) &&
            (!pets || unit.kind == UnitKind.Pet) &&
            (role == null || unit.role == role) &&
            (element == null || unit.element == element) &&
            unit.breakthrough >= breakthrough
}

/** 특성이나 성격 하나의 효과. */
@Serializable
data class Trait(
    val mods: Mods,
    val scope: TraitScope = TraitScope(),
)

private val elementNames =
    mapOf(
        "숲" to Element.Forest,
        "수정" to Element.Crystal,
        "번개" to Element.Thunder,
        "바람" to Element.Wind,
        "불꽃" to Element.Flame,
    )

private val roleNames = mapOf("수호" to Role.Guard, "공격" to Role.Attack, "치유" to Role.Healer)

private fun passive(
    kind: PassiveKind,
    value: Int,
    limit: Int = 0,
    owner: Boolean = false,
) = Trait(Mods(passives = listOf(Passive(kind, value, limit))), TraitScope(owner = owner))

/** 전투 밖 효과. 문구만 알아보고 값은 game의 계산이 가짐. */
private val outside = Trait(Mods(), TraitScope(owner = true))

private val pets = TraitScope(pets = true)

private fun rule(
    pattern: String,
    build: (List<String>) -> Trait,
) = Regex(pattern) to build

private fun List<String>.number(index: Int = 1) = this[index].toInt()

private val rules =
    listOf(
        rule("""오전 (\d+)~(\d+)시 사냥 골드 \+(\d+)%""") { outside },
        rule("""자정~오전 (\d+)시 사냥 골드 \+(\d+)%""") { outside },
        rule("""사냥 골드 \+(\d+)%""") { outside },
        rule("""강화 비용 -(\d+)%""") { outside },
        rule("""돌파가 가득 찬 중복 보상 골드 \+(\d+)%""") { outside },
        rule("""환수가 받는 경험치 \+(\d+)%""") { outside },
        rule("""받는 경험치 \+(\d+)%""") { outside },
        rule("""알 부화에 드는 별빛 -(\d+)%""") { outside },
        rule("""아직 없는 계열이 나올 확률 1\.(\d\d)배""") { outside },
        rule("""도감 10종마다 골드 \+(\d+)%, 최대 (\d+)%""") { outside },
        rule("""색이 다른 환수가 태어날 확률 1%가 1\.(\d)%로 증가""") { outside },
        rule("""보스에게 지면 도전권을 (\d+)% 확률로 돌려받음""") { outside },
        rule("""보스에게 주는 피해 \+(\d+)%""") { passive(PassiveKind.BossDamage, it.number()) },
        rule("""전투 첫 (\d+)초 동안 받는 피해 -(\d+)%""") {
            passive(PassiveKind.EarlyTaken, it.number(2), it.number(1) * TICKS)
        },
        rule("""(\d+)초가 지난 뒤 팀 공격 \+(\d+)%""") {
            passive(PassiveKind.LateAttack, it.number(2), it.number(1) * TICKS, owner = true)
        },
        rule("""(수호|공격|치유) 환수의 (회복량|체력|공격) \+(\d+)%""") {
            val value = it.number(3)
            val mods =
                when (it[2]) {
                    "회복량" -> Mods(heal = value)
                    "체력" -> Mods(hp = value)
                    else -> Mods(attack = value)
                }
            Trait(mods, TraitScope(pets = true, role = roleNames.getValue(it[1])))
        },
        rule("""환수 고유 기술의 피해와 회복 \+(\d+)%""") { Trait(Mods(skill = it.number()), pets) },
        rule("""(숲|수정|번개|바람|불꽃) 환수의 능력치 \+(\d+)%""") {
            val scope = TraitScope(pets = true, element = elementNames.getValue(it[1]))
            Trait(Mods(attack = it.number(2), hp = it.number(2)), scope)
        },
        rule("""돌파 (\d+)단계 이상인 환수의 능력치 \+(\d+)%""") {
            val scope = TraitScope(pets = true, breakthrough = it.number(1))
            Trait(Mods(attack = it.number(2), hp = it.number(2)), scope)
        },
        rule("""공격 \+(\d+)%""") { Trait(Mods(attack = it.number())) },
        rule("""체력 \+(\d+)%""") { Trait(Mods(hp = it.number())) },
        rule("""행동 간격 -(\d+)%""") { Trait(Mods(interval = -it.number())) },
        rule("""고유 기술 효과 \+(\d+)%""") { Trait(Mods(skill = it.number())) },
        rule("""회복 효과 \+(\d+)%""") { Trait(Mods(heal = it.number())) },
        rule("""치명타 확률 (\d+)%가 (\d+)%로 증가""") { Trait(Mods(crit = it.number(2) - it.number(1))) },
        rule("""체력 (\d+)% 이하일 때 받는 피해 -(\d+)%""") {
            passive(PassiveKind.LowHpTaken, it.number(2), it.number(1))
        },
        rule("""체력 (\d+)% 이하일 때 공격 \+(\d+)%""") { passive(PassiveKind.LowHpAttack, it.number(2), it.number(1)) },
        rule("""불리한 속성에게 받는 피해 -(\d+)%""") { passive(PassiveKind.WeakElementTaken, it.number()) },
        rule("""(\d+)% 확률로 행동을 한 번 더 함""") { passive(PassiveKind.ExtraAction, it.number()) },
        rule("""전투 첫 (\d+)초 동안 공격받지 않음""") { passive(PassiveKind.Unseen, 0, it.number() * TICKS) },
        rule("""앞줄일 때 공격 \+(\d+)%""") { passive(PassiveKind.FrontAttack, it.number()) },
        rule("""(\d+)초 뒤부터 공격 \+(\d+)%""") {
            passive(PassiveKind.SelfLateAttack, it.number(2), it.number(1) * TICKS)
        },
        rule("""아군이 쓰러지면 공격 \+(\d+)%""") { passive(PassiveKind.AllyDownAttack, it.number()) },
        rule("""같은 속성 동료가 없으면 능력치 \+(\d+)%""") { passive(PassiveKind.LoneElement, it.number()) },
        rule("""받는 피해의 변동이 사라지고 항상 -(\d+)%""") { passive(PassiveKind.Steady, it.number()) },
        rule("""처음 받는 피해 한 번을 절반으로 줄임""") { passive(PassiveKind.FirstHitTaken, 50) },
        rule("""첫 행동이 (\d+)초 늦는 대신 체력 \+(\d+)%""") {
            val late = Passive(PassiveKind.LateStart, 0, it.number(1) * TICKS)
            Trait(Mods(hp = it.number(2), passives = listOf(late)))
        },
    )

/** 특성과 성격 문구의 해석. 모르는 문구면 예외. */
fun parseTrait(effect: String): Trait {
    for ((regex, build) in rules) {
        val match = regex.matchEntire(effect) ?: continue
        return build(match.groupValues)
    }
    throw IllegalArgumentException("모르는 특성: $effect")
}

/**
 * 원정대장의 [traits]와 환수별 [natures](번호는 [BattleUnit.id])를 붙인 팀.
 *
 * 특성과 성격의 합계는 능력치별 30%까지.
 */
fun List<BattleUnit>.withTraits(
    traits: List<Trait>,
    natures: Map<String, Trait> = emptyMap(),
): List<BattleUnit> =
    map { unit ->
        val own = traits.filter { it.scope.covers(unit) } + listOfNotNull(natures[unit.id])
        val sum = own.fold(Mods()) { total, trait -> total + trait.mods }
        val capped =
            sum.copy(
                attack = sum.attack.coerceAtMost(STAT_CAP),
                hp = sum.hp.coerceAtMost(STAT_CAP),
                interval = sum.interval.coerceAtLeast(-STAT_CAP),
                taken = sum.taken.coerceAtLeast(-STAT_CAP),
                crit = sum.crit.coerceAtMost(STAT_CAP),
                heal = sum.heal.coerceAtMost(STAT_CAP),
                skill = sum.skill.coerceAtMost(STAT_CAP),
                stagger = sum.stagger.coerceAtMost(STAT_CAP),
                passives = emptyList(),
            )
        val van = sum.passives.any { it.kind == PassiveKind.FrontAttack }
        unit.copy(
            row = if (van) Row.Front else unit.row,
            mods = unit.mods + capped,
            passives = unit.passives + sum.passives,
        )
    }
