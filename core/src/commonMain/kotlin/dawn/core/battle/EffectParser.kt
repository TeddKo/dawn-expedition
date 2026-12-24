package dawn.core.battle

import dawn.core.battle.ActionKind as K
import dawn.core.battle.Target as T

private const val TICKS = BattleTuning.TICKS_PER_SECOND

private val flavor =
    listOf(
        ". 화상과 회복 감소로 줄일 수 있음",
        ". 보호막으로 견딤",
        ". 집중 치유로 견딤",
        ". 해로운 효과 제거로 풀림",
        ". 무력화하면 취소",
        "일곱 빛줄기로 ",
        "솔방울이 쏟아져 ",
        "썩은 묘목 셋이 솟아 ",
        "3초 동안 기를 모아 ",
        "1초 뒤 같은 자리를 다시 베어 ",
        "약점을 드러내 ",
        "지나간 ",
        "작은 정령이 ",
        "적 속성에 강한 정령이 ",
        "다음 공격으로 ",
        "막은 피해로 ",
        "시작할 때 ",
        "맞을 때마다 ",
        "별이 하나씩 켜지며 ",
        "벨모어는 ",
        ", 그림자가 앞을 막음",
        "그 아군이 ",
        "맞은 적은 ",
        "각각 ",
        "점찍어 ",
        "타는 돌이 떨어져 ",
        "별조각이 튄 자리에 ",
    )

private val own =
    listOf(
        "체력 비율이 가장 낮은 아군" to T.AllyWeakest,
        "체력이 가장 낮은 아군 둘을" to T.AllyWeakestTwo,
        "체력이 가장 낮은 아군을" to T.AllyWeakest,
        "체력이 가장 낮은 아군에게" to T.AllyWeakest,
        "체력이 가장 낮은 아군" to T.AllyWeakest,
        "체력 낮은 둘을" to T.AllyWeakestTwo,
        "다음으로 낮은 아군" to T.AllyNext,
        "아군 둘에게" to T.AllyTwo,
        "아군 둘을" to T.AllyTwo,
        "아군 하나에" to T.AllyWeakest,
        "아군 하나를" to T.AllyWeakest,
        "아군 하나" to T.AllyWeakest,
        "팀 전체에" to T.AllyAll,
        "팀 전체" to T.AllyAll,
        "팀에게" to T.AllyAll,
        "팀에" to T.AllyAll,
        "팀의" to T.AllyAll,
        "팀" to T.AllyAll,
        "앞줄에" to T.AllyFront,
        "앞줄은" to T.AllyFront,
        "앞줄" to T.AllyFront,
        "뒷줄에" to T.AllyBack,
    )

private val foes =
    listOf(
        "적 모두에게" to T.FoeAll,
        "적 모두의" to T.FoeAll,
        "모든 적에게" to T.FoeAll,
        "모든 적을" to T.FoeAll,
        "모든 적" to T.FoeAll,
        "적 앞줄에게" to T.FoeFront,
        "적 앞줄에" to T.FoeFront,
        "적 앞줄을" to T.FoeFront,
        "적 앞줄의" to T.FoeFront,
        "적 앞줄" to T.FoeFront,
        "적 뒷줄 하나에게" to T.FoeBackOne,
        "적 뒷줄 하나에" to T.FoeBackOne,
        "적 뒷줄부터 차례로" to T.FoeBack,
        "적 뒷줄에" to T.FoeBack,
        "관통 대상에게" to T.FoePierce,
        "체력 비율이 가장 낮은 적에게" to T.FoeWeakest,
        "체력이 가장 낮은 적에게" to T.FoeWeakest,
        "무작위 적에게" to T.FoeRandom,
        "떨어진 자리의 옆 적에게" to T.FoeSide,
        "옆 적 모두에게" to T.FoeSideAll,
        "옆 적에게 감전" to T.FoeSide,
        "옆 적에게" to T.FoeSide,
        "옆 적" to T.FoeSide,
        "다음 적에게" to T.FoeSide,
        "적 둘의" to T.FoeTwo,
        "적 둘을" to T.FoeTwo,
        "적 하나에게" to T.FoeOne,
        "적 하나에" to T.FoeOne,
        "적 하나를" to T.FoeOne,
        "적 하나의" to T.FoeOne,
        "하나에" to T.FoeOne,
        "하나를" to T.FoeOne,
        "첫 대상은" to T.FoeOne,
        "대상의" to T.FoeOne,
        "대상" to T.FoeOne,
        "그 적의" to T.FoeOne,
        "묶인 적은" to T.FoeOne,
        "때린 적에게" to T.Attacker,
        "때린 적은" to T.Attacker,
        "때린 적" to T.Attacker,
        "적에게" to T.FoeAll,
        "적의" to T.FoeAll,
        "적" to T.FoeAll,
        "자신에게" to T.Self,
        "자신" to T.Self,
    )

