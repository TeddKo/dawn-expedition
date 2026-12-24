package dawn.core.battle

import dawn.core.world.WorldRandom
import kotlinx.serialization.Serializable

/** 전투 기록의 종류. */
@Serializable
enum class EventKind { Skill, Damage, Heal, Shield, Status, Stagger, Charge, Cancel, Enrage, Down, Revive }

/** 전투 기록 한 줄. [source]와 [target]은 아군 다음 적 순서의 번호. */
@Serializable
data class BattleEvent(
    val tick: Int,
    val kind: EventKind,
    val source: Int,
    val target: Int,
    val value: Long = 0,
)

/** 전투 결과. [reason]은 졌을 때의 원인이고 [allies]는 끝난 순간 아군의 상태. */
@Serializable
data class BattleResult(
    val winner: Side,
    val ticks: Int,
    val events: List<BattleEvent>,
    val reason: DefeatReason? = null,
    val allies: Map<String, Vitals> = emptyMap(),
)

/** 환수와 마물의 속성 구성이 주는 팀 효과. */
data class TeamBonus(
    val hp: Int,
    val attackElement: Element?,
)

/** 원정대장을 뺀 셋 이상의 속성이 모두 다르면 체력, 둘 이상이 같으면 가장 많은 속성의 공격. */
fun teamBonus(units: List<BattleUnit>): TeamBonus {
    val elements = units.filter { it.kind == UnitKind.Pet || it.kind == UnitKind.Monster }.map { it.element }
    val twins = elements.groupingBy { it }.eachCount().filterValues { it >= 2 }
    if (twins.isNotEmpty()) return TeamBonus(0, twins.entries.maxBy { it.value }.key)
    return TeamBonus(if (elements.size >= 3) BattleTuning.TEAM_ELEMENT else 0, null)
}

/** [attacker]가 [defender]를 때릴 때의 상성 백분율. */
fun elementPercent(
    attacker: Element,
    defender: Element,
): Int {
    val size = Element.entries.size
    return when (defender.ordinal) {
        (attacker.ordinal + 1) % size -> BattleTuning.STRONG
        (attacker.ordinal + size - 1) % size -> BattleTuning.WEAK
        else -> 100
    }
}

/**
 * 결정론적 자동전투. 같은 편성, 상대, [seed]는 같은 결과.
 *
 * 따로 정하지 않으면 보스가 있을 때 90초, 없을 때 60초이고 시간 안에 못 끝내면 아군의 패배.
 */
fun fight(
    allies: List<BattleUnit>,
    enemies: List<BattleUnit>,
    seed: Long,
    rules: BattleRules = BattleRules(),
    watch: ((tick: Int, units: List<Vitals>) -> Unit)? = null,
): BattleResult =
    Battle(
        allies.map {
            it.copy(side = Side.Ally)
        } + enemies.map { it.copy(side = Side.Enemy) },
        seed,
        rules,
        watch,
    ).run()

private class Status(
    val kind: ActionKind,
    var value: Int,
    val until: Int,
    val source: Fighter,
    var charges: Int = -1,
    val whileShielded: Boolean = false,
    var decoys: Int = 0,
)

private class Later(
    val at: Int,
    val caster: Fighter,
    val skill: Skill,
    val action: Action,
    val percent: Int,
)

private class Reaction(
    val action: Action,
    val until: Int,
)

private class Shield(
    var amount: Long,
    val until: Int,
    val source: Fighter,
    val onBreak: List<Action>,
)

private class Fighter(
    val index: Int,
    val unit: BattleUnit,
    bonus: TeamBonus,
) {
    val side = unit.side
    var row = unit.row
    var element = unit.element
    val attackBonus = if (unit.element == bonus.attackElement) BattleTuning.TEAM_ELEMENT else 0
    var maxHp = (unit.stats.hp * (100 + unit.mods.hp + bonus.hp) / 100).coerceAtLeast(1)
    var hp = maxHp
    var energy = if (unit.kind == UnitKind.Hero) BattleTuning.HERO_ENERGY_START else 0
    var next = 0
    var readyAt = IntArray(unit.skills.size)
    val used = BooleanArray(unit.skills.size)
    val lastCast = IntArray(unit.skills.size) { -1 }
    val statuses = mutableListOf<Status>()
    val shields = mutableListOf<Shield>()
    val reactions = mutableListOf<Reaction>()
    var charging = -1
    var chargeEnd = 0
    var gauge = 0
    var downedUntil = 0
    var actions = 0
    var stacked = 0
    var counterAt = 0
    var revived = false
    var reviveUsed = false
    var echoed = false
    var shrugged = false
    var mourning = 0
    var lone = 0
    val alive get() = hp > 0
    val boss get() = unit.kind == UnitKind.Boss

    fun passive(
        kind: PassiveKind,
        limit: Boolean,
    ): Int = unit.passives.sumOf { if (it.kind == kind) (if (limit) it.limit else it.value) else 0 }

    fun since(
        kind: PassiveKind,
        tick: Int,
    ): Int = unit.passives.sumOf { if (it.kind == kind && tick >= it.limit) it.value else 0 }

    fun low(kind: PassiveKind): Int =
        unit.passives.sumOf { if (it.kind == kind && hp * 100 <= maxHp * it.limit) it.value else 0 }

    fun sum(kind: ActionKind): Int = statuses.sumOf { if (it.kind == kind) it.value else 0 }

    fun has(kind: ActionKind): Boolean = statuses.any { it.kind == kind }

    fun passive(kind: PassiveKind): Int = unit.passives.sumOf { if (it.kind == kind) it.value else 0 }

    fun shielded(): Boolean = shields.any { it.amount > 0 }
}