private val bossSide =
    listOf(
        "같은 속성 환수의" to T.FoeSameElement,
        "원정대장의" to T.FoeHeroes,
        "우리 팀의" to T.FoeAll,
        "허락되지 않은 속성 하나에" to T.FoeOne,
        "체력이 가장 낮은 아군에게" to T.FoeWeakest,
        "무작위 아군에게" to T.FoeRandom,
        "아군 둘에게" to T.FoeTwo,
        "아군 둘이" to T.FoeTwo,
        "아군 하나의" to T.FoeOne,
        "아군 하나를" to T.FoeOne,
        "팀 전체에" to T.FoeAll,
        "팀 전체의" to T.FoeAll,
        "팀 전체" to T.FoeAll,
        "팀 공격" to T.FoeAll,
        "하나에" to T.FoeOne,
        "하나를" to T.FoeOne,
        "앞줄" to T.FoeFront,
        "뒷줄 하나에" to T.FoeBackOne,
        "뒷줄 하나를" to T.FoeBackOne,
        "뒷줄을" to T.FoeBack,
        "뒷줄에" to T.FoeBack,
        "앞줄에" to T.FoeFront,
        "앞줄은" to T.FoeFront,
        "자신에게" to T.Self,
        "팀" to T.Self,
        "때린 적에게" to T.Attacker,
        "때린 적" to T.Attacker,
    )

private val byLength = { list: List<Pair<String, T>> -> list.sortedByDescending { it.first.length } }
private val friendTargets = byLength(own + foes + ("원정대장의" to T.FoeHeroes))
private val bossTargets = byLength(bossSide)

private const val NUM = """(\d+(?:\.\d+)?)"""

private fun bp(text: String): Int {
    val parts = text.removePrefix("+").split('.')
    val whole = parts[0].removePrefix("-").toInt() * 100
    val cents =
        parts
            .getOrNull(1)
            ?.padEnd(2, '0')
            ?.take(2)
            ?.toInt() ?: 0
    return if (parts[0].startsWith("-")) -(whole + cents) else whole + cents
}

private fun ticksOf(seconds: String): Int = bp(seconds) * TICKS / 100

private class Rule(
    pattern: String,
    val build: (List<String>) -> Action,
) {
    val regex = Regex(pattern)
}

private fun rule(
    pattern: String,
    build: (List<String>) -> Action,
) = Rule(pattern, build)

private fun of(
    kind: K,
    value: Int = 0,
    ticks: Int = 0,
    times: Int = 1,
    target: T = T.Self,
) = Action(kind, target, value, ticks, times)

private const val DECOY_HITS = 3

private fun summon(
    percent: Int,
    hits: Int,
) = of(K.Summon, percent * 100, times = hits)

private val rules =
    listOf(
        rule("""(?:공격력 )?$NUM% 피해를 두 박자로 나눠 줌""") { of(K.Damage, bp(it[1]) / 2, times = 2) },
        rule("""(?:공격력 )?$NUM%(?:의)? (?:피해|낙뢰)(?:를)?(?: (\d+)번)?(?:를 주)?""") {
            of(K.Damage, bp(it[1]), times = it[2].toIntOrNull() ?: 1)
        },
        rule("""초당 (?:공격력 )?$NUM% (?:지속 )?(?:피해|화상)""") { of(K.Dot, bp(it[1])) },
        rule("""(보호막이 남아 있으면 )?(?:1초마다 |초당 )(?:체력 )?$NUM% (?:더 )?회복""") {
            of(K.Regen, bp(it[2])).copy(whileShielded = it[1].isNotEmpty())
        },
        rule("""(?:체력 )?$NUM%(?:씩)? ?회복(?:하)?""") { of(K.Heal, bp(it[1])) },
        rule("""화상""") { of(K.Burn) },
        rule("""출혈""") { of(K.Bleed) },
        rule("""회복 감소""") { of(K.HealCut, 5000) },
        rule("""회복 -$NUM%""") { of(K.HealCut, bp(it[1])) },
        rule("""(?:최대 체력 )?$NUM% 보호막""") { of(K.Shield, bp(it[1])) },
        rule("""(?:최대 체력 )?보호막 $NUM%(?:씩)?""") { of(K.Shield, bp(it[1])) },
        rule("""(?:받는 )?피해 ([+-]\d+)%""") { of(K.Taken, bp(it[1])) },
        rule("""분신이 함께 공격해 피해 \+$NUM%""") { summon(bp(it[1]) / 100, 1) },
        rule("""공격 ([+-]\d+)%""") { of(K.Attack, bp(it[1])) },
        rule("""행동 간격 ([+-]\d+)%""") { of(K.Interval, bp(it[1])) },
        rule("""치명타 \+$NUM%""") { of(K.Crit, bp(it[1])) },
        rule("""회피(?: $NUM%)?""") { of(K.Evade, if (it[1].isEmpty()) 5000 else bp(it[1])) },
        rule("""공격 $NUM% 빗나감""") { of(K.Miss, bp(it[1]), target = T.FoeAll) },
        rule("""(?:앞줄 )?무력화 (\d+)""") { of(K.Stagger, it[1].toInt()) },
        rule("""무력화 수치 크게 감소""") { of(K.Stagger, BattleTuning.BIG_STAGGER) },
        rule("""(보호막이 남아 있으면 )?무력화 수치 회복""") {
            of(K.StaggerRestore, BattleTuning.STAGGER_RESTORE).copy(whileShielded = it[1].isNotEmpty())
        },
        rule("""${NUM}초 (?:묶음?|멈춤|재움|얼림|가둠|주춤)""") { of(K.Stun, ticks = ticksOf(it[1])) },
        rule("""(?:행동 )?${NUM}초 늦춤""") { of(K.Delay, ticks = ticksOf(it[1])) },
        rule("""이어서 ${NUM}초 늦춤""") { of(K.Interval, BattleTuning.SLOW_BP, ticksOf(it[1])) },
        rule("""(?:해로운 효과 )?(?:(하나|둘|모두) )?제거(?:와)?""") {
            of(K.Cleanse, times = mapOf("하나" to 1, "둘" to 2)[it[1]] ?: 99)
        },
        rule("""해로운 효과(?: (하나|둘|모두))? 제거""") {
            of(K.Cleanse, times = mapOf("하나" to 1, "둘" to 2)[it[1]] ?: 99)
        },
        rule("""화상 제거""") { of(K.Cleanse, times = 1) },
        rule("""(?:새 해로운 효과를 막음|화상 면역)""") { of(K.Immune) },
        rule("""(?:이로운 효과(?:를)? 하나(?:씩)? ?(?:제거|빼앗))""") { of(K.Purge, times = 1, target = T.FoeOne) },
        rule("""보호막(?:을)? ?(?:없애|제거|무시)(?:고)?""") { of(K.ShieldBreak, target = T.FoeOne) },
        rule("""신성력 (\d+)(?: 회복)?""") { of(K.Energy, it[1].toInt()) },
        rule("""부하 셋을 불러 함께 싸움""") { summon(35, 3) },
        rule("""보호막을 걷어 냄""") { of(K.ShieldBreak, target = T.FoeAll) },
        rule("""신성력 (\d+) 감소""") { of(K.Energy, -it[1].toInt()) },
        rule("""재사용 대기 절반""") { of(K.ResetOnKill) },
        rule("""받은 (?:근접 )?피해의 $NUM%를 (되돌림|적 모두에게)""") {
            of(if (it[2] == "되돌림") K.Reflect else K.ReflectAll, bp(it[1]))
        },
        rule("""처음 받는 공격을 되돌림""") { of(K.Reflect, 10_000, times = 0) },
        rule("""준 피해의 $NUM%만큼 회복""") { of(K.Lifesteal, bp(it[1])) },
        rule("""회복한 양만큼 적 하나에게 피해""") { of(K.DrainDamage, target = T.FoeOne) },
        rule("""공격력이 낮은 타격은 껍질에 막혀 피해 -60%""") { of(K.Reflect, SHELL) },
        rule("""(?:뒷줄|팀) 대신 맞""") { of(K.Guard) },
        rule("""(?:적의 공격을 자신에게 끌|(?:모든 )?(?:적을 )?도발(?:하)?)""") { of(K.Taunt) },
        rule("""(?:전투당 한 번 )?쓰러진 (?:아군|부하) 하나를 체력 $NUM%로 일으킴""") {
            of(K.Revive, bp(it[1]), target = T.AllyAll)
        },
        rule("""(?:자기 )?체력 $NUM%(?:를 바쳐| 소모)""") { of(K.SelfCost, bp(it[1])) },
        rule("""${NUM}초 숨기(?:기)?""") { of(K.Hide, ticks = ticksOf(it[1])) },
        rule("""몸을 감추""") { of(K.Hide) },
        rule("""모든 환수가 고유 기술을 즉시 $NUM% 효과로 사용""") { of(K.Command, bp(it[1]), target = T.AllyAll) },
        rule("""(?:스킬|고유 기술)을 막음""") { of(K.Seal, target = T.FoeOne) },
        rule("""스킬 재사용을 처음부터 다시 셈""") { of(K.ResetCooldown, target = T.FoeHeroes) },
        rule("""속성을 바꾸""") { of(K.ElementShift) },
        rule("""분신 둘을 만들어 함께 공격""") { summon(35, 2) },
        rule("""(?:익사한 )?그림자 둘을 불러냄""") { summon(40, 2) },
        rule("""메인 환수를 그림자로 베껴 함께 싸우게 함""") { summon(80, 1) },
        rule("""지역 보스 셋의 그림자가 차례로 나온 특징 하나씩을 씀""") { summon(30, 3) },
        rule("""역할을 본뜬 그림자를 세움""") { summon(40, 2) },
        rule("""해골 병사가 앞줄에서 대신 맞고 싸움""") { summon(60, 1).copy(max = DECOY_HITS) },
        rule("""(?:앞으로 끌어냄)""") { of(K.Pull, target = T.FoeBack) },
        rule("""(?:뒤로 밀침|자리를 바꿈)""") { of(K.Delay, ticks = BattleTuning.PUSH_TICKS, target = T.FoeOne) },
    )