private val harmful =
    setOf(
        ActionKind.Dot,
        ActionKind.Burn,
        ActionKind.Bleed,
        ActionKind.Stun,
        ActionKind.Miss,
        ActionKind.HealCut,
        ActionKind.Seal,
    )

private fun Status.harms(): Boolean =
    kind in harmful ||
        ((kind == ActionKind.Taken || kind == ActionKind.Interval) && value > 0) ||
        (kind == ActionKind.Attack && value < 0)

private fun Status.helps(): Boolean = !harms() && kind != ActionKind.Delay

private class Battle(
    units: List<BattleUnit>,
    seed: Long,
    private val rules: BattleRules,
    private val watch: ((Int, List<Vitals>) -> Unit)?,
) {
    private val random = WorldRandom(seed, "battle")
    private val bonuses = Side.entries.associateWith { side -> teamBonus(units.filter { it.side == side }) }
    private val fighters = units.mapIndexed { i, u -> Fighter(i, u, bonuses.getValue(u.side)) }
    private val events = mutableListOf<BattleEvent>()
    private var tick = 0
    private val later = mutableListOf<Later>()
    private val bossFight = units.any { it.kind == UnitKind.Boss }
    private val limit = rules.timeLimit ?: if (bossFight) BattleTuning.BOSS_LIMIT else BattleTuning.NORMAL_LIMIT
    private var petRevived = false
    private var bossHealed = 0L
    private var bigHit = false

    private fun log(
        kind: EventKind,
        source: Fighter,
        target: Fighter,
        value: Long = 0,
    ) {
        events += BattleEvent(tick, kind, source.index, target.index, value)
    }

    private fun alive(side: Side) = fighters.filter { it.side == side && it.alive }

    private fun allies(of: Fighter) = alive(of.side)

    private fun foes(of: Fighter) = alive(if (of.side == Side.Ally) Side.Enemy else Side.Ally)

    fun run(): BattleResult {
        start()
        report()
        val order = fighters.toMutableList()
        for (i in order.lastIndex downTo 1) {
            val j = random.below(i + 1)
            order[i] = order[j].also { order[j] = order[i] }
        }
        while (tick < limit && winner() == null) {
            tick++
            finish()
            winner()?.let { return result(it) }
            if (bossFight && tick == BattleTuning.ENRAGE_TICK) {
                fighters.filter { it.boss && it.alive }.forEach { log(EventKind.Enrage, it, it) }
            }
            for (fighter in order) {
                upkeep(fighter)
                if (fighter.alive) act(fighter)
                winner()?.let {
                    report()
                    return result(it)
                }
            }
            report()
        }
        return result(winner() ?: Side.Enemy)
    }

    /** [watch]에 지금 틱의 모든 유닛 상태. 번호는 [BattleEvent]의 번호. */
    private fun report() {
        watch?.invoke(tick, fighters.map { Vitals(((it.hp * 10_000 + it.maxHp - 1) / it.maxHp).toInt(), it.energy) })
    }

    /** 지속 시간이 끝난 효과. 시전자가 쓰러졌으면 사라짐. */
    private fun finish() {
        for (due in later.filter { it.at <= tick }) {
            later.remove(due)
            if (!due.caster.alive) continue
            apply(due.caster, due.skill, due.action, targets(due.caster, due.action, null), due.percent, 0)
        }
    }

    private fun winner(): Side? =
        when {
            fighters.none { it.side == Side.Enemy && it.alive } -> Side.Ally
            fighters.none { it.side == Side.Ally && it.alive } -> Side.Enemy
            else -> null
        }

    private fun start() {
        fighters.forEach(::prepare)
        fighters.forEach { f ->
            f.next = interval(f) + f.passive(PassiveKind.LateStart, limit = true)
            var casts = 0
            f.unit.skills.forEachIndexed { i, skill ->
                if (f.unit.kind != UnitKind.Hero && skill.cost == 0 && skill.below == 0) {
                    f.readyAt[i] =
                        if (skill.telegraph) {
                            BattleTuning.BIG_FIRST
                        } else {
                            BattleTuning.BOSS_SKILL_FIRST + BattleTuning.BOSS_SKILL_STEP * casts++
                        }
                }
            }
            val shield = f.passive(PassiveKind.StartShield)
            if (shield > 0) allies(f).forEach { addShield(f, it, it.maxHp * shield / 100, 0, emptyList()) }
        }
    }

    private fun prepare(f: Fighter) {
        val lone = f.passive(PassiveKind.LoneElement)
        val twin = allies(f).any { it !== f && it.unit.kind != UnitKind.Hero && it.element == f.element }
        if (lone > 0 && !twin) {
            f.lone = lone
            f.maxHp = f.maxHp * (100 + lone) / 100
            f.hp = f.maxHp
        }
        val carried = rules.start[f.unit.id]?.takeIf { f.side == Side.Ally }
        if (carried != null) {
            f.hp = f.maxHp * carried.hp.coerceIn(0, 10_000) / 10_000
            f.energy = carried.energy.coerceIn(0, f.unit.energyMax)
        }
        f.energy = (f.energy + f.passive(PassiveKind.StartEnergy)).coerceAtMost(f.unit.energyMax)
    }

    private fun upkeep(f: Fighter) {
        if (!f.alive) return
        f.statuses.removeAll { it.until <= tick || it.charges == 0 }
        f.shields.removeAll { it.until <= tick || it.amount <= 0 }
        f.reactions.removeAll { it.until <= tick }
        if (tick % BattleTuning.TICKS_PER_SECOND != 0) return
        if (f.unit.kind == UnitKind.Hero) {
            f.energy = (f.energy + BattleTuning.HERO_ENERGY_PER_SECOND).coerceAtMost(f.unit.energyMax)
        }
        for (status in f.statuses.toList()) {
            if (!f.alive) return
            when (status.kind) {
                ActionKind.Dot, ActionKind.Burn, ActionKind.Bleed -> {
                    dot(status, f)
                }

                ActionKind.Regen -> {
                    if (!status.whileShielded || f.shielded()) {
                        heal(status.source, f, f.maxHp * status.value / 10_000)
                    }
                }

                ActionKind.StaggerRestore -> {
                    if (!status.whileShielded || f.shielded()) restoreGauge(f, status.value)
                }

                else -> {}
            }
        }
    }

    private fun dot(
        status: Status,
        target: Fighter,
    ) {
        val source = status.source
        var damage = attackOf(source) * status.value / 10_000
        damage = damage * (100 + source.passive(PassiveKind.DotDamage)) / 100
        damage = damage * elementPercent(source.element, target.element) / 100
        hurt(source, target, damage.coerceAtLeast(1))
    }

    private fun interval(f: Fighter): Int {
        var percent = 100 + f.unit.mods.interval + f.sum(ActionKind.Interval) / 100
        percent -= f.passive(PassiveKind.Interval)
        percent -= allies(f).sumOf { it.passive(PassiveKind.TeamInterval) }
        return (f.unit.stats.interval * percent.coerceAtLeast(40) / 100).coerceAtLeast(1)
    }

    private fun attackOf(f: Fighter): Long {
        var percent = 100 + f.unit.mods.attack + f.attackBonus + f.sum(ActionKind.Attack) / 100 + f.stacked
        percent += f.lone + f.mourning
        if (f.row == Row.Front) percent += f.passive(PassiveKind.FrontAttack)
        percent += f.since(PassiveKind.SelfLateAttack, tick)
        val striker = f.row == Row.Back || f.passive(PassiveKind.FrontAttack) > 0
        if (f.unit.role == Role.Attack && striker) percent += BattleTuning.BACK_ATTACK
        if (f.row == Row.Back) percent += f.passive(PassiveKind.BackAttack)
        percent += f.low(PassiveKind.LowHpAttack)
        for (ally in allies(f)) {
            percent += ally.since(PassiveKind.LateAttack, tick)
            val mixed = ally.passive(PassiveKind.MixedElements)
            if (mixed > 0 && bonuses.getValue(f.side).hp > 0) percent += mixed
        }
        if (f.boss && tick >= BattleTuning.ENRAGE_TICK) percent += BattleTuning.ENRAGE_ATTACK
        return f.unit.stats.attack * percent.coerceAtLeast(0) / 100
    }

    private fun act(f: Fighter) {
        if (f.charging >= 0) {
            if (tick >= f.chargeEnd) release(f)
            return
        }
        if (f.downedUntil > tick || f.has(ActionKind.Stun)) return
        val ready = ready(f)
        if (ready >= 0 && f.unit.skills[ready].telegraph) {
            charge(f, ready)
            return
        }
        if (f.boss && ready >= 0) cast(f, ready)
        if (tick < f.next || !f.alive) return
        f.next = tick + interval(f)
        val extra = f.passive(PassiveKind.ExtraAction)
        if (extra > 0 && random.below(100) < extra) f.next = tick + 1
        f.actions++
        if (!f.boss && ready >= 0) cast(f, ready) else basic(f)
        if (f.unit.kind == UnitKind.Pet || f.unit.kind == UnitKind.Monster) {
            if ((ready < 0) || f.unit.skills[ready].cost == 0) {
                f.energy = (f.energy + BattleTuning.ENERGY_PER_ACTION).coerceAtMost(f.unit.energyMax)
            }
        }
    }

    private fun ready(f: Fighter): Int {
        if (f.has(ActionKind.Seal)) return -1
        val usable =
            f.unit.skills.indices.filter { i ->
                val skill = f.unit.skills[i]
                f.readyAt[i] <= tick &&
                    f.energy >= skill.cost &&
                    (skill.below == 0 || f.hp * 100 <= f.maxHp * skill.below)
            }
        val first = usable.firstOrNull() ?: return -1
        val cost = f.unit.skills[first].cost
        if (cost == 0 || f.unit.kind == UnitKind.Hero) return first
        return usable.filter { f.unit.skills[it].cost == cost }.minBy { f.lastCast[it] }
    }

    private fun cooldownOf(
        f: Fighter,
        skill: Skill,
    ): Int {
        if (skill.cooldown == 0) {
            return if (skill.cost > 0) {
                0
            } else if (skill.telegraph) {
                BattleTuning.BIG_COOLDOWN
            } else {
                BattleTuning.BOSS_SKILL_COOLDOWN
            }
        }
        val cut = allies(f).sumOf { it.passive(PassiveKind.TeamCooldown) }
        return skill.cooldown * (100 - cut.coerceAtMost(50)) / 100
    }

    private fun cast(
        f: Fighter,
        index: Int,
    ) {
        val skill = f.unit.skills[index]
        f.energy -= skill.cost
        f.readyAt[index] = tick + cooldownOf(f, skill)
        f.used[index] = true
        f.lastCast[index] = tick
        log(EventKind.Skill, f, f, index.toLong())
        var percent = 100 + f.unit.mods.skill
        if (f.unit.kind == UnitKind.Pet) percent += allies(f).sumOf { it.passive(PassiveKind.PetSkill) }
        val first = f.used.count { it } == 1 && !f.echoed
        perform(f, skill, percent)
        if (first && f.passive(PassiveKind.FirstCastTwice) > 0) {
            f.echoed = true
            perform(f, skill, percent)
        }
        val boost = f.passive(PassiveKind.CastAttack)
        if (boost > 0) addStatus(f, f, ActionKind.Attack, boost * 100, 5 * BattleTuning.TICKS_PER_SECOND)
    }

    private fun charge(
        f: Fighter,
        index: Int,
    ) {
        f.charging = index
        f.chargeEnd = tick + BattleTuning.BIG_CHARGE
        f.gauge = BattleTuning.STAGGER_GAUGE
        log(EventKind.Charge, f, f, index.toLong())
    }

    private fun release(f: Fighter) {
        val index = f.charging
        f.charging = -1
        bigHit = true
        cast(f, index)
        f.next = tick + interval(f)
    }

    private fun stagger(
        source: Fighter,
        boss: Fighter,
        amount: Int,
    ) {
        if (boss.charging < 0 || amount <= 0) return
        var percent = 100 + source.unit.mods.stagger + source.passive(PassiveKind.StaggerDealt)
        percent = percent.coerceAtLeast(0)
        boss.gauge -= amount * percent / 100
        log(EventKind.Stagger, source, boss, amount.toLong())
        if (boss.gauge > 0) return
        boss.readyAt[boss.charging] = tick + BattleTuning.BIG_COOLDOWN
        boss.charging = -1
        boss.downedUntil = tick + BattleTuning.DOWN_TICKS
        log(EventKind.Cancel, source, boss)
    }

    private fun restoreGauge(
        boss: Fighter,
        amount: Int,
    ) {
        if (boss.charging < 0 || boss.gauge >= BattleTuning.STAGGER_GAUGE) return
        val restored = minOf(amount, BattleTuning.STAGGER_GAUGE - boss.gauge)
        boss.gauge += restored
        log(EventKind.Stagger, boss, boss, -restored.toLong())
    }

    private fun basic(f: Fighter) {
        if (f.unit.role == Role.Healer) {
            val hurt =
                allies(f)
                    .filter { it.hp * 100 < it.maxHp * f.unit.healBelow }
                    .minByOrNull { it.hp * 1000 / it.maxHp }
            if (hurt != null) {
                restore(f, hurt, attackOf(f) * BattleTuning.HEALER_PERCENT / 100)
                summons(f)
                return
            }
        }
        val target = pickFoe(f, foes(f)) ?: return
        strike(f, target, 10_000, area = false)
        summons(f)
    }

    private fun summons(f: Fighter) {
        for (status in f.statuses.filter { it.kind == ActionKind.Summon }) {
            repeat(status.charges.coerceAtLeast(1)) {
                pickFoe(f, foes(f))?.let { target -> strike(f, target, status.value, area = false) }
            }
        }
    }

    private fun pickFoe(
        f: Fighter,
        foes: List<Fighter>,
    ): Fighter? {
        val seen = foes.filterNot { it.has(ActionKind.Hide) }.ifEmpty { foes }
        val taunting = seen.filter { it.has(ActionKind.Taunt) }
        val pool = taunting.ifEmpty { seen.filter { it.row == Row.Front }.ifEmpty { seen } }
        return if (pool.isEmpty()) null else pool[random.below(pool.size)]
    }

    private fun targets(
        f: Fighter,
        action: Action,
        primary: Fighter?,
    ): List<Fighter> {
        val own = allies(f)
        val foes = foes(f)

        fun weakest(list: List<Fighter>) = list.sortedBy { it.hp * 1000 / it.maxHp }

        fun some(
            list: List<Fighter>,
            count: Int,
        ): List<Fighter> {
            val pool = list.toMutableList()
            return List(count.coerceAtMost(pool.size)) { pool.removeAt(random.below(pool.size)) }
        }
        return when (action.target) {
            Target.Self -> {
                listOf(f)
            }

            Target.AllyWeakest -> {
                weakest(own).take(1)
            }

            Target.AllyWeakestTwo, Target.AllyTwo -> {
                weakest(own).take(2)
            }

            Target.AllyNext -> {
                weakest(own).drop(1).take(1)
            }

            Target.AllyFront -> {
                own.filter { it.row == Row.Front }.ifEmpty { own }
            }

            Target.AllyBack -> {
                own.filter { it.row == Row.Back }.ifEmpty { own }
            }

            Target.AllyAll -> {
                own
            }

            Target.FoeOne -> {
                listOfNotNull(primary?.takeIf { it.alive } ?: pickFoe(f, foes))
            }

            Target.FoeTwo -> {
                some(foes, 2)
            }

            Target.FoeFront -> {
                foes.filter { it.row == Row.Front }.ifEmpty { foes }
            }

            Target.FoeBack -> {
                foes.filter { it.row == Row.Back }.ifEmpty { foes }
            }

            Target.FoeBackOne -> {
                some(foes.filter { it.row == Row.Back }.ifEmpty { foes }, 1)
            }

            Target.FoeAll -> {
                foes
            }

            Target.FoeRandom -> {
                some(foes, 1)
            }

            Target.FoeWeakest -> {
                weakest(foes).take(1)
            }

            Target.FoePierce -> {
                listOfNotNull(
                    pickFoe(f, foes),
                    foes.filter { it.row == Row.Back }.let { if (it.isEmpty()) null else it[random.below(it.size)] },
                ).distinct()
            }

            Target.FoeSide -> {
                some(foes.filter { it !== primary }, 1)
            }

            Target.FoeSideAll -> {
                foes.filter { it !== primary }
            }

            Target.FoeHeroes -> {
                foes.filter { it.unit.kind == UnitKind.Hero }
            }

            Target.FoeSameElement -> {
                val pets = foes.filter { it.unit.kind != UnitKind.Hero }
                pets.filter { pet -> pets.any { it !== pet && it.element == pet.element } }
            }

            Target.Attacker -> {
                emptyList()
            }
        }
    }

    private fun perform(
        f: Fighter,
        skill: Skill,
        percent: Int,
    ) {
        var primary: Fighter? = null
        var healed = 0L
        for (action in skill.actions) {
            if (action.onKill || action.onBreak || action.target == Target.Attacker) continue
            if (action.atEnd > 0) continue
            val targets = targets(f, action, primary)
            if (action.target == Target.FoeOne || action.target == Target.FoeWeakest) {
                primary = targets.firstOrNull()
            }
            healed += apply(f, skill, action, targets, percent, healed)
        }
        val reactions = skill.actions.filter { it.target == Target.Attacker }
        reactions.forEach { f.reactions += Reaction(it, tick + if (it.ticks > 0) it.ticks else 60) }
        skill.actions.filter { it.atEnd > 0 }.forEach { later += Later(tick + it.atEnd, f, skill, it, percent) }
    }

    private fun apply(
        f: Fighter,
        skill: Skill,
        action: Action,
        targets: List<Fighter>,
        percent: Int,
        healed: Long,
    ): Long {
        val value = action.value
        val scaled = value * percent / 100
        val ticks = action.ticks
        var restored = 0L
        when (action.kind) {
            ActionKind.Damage -> {
                val area = targets.size > 1
                repeat(action.times) {
                    val hits =
                        if (action.target == Target.FoeRandom ||
                            (action.target == Target.FoeBack && action.times > 1)
                        ) {
                            targets(f, action.copy(target = Target.FoeRandom), null)
                        } else {
                            targets
                        }
                    hits.filter { it.alive }.forEach { target ->
                        if (strike(f, target, scaled, area)) onKill(f, skill, percent)
                    }
                }
            }

            ActionKind.DrainDamage -> {
                targets.forEach { hurt(f, it, healed) }
            }

            ActionKind.Dot, ActionKind.Burn, ActionKind.Bleed -> {
                val rate =
                    when (action.kind) {
                        ActionKind.Burn -> BattleTuning.BURN_BP
                        ActionKind.Bleed -> BattleTuning.BLEED_BP
                        else -> scaled
                    }
                val until = if (ticks > 0) ticks else BattleTuning.DOT_TICKS
                targets.forEach { if (!it.has(ActionKind.Immune)) addStatus(f, it, action.kind, rate, until) }
                if (action.kind == ActionKind.Burn && f.passive(PassiveKind.BurnSpread) > 0) {
                    foes(f)
                        .firstOrNull { it !in targets && !it.has(ActionKind.Immune) }
                        ?.let { addStatus(f, it, action.kind, rate, until) }
                }
            }

            ActionKind.Heal -> {
                targets.forEach { restored += restore(f, it, it.maxHp * scaled / 10_000) }
            }

            ActionKind.Regen -> {
                targets.forEach {
                    addStatus(
                        f,
                        it,
                        action.kind,
                        scaled,
                        if (ticks > 0) ticks else limit,
                        action.whileShielded,
                    )
                }
            }

            ActionKind.Shield -> {
                val breaks = skill.actions.filter { it.onBreak }
                targets.forEach { addShield(f, it, it.maxHp * scaled / 10_000, ticks, breaks) }
            }

            ActionKind.Taken, ActionKind.Interval, ActionKind.Crit, ActionKind.Evade, ActionKind.Miss,
            ActionKind.HealCut, ActionKind.Lifesteal, ActionKind.Guard, ActionKind.Taunt, ActionKind.Hide,
            -> {
                targets.forEach { target ->
                    if (action.kind == ActionKind.Interval && value > 0) slowed(f, target)
                    val status = Status(action.kind, value, tick + if (ticks > 0) ticks else 30, f)
                    if (!status.harms() || !target.has(ActionKind.Immune)) add(target, status)
                }
            }

            ActionKind.Attack -> {
                targets.forEach { target ->
                    if (action.max > 0) {
                        target.stacked = (target.stacked + value / 100).coerceAtMost(action.max / 100)
                        log(EventKind.Status, f, target, action.kind.ordinal.toLong())
                    } else {
                        add(target, Status(action.kind, value, tick + if (ticks > 0) ticks else limit, f))
                    }
                }
            }

            ActionKind.Stun -> {
                targets.forEach { target ->
                    if (target.boss) {
                        stagger(f, target, ticks * BattleTuning.STAGGER_PER_SECOND / BattleTuning.TICKS_PER_SECOND)
                        val short =
                            if (action.bossTicks >
                                0
                            ) {
                                action.bossTicks
                            } else {
                                ticks * BattleTuning.BOSS_CONTROL / 100
                            }
                        if (target.charging < 0) addStatus(f, target, action.kind, 0, short)
                    } else if (!target.has(ActionKind.Immune)) {
                        addStatus(f, target, action.kind, 0, ticks)
                    }
                }
            }

            ActionKind.Delay -> {
                targets.forEach {
                    slowed(f, it)
                    it.next += ticks
                }
            }

            ActionKind.Stagger -> {
                targets.forEach { stagger(f, it, value) }
            }

            ActionKind.StaggerRestore -> {
                targets.forEach { addStatus(f, it, action.kind, value, ticks, action.whileShielded) }
            }

            ActionKind.Cleanse -> {
                targets.forEach { target ->
                    target.statuses
                        .filter { it.harms() }
                        .take(action.times)
                        .forEach { target.statuses.remove(it) }
                    log(EventKind.Status, f, target, action.kind.ordinal.toLong())
                }
            }

            ActionKind.Immune -> {
                targets.forEach { addStatus(f, it, action.kind, 0, if (ticks > 0) ticks else 30) }
            }

            ActionKind.Purge -> {
                targets.forEach { target ->
                    target.statuses.firstOrNull { it.helps() }?.let { target.statuses.remove(it) }
                    log(EventKind.Status, f, target, action.kind.ordinal.toLong())
                }
            }

            ActionKind.ShieldBreak -> {
                targets.forEach { it.shields.clear() }
            }

            ActionKind.Energy -> {
                targets.forEach { it.energy = (it.energy + value).coerceIn(0, it.unit.energyMax) }
            }

            ActionKind.Reflect, ActionKind.ReflectAll -> {
                targets.forEach {
                    val status = Status(action.kind, value, tick + if (ticks > 0) ticks else limit, f)
                    if (action.times == 0) status.charges = 1
                    add(it, status)
                }
            }

            ActionKind.Revive -> {
                revive(f, value)
            }

            ActionKind.SelfCost -> {
                f.hp = (f.hp - f.maxHp * value / 10_000).coerceAtLeast(1)
            }

            ActionKind.Command -> {
                targets.filter { it.unit.kind == UnitKind.Pet && it !== f }.forEach { pet ->
                    pet.unit.skills.firstOrNull()?.let { own ->
                        log(EventKind.Skill, pet, pet, 0)
                        perform(
                            pet,
                            own.copy(actions = own.actions.filter { it.kind != ActionKind.Command }),
                            value / 100,
                        )
                    }
                }
            }

            ActionKind.Seal -> {
                targets.forEach { addStatus(f, it, action.kind, 0, ticks) }
            }

            ActionKind.ResetCooldown -> {
                targets.forEach { target ->
                    target.unit.skills.indices.forEach { i ->
                        target.readyAt[i] = tick + cooldownOf(target, target.unit.skills[i])
                    }
                }
            }

            ActionKind.ElementShift -> {
                f.element = Element.entries[(f.element.ordinal + 1) % Element.entries.size]
            }

            ActionKind.Summon -> {
                val until = tick + if (ticks > 0) ticks else 100
                add(f, Status(action.kind, value, until, f, action.times, decoys = action.max))
            }

            ActionKind.Pull -> {
                targets.forEach { it.row = Row.Front }
            }

            ActionKind.ResetOnKill -> {}
        }
        return restored
    }

    private fun onKill(
        f: Fighter,
        skill: Skill,
        percent: Int,
    ) {
        for (action in skill.actions.filter { it.onKill }) {
            if (action.kind == ActionKind.ResetOnKill) {
                val index = f.unit.skills.indexOf(skill)
                if (index >= 0) f.readyAt[index] = tick + (f.readyAt[index] - tick) / 2
            } else {
                apply(f, skill.copy(actions = emptyList()), action, targets(f, action, null), percent, 0)
            }
        }
    }

    private fun slowed(
        source: Fighter,
        target: Fighter,
    ) {
        if (target.boss) stagger(source, target, BattleTuning.SLOW_STAGGER)
        if (!target.has(ActionKind.Delay)) addStatus(source, target, ActionKind.Delay, 0, 30)
    }

    private fun add(
        target: Fighter,
        status: Status,
    ) {
        if (!target.alive) return
        target.statuses.removeAll { it.kind == status.kind && it.source === status.source && it.value == status.value }
        target.statuses += status
        log(EventKind.Status, status.source, target, status.kind.ordinal.toLong())
    }

    private fun addStatus(
        source: Fighter,
        target: Fighter,
        kind: ActionKind,
        value: Int,
        ticks: Int,
        whileShielded: Boolean = false,
    ) = add(target, Status(kind, value, tick + ticks, source, whileShielded = whileShielded))

    private fun addShield(
        source: Fighter,
        target: Fighter,
        amount: Long,
        ticks: Int,
        onBreak: List<Action>,
    ) {
        if (!target.alive || amount <= 0) return
        target.shields += Shield(amount, if (ticks > 0) tick + ticks else limit + 1, source, onBreak)
        log(EventKind.Shield, source, target, amount)
    }

    private fun restore(
        source: Fighter,
        target: Fighter,
        base: Long,
    ): Long {
        var percent = 100 + source.unit.mods.heal
        percent += allies(source).sumOf { it.passive(PassiveKind.TeamHeal) }
        val amount = base * percent / 100
        val healed = heal(source, target, amount)
        if (source.passive(PassiveKind.Overheal) > 0 || source.unit.passives.any { it.kind == PassiveKind.Overheal }) {
            addShield(source, target, (amount - healed) / 2, 0, emptyList())
        }
        val cover = source.passive(PassiveKind.HealShield)
        if (cover > 0) addShield(source, target, amount * cover / 100, 0, emptyList())
        val attack = source.passive(PassiveKind.HealAttack)
        if (attack > 0) addStatus(source, source, ActionKind.Attack, attack * 100, 4 * BattleTuning.TICKS_PER_SECOND)
        val guard = source.passive(PassiveKind.PotionTaken)
        if (guard > 0) addStatus(source, target, ActionKind.Taken, -guard * 100, 4 * BattleTuning.TICKS_PER_SECOND)
        return healed
    }

    private fun heal(
        source: Fighter,
        target: Fighter,
        base: Long,
    ): Long {
        if (!target.alive) return 0
        val cut = target.statuses.filter { it.kind == ActionKind.HealCut }.maxOfOrNull { it.value } ?: 0
        val percent = if (target.side == Side.Ally) rules.allyHealPercent else 100
        val amount = (base * (10_000 - cut) / 10_000 * percent / 100).coerceIn(0, target.maxHp - target.hp)
        if (amount == 0L) return 0
        target.hp += amount
        if (target.boss) bossHealed += amount
        log(EventKind.Heal, source, target, amount)
        return amount
    }

    private fun revive(
        f: Fighter,
        value: Int,
    ) {
        if (f.reviveUsed) return
        val fallen = fighters.firstOrNull { it.side == f.side && !it.alive && !it.revived } ?: return
        f.reviveUsed = true
        fallen.revived = true
        fallen.hp = (fallen.maxHp * value / 10_000).coerceAtLeast(1)
        fallen.statuses.clear()
        fallen.next = tick + interval(fallen)
        log(EventKind.Revive, f, fallen, fallen.hp)
    }

    private fun strike(
        source: Fighter,
        aimed: Fighter,
        percentBp: Int,
        area: Boolean,
    ): Boolean {
        if (tick <= aimed.passive(PassiveKind.Unseen, limit = true)) return false
        if (!area && decoyed(aimed)) return false
        val guard = allies(aimed).firstOrNull { it !== aimed && it.has(ActionKind.Guard) }
        val target = if (guard != null && !area) guard else aimed
        val miss = source.sum(ActionKind.Miss) / 100 + target.sum(ActionKind.Evade) / 100
        val evade = miss + target.passive(PassiveKind.Evade)
        if (evade > 0 && random.below(100) < evade) return false
        var damage = attackOf(source) * percentBp / 10_000
        damage = damage * (100 + bonusAgainst(source, target, area)) / 100
        damage = damage * elementPercent(source.element, target.element) / 100
        val crit =
            BattleTuning.CRIT_CHANCE + source.unit.mods.crit + source.sum(ActionKind.Crit) / 100 +
                source.passive(PassiveKind.Crit)
        if (random.below(100) < crit) damage = damage * BattleTuning.CRIT_PERCENT / 100
        val rolled = random.range(100 - BattleTuning.VARIANCE..100 + BattleTuning.VARIANCE)
        val steady = target.passive(PassiveKind.Steady)
        damage = damage * (if (steady > 0) 100 - steady else rolled) / 100
        damage = damage * (100 + takenPercent(source, target)).coerceAtLeast(20) / 100
        val shell = target.statuses.any { it.kind == ActionKind.Reflect && it.value == SHELL }
        if (shell && percentBp < 15_000) damage = damage * 40 / 100
        val reflect =
            target.statuses.firstOrNull {
                (it.kind == ActionKind.Reflect || it.kind == ActionKind.ReflectAll) && it.charges != 0
            }
        val dealt = hurt(source, target, damage.coerceAtLeast(if (source.unit.stats.attack > 0) 1 else 0))
        react(source, target, dealt, reflect)
        var steal = source.sum(ActionKind.Lifesteal) / 100
        if (steal > 0) {
            steal += (source.passive(PassiveKind.LowHpLifesteal) * (source.maxHp - source.hp) / source.maxHp).toInt()
            heal(source, source, dealt * steal / 100)
        }
        return !target.alive
    }

    /** 앞줄을 노린 타격 하나를 [aimed] 편의 분신이 대신 맞았으면 true. 앞줄이 없으면 누구를 노려도 대신 맞음. */
    private fun decoyed(aimed: Fighter): Boolean {
        val team = allies(aimed)
        if (aimed.row != Row.Front && team.any { it.row == Row.Front }) return false
        for (ally in team) {
            val decoy = ally.statuses.firstOrNull { it.decoys > 0 } ?: continue
            decoy.decoys--
            log(EventKind.Status, aimed, ally, decoy.kind.ordinal.toLong())
            return true
        }
        return false
    }

    private fun bonusAgainst(
        source: Fighter,
        target: Fighter,
        area: Boolean,
    ): Int {
        var bonus = 0
        if (target.boss) bonus += source.passive(PassiveKind.BossDamage)
        if (area) bonus += source.passive(PassiveKind.AreaDamage)
        if (source.actions <= 1) bonus += source.passive(PassiveKind.FirstHit)
        val shelled = target.statuses.any { it.kind == ActionKind.Reflect && it.value == SHELL }
        if (target.shielded() || shelled) bonus += source.passive(PassiveKind.ShieldedFoe)
        if (target.hp * 10 <= target.maxHp * 3) bonus += source.passive(PassiveKind.Execute)
        if (target.downedUntil > tick) bonus += source.passive(PassiveKind.DownedBoss)
        if (target.has(ActionKind.Stun) || target.has(ActionKind.Delay)) {
            bonus += source.passive(PassiveKind.ControlledFoe)
        }
        if (foes(source).size >= 3) bonus += source.passive(PassiveKind.ManyFoes)
        val step = source.passive(PassiveKind.ActionSkill)
        if (step > 0) bonus += (step * source.actions).coerceAtMost(15)
        return bonus
    }

    private fun takenPercent(
        source: Fighter,
        target: Fighter,
    ): Int {
        var percent = target.sum(ActionKind.Taken) / 100 + target.unit.mods.taken
        if (target.unit.role == Role.Guard && target.row == Row.Front) percent += BattleTuning.GUARD_TAKEN
        if (target.row == Row.Front) percent -= target.passive(PassiveKind.FrontTaken)
        percent -=
            target.unit.passives.sumOf {
                if (it.kind == PassiveKind.EarlyTaken && tick <= it.limit) it.value else 0
            }
        percent -= target.low(PassiveKind.LowHpTaken)
        if (elementPercent(source.element, target.element) > 100) {
            percent -= target.passive(PassiveKind.WeakElementTaken)
        }
        if (target.shielded()) percent -= allies(target).sumOf { it.passive(PassiveKind.ShieldedTaken) }
        if (target.has(ActionKind.Burn)) percent += allies(source).sumOf { it.passive(PassiveKind.BurnedTaken) }
        if (source.has(ActionKind.Burn) || source.has(ActionKind.Dot) || source.has(ActionKind.Bleed)) {
            percent -= allies(target).sumOf { it.passive(PassiveKind.DottedFoeWeak) }
        }
        if (target.downedUntil > tick) percent += BattleTuning.DOWN_TAKEN - 100
        return percent
    }

    private fun react(
        source: Fighter,
        target: Fighter,
        dealt: Long,
        reflect: Status?,
    ) {
        if (reflect != null && reflect.value != SHELL && dealt > 0) {
            if (reflect.charges > 0) reflect.charges--
            val struck = if (reflect.kind == ActionKind.ReflectAll) foes(target) else listOf(source)
            struck.forEach { hurt(target, it, dealt * reflect.value / 10_000) }
        }
        for (reaction in target.reactions.toList()) {
            if (!source.alive) return
            val action = reaction.action
            when (action.kind) {
                ActionKind.Damage -> {
                    hurt(target, source, attackOf(target) * action.value / 10_000)
                }

                ActionKind.Burn -> {
                    addStatus(target, source, action.kind, BattleTuning.BURN_BP, 30)
                }

                ActionKind.Bleed -> {
                    addStatus(target, source, action.kind, BattleTuning.BLEED_BP, 30)
                }

                ActionKind.Stun -> {
                    if (!source.boss) addStatus(target, source, action.kind, 0, action.ticks)
                    target.reactions.remove(reaction)
                }

                ActionKind.Interval -> {
                    addStatus(target, source, action.kind, action.value, 30)
                }

                else -> {}
            }
        }
        val counter = target.passive(PassiveKind.Counter)
        if (counter > 0 && target.alive && source.alive && tick >= target.counterAt) {
            target.counterAt = tick + 2 * BattleTuning.TICKS_PER_SECOND
            hurt(target, source, attackOf(target) * counter / 100)
        }
    }

    private fun hurt(
        source: Fighter,
        target: Fighter,
        damage: Long,
    ): Long {
        if (!target.alive || damage <= 0) return 0
        val halved = if (target.shrugged) 0 else target.passive(PassiveKind.FirstHitTaken)
        target.shrugged = true
        val dealt = damage * (100 - halved) / 100
        log(EventKind.Damage, source, target, dealt)
        var left = dealt
        for (shield in target.shields.toList()) {
            val used = minOf(shield.amount, left)
            shield.amount -= used
            left -= used
            if (shield.amount == 0L) {
                target.shields.remove(shield)
                shield.onBreak.forEach { apply(shield.source, EMPTY, it, targets(shield.source, it, null), 100, 0) }
                val burst = shield.source.passive(PassiveKind.ShieldBurst)
                if (burst >
                    0
                ) {
                    foes(shield.source).forEach { hurt(shield.source, it, attackOf(shield.source) * burst / 100) }
                }
            }
            if (left == 0L) break
        }
        val lost = minOf(left, target.hp)
        target.hp -= lost
        if (!target.alive) down(source, target)
        return dealt
    }

    private fun down(
        source: Fighter,
        target: Fighter,
    ) {
        target.charging = -1
        target.shields.clear()
        log(EventKind.Down, source, target)
        for (ally in allies(source)) {
            val boost = ally.passive(PassiveKind.KillAttack)
            if (boost > 0 && source.side != target.side) ally.stacked = (ally.stacked + boost).coerceAtMost(15)
        }
        allies(target).forEach { it.mourning = it.passive(PassiveKind.AllyDownAttack) }
        rise(target)
    }

    private fun rise(target: Fighter) {
        val enemy = rules.enemyRevive && target.side == Side.Enemy && !target.revived
        val pet = rules.petRevive && target.side == Side.Ally && target.unit.kind == UnitKind.Pet && !petRevived
        if (!enemy && !pet) return
        if (pet) petRevived = true
        target.revived = true
        target.hp = (target.maxHp * BattleTuning.RISE_PERCENT / 100).coerceAtLeast(1)
        target.statuses.clear()
        target.next = tick + interval(target)
        log(EventKind.Revive, target, target, target.hp)
    }

    private fun result(winner: Side): BattleResult {
        val allies =
            fighters.filter { it.side == Side.Ally }.associate {
                it.unit.id to Vitals((it.hp * 10_000 / it.maxHp).toInt(), it.energy)
            }
        return BattleResult(winner, tick, events, if (winner == Side.Ally) null else reason(), allies)
    }

    private fun reason(): DefeatReason {
        val boss = fighters.firstOrNull { it.side == Side.Enemy && it.boss }
        val team = fighters.filter { it.side == Side.Ally }
        val enemy = fighters.filter { it.side == Side.Enemy }
        val resisted = team.count { a -> enemy.any { elementPercent(a.element, it.element) == BattleTuning.WEAK } }

        fun of(
            code: DefeatCode,
            vararg values: Pair<String, String>,
        ) = DefeatReason(code, values.toMap())
        return when {
            boss != null && bossHealed * 10 > boss.maxHp -> of(DefeatCode.BossHealed, "boss" to boss.unit.id)
            boss != null && bigHit && team.none { it.alive } -> of(DefeatCode.BigSkill, "boss" to boss.unit.id)
            tick >= limit -> of(DefeatCode.TimeUp, "seconds" to "${limit / BattleTuning.TICKS_PER_SECOND}")
            resisted * 2 > team.size -> of(DefeatCode.Element, "count" to "$resisted")
            team.none { it.unit.role == Role.Healer } -> of(DefeatCode.NoHealer)
            else -> of(DefeatCode.Weak)
        }
    }

    private companion object {
        val EMPTY = Skill("", emptyList())
    }
}