private val offensive =
    setOf(K.Damage, K.Dot, K.Burn, K.Bleed, K.HealCut, K.Stun, K.Delay, K.Stagger, K.Purge, K.ShieldBreak, K.Miss)

private fun Action.harmful(): Boolean =
    ((kind == K.Interval || kind == K.Taken) && value > 0) || ((kind == K.Attack || kind == K.Energy) && value < 0)

private val timed =
    setOf(
        K.Attack,
        K.Taken,
        K.Interval,
        K.Crit,
        K.Evade,
        K.Miss,
        K.HealCut,
        K.Reflect,
        K.ReflectAll,
        K.Lifesteal,
        K.Guard,
        K.Taunt,
        K.StaggerRestore,
    )

private val splitter =
    Regex("""(?<=[^ ]), |(?<!효)[와과] (?=[^ ])|(?<=묶|회복하|바꾸|빼앗|감추|피해를 주|없애|도발하|끌)고 |(?<=대신 맞)고 (?!싸움)|(?<=를 바쳐) """)

private fun passiveRule(
    pattern: String,
    kind: PassiveKind,
    limit: Int = 0,
) = Triple(Regex(pattern), kind, limit)

private val passiveRules =
    listOf(
        passiveRule("""앞줄에 섰을 때 받는 피해 -(\d+)%""", PassiveKind.FrontTaken),
        passiveRule("""전투 첫 10초 동안 받는 피해 -(\d+)%""", PassiveKind.EarlyTaken, 10 * TICKS),
        passiveRule("""체력 50% 이하에서 공격 \+(\d+)%""", PassiveKind.LowHpAttack, 50),
        passiveRule("""뒷줄에 섰을 때 공격 \+(\d+)%""", PassiveKind.BackAttack),
        passiveRule("""전투 첫 공격 피해 \+(\d+)%""", PassiveKind.FirstHit),
        passiveRule("""보스에게 주는 피해 \+(\d+)%""", PassiveKind.BossDamage),
        passiveRule("""광역 공격 피해 \+(\d+)%""", PassiveKind.AreaDamage),
        passiveRule("""지속 피해 \+(\d+)%""", PassiveKind.DotDamage),
        passiveRule("""팀의 회복량 \+(\d+)%""", PassiveKind.TeamHeal),
        passiveRule("""전투 시작 때 팀에 최대 체력 (\d+)% 보호막""", PassiveKind.StartShield),
        passiveRule("""팀 행동 간격 -(\d+)%""", PassiveKind.TeamInterval),
        passiveRule("""환수의 고유 기술 효과 \+(\d+)%""", PassiveKind.PetSkill),
        passiveRule("""보호막이 있는 아군이 받는 피해 -(\d+)%""", PassiveKind.ShieldedTaken),
        passiveRule("""스킬을 쓰면 5초 동안 공격 \+(\d+)%""", PassiveKind.CastAttack, 5 * TICKS),
        passiveRule("""무력화 수치를 깎는 양 \+(\d+)%""", PassiveKind.StaggerDealt),
        passiveRule("""공격받으면 공격력 (\d+)% 반격\(2초에 한 번\)""", PassiveKind.Counter, 2 * TICKS),
        passiveRule("""체력이 낮을수록 흡수량 증가, 최대 \+(\d+)%""", PassiveKind.LowHpLifesteal),
        passiveRule("""보호막이나 껍질이 있는 적에게 주는 피해 \+(\d+)%""", PassiveKind.ShieldedFoe),
        passiveRule("""치명타 확률 \+(\d+)%""", PassiveKind.Crit),
        passiveRule("""행동 간격 -(\d+)%""", PassiveKind.Interval),
        passiveRule("""체력 30% 이하 적에게 주는 피해 \+(\d+)%""", PassiveKind.Execute, 30),
        passiveRule("""(\d+)% 확률로 공격을 피함""", PassiveKind.Evade),
        passiveRule("""쓰러진 보스에게 주는 피해 \+(\d+)%""", PassiveKind.DownedBoss),
        passiveRule("""행동할 때마다 다음 스킬 피해 \+(\d+)%, 최대 15%""", PassiveKind.ActionSkill, 15),
        passiveRule("""적이 셋 이상이면 스킬 피해 \+(\d+)%""", PassiveKind.ManyFoes, 3),
        passiveRule("""팀 스킬 재사용 시간 -(\d+)%""", PassiveKind.TeamCooldown),
        passiveRule("""지속 피해를 받는 적이 주는 피해 -(\d+)%""", PassiveKind.DottedFoeWeak),
        passiveRule("""적이 쓰러질 때마다 공격 \+(\d+)%, 최대 15%""", PassiveKind.KillAttack, 15),
        passiveRule("""회복량이 넘치면 절반이 보호막이 (?:됨)()""", PassiveKind.Overheal),
        passiveRule("""회복할 때마다 4초 동안 공격 \+(\d+)%""", PassiveKind.HealAttack, 4 * TICKS),
        passiveRule("""물약을 받은 아군이 받는 피해 -(\d+)%""", PassiveKind.PotionTaken, 4 * TICKS),
        passiveRule("""화상 입은 적이 받는 피해 \+(\d+)%""", PassiveKind.BurnedTaken),
        passiveRule("""25초가 지나면 팀 공격 \+(\d+)%""", PassiveKind.LateAttack, 25 * TICKS),
        passiveRule("""잠들거나 늦춰진 적에게 주는 피해 \+(\d+)%""", PassiveKind.ControlledFoe),
        passiveRule("""환수 셋의 속성이 모두 다르면 팀 공격 \+(\d+)%""", PassiveKind.MixedElements),
    )

/** 직업 효과와 지속 효과 문구의 해석. 모르는 문구면 예외. */
fun parsePassive(text: String): Passive {
    for ((regex, kind, limit) in passiveRules) {
        val match = regex.matchEntire(text) ?: continue
        return Passive(kind, match.groupValues[1].toIntOrNull() ?: 0, limit)
    }
    throw IllegalArgumentException("모르는 지속 효과: $text")
}

private class Clauses(
    val source: String,
    val foe: Boolean,
) {
    val actions = mutableListOf<Action>()
    var every = 0
    private var foeTarget = T.FoeOne
    private var ownTarget = T.Self
    private var duration = 0

    fun add(clause: String) {
        var text = clause.trim()
        Regex("""^${NUM}초마다 (?:다음 아군)?""").find(text)?.takeIf { !text.contains("회복") }?.let {
            every = ticksOf(it.groupValues[1])
            text = text.substring(it.range.last + 1)
        }
        if (text.isEmpty()) return
        val max = Regex("""최대 \+$NUM%""").matchEntire(text)
        val lasting = Regex("""${NUM}초""").matchEntire(text)
        val (named, rest) = target(text)
        val repeat = Regex("""$NUM%""").matchEntire(rest)
        when {
            max != null -> {
                amendLast { it.copy(max = bp(max.groupValues[1])) }
            }

            lasting != null -> {
                lasting(ticksOf(lasting.groupValues[1]))
            }

            repeat != null -> {
                actions += actions.last().copy(value = bp(repeat.groupValues[1]), target = named ?: ownTarget)
            }

            else -> {
                action(text)
            }
        }
    }

    private fun amendLast(change: (Action) -> Action) {
        actions[actions.lastIndex] = change(actions.last())
    }

    private fun lasting(ticks: Int) {
        actions.indices.forEach { if (actions[it].ticks == 0) actions[it] = actions[it].copy(ticks = ticks) }
    }

    private fun target(text: String): Pair<T?, String> {
        val table = if (foe) bossTargets else friendTargets
        val found = table.firstOrNull { text.startsWith(it.first + " ") } ?: return null to text
        val rest = if (found.first == "팀 공격") text.removePrefix("팀 ") else text.removePrefix(found.first).trim()
        return found.second to rest
    }

    private fun action(clause: String) {
        var text = clause
        var atEnd = 0
        var onKill = false
        var onBreak = false
        if (text.startsWith("끝날 때 ")) {
            atEnd = duration
            text = text.removePrefix("끝날 때 ")
        }
        if (text.startsWith("처치하면 ")) {
            onKill = true
            text = text.removePrefix("처치하면 ")
        }
        Regex("""^(?:깨지면|깨질 때) """).find(text)?.let {
            onBreak = true
            text = text.substring(it.range.last + 1)
        }
        var own = 0
        Regex("""^${NUM}초 (?=화상|출혈)""").find(text)?.let {
            own = ticksOf(it.groupValues[1])
            text = text.substring(it.range.last + 1)
        }
        var named: T? = null
        repeat(2) {
            Regex("""^${NUM}초 동안 """).find(text)?.let {
                own = ticksOf(it.groupValues[1])
                duration = own
                text = text.substring(it.range.last + 1)
            }
            val (found, rest) = target(text)
            if (found != null && rules.none { r -> r.regex.matches(text) }) {
                named = found
                text = rest
            }
        }
        Regex(""" ${NUM}초 동안""").find(text)?.let {
            own = ticksOf(it.groupValues[1])
            text = text.removeRange(it.range)
        }
        Regex("""${NUM}초 동안 """).find(text)?.let {
            own = ticksOf(it.groupValues[1])
            text = text.removeRange(it.range)
        }
        val plain = rules.firstOrNull { it.regex.matches(text) }
        if (plain == null) {
            Regex(""" ${NUM}초$""").find(text)?.let {
                own = ticksOf(it.groupValues[1])
                text = text.removeRange(it.range)
            }
        }
        val rule = plain ?: rules.firstOrNull { it.regex.matches(text) }
        requireNotNull(rule) { "모르는 효과: '$clause' ($source)" }
        val groups = checkNotNull(rule.regex.matchEntire(text)).groupValues
        val built = rule.build(groups)
        val target = resolve(built, named)
        var ticks = built.ticks.takeIf { it > 0 } ?: own
        if (ticks == 0 && built.kind in timed) ticks = duration
        actions += built.copy(target = target, ticks = ticks, onKill = onKill, onBreak = onBreak, atEnd = atEnd)
    }

    private fun resolve(
        built: Action,
        named: T?,
    ): T {
        if (built.kind in offensive || built.harmful()) {
            val target =
                when (named) {
                    null -> foeTarget
                    T.AllyFront -> T.FoeFront
                    T.AllyBack -> T.FoeBack
                    else -> named
                }
            if (target != T.Attacker && target != T.FoeSide && target != T.FoeSideAll) foeTarget = target
            return target
        }
        if (named == null) return if (built.target != T.Self) built.target else ownTarget
        if (built.kind == K.Taken && foe && named == T.FoeAll) return T.Self
        if (named.name.startsWith("Ally") || named == T.Self) ownTarget = named else foeTarget = named
        return named
    }
}

private const val DEFAULT_BUFF = 6 * TICKS

/** 스킬 효과 문구의 해석. 모르는 문구면 예외. [foe]는 보스의 시점. */
fun parseSkill(
    name: String,
    effect: String,
    cost: Int = 0,
    cooldownSeconds: Int = 0,
    telegraph: Boolean = false,
    below: Int = 0,
    foe: Boolean = false,
): Skill {
    var text = effect
    val boss = Regex("""\(보스는 ${NUM}초\)""").find(text)
    if (boss != null) text = text.removeRange(boss.range)
    text = text.replace("가장 가까운 적과 그 뒤의 적에게", "관통 대상에게").replace("차례로 나와 ", "차례로 나온 ")
    flavor.forEach { text = text.replace(it, "") }
    if (telegraph) text = text.replace(Regex("""^.*? 뒤 """), "")
    val clauses = Clauses(effect, foe)
    text.split(splitter).forEach(clauses::add)
    require(clauses.actions.isNotEmpty()) { "효과가 없음: $effect" }
    val actions =
        clauses.actions.map {
            val ticks = if (it.ticks == 0 && it.kind in timed) DEFAULT_BUFF else it.ticks
            val stunned = if (boss != null && it.kind == K.Stun) ticksOf(boss.groupValues[1]) else 0
            it.copy(ticks = ticks, bossTicks = stunned)
        }
    val cooldown = if (clauses.every > 0) clauses.every else cooldownSeconds * TICKS
    return Skill(name, actions, cost, cooldown, telegraph, below)
}
