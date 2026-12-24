package dawn.core.battle

import dawn.core.world.WorldRandom

internal const val PER_DIFFICULTY = 120
private const val SHADOW_GATE = 1
private const val REGION = 20
internal const val SCALE = 1_000_000L

/** 마지막 스테이지. */
const val LAST_STAGE = 480

private val lands =
    listOf(
        "속삭이는 숲" to Element.Forest,
        "수정 협곡" to Element.Crystal,
        "잿빛 화산" to Element.Flame,
        "가라앉은 왕도" to Element.Thunder,
        "서리 성채" to Element.Wind,
        "밤의 성" to null,
    )

/** 1스테이지를 1,000,000으로 둔 [stage]의 적 배율. */
fun enemyScale(stage: Int): Long {
    var scale = SCALE
    for (s in 2..stage) scale = scale * BattleTuning.growth[(s - 1) / PER_DIFFICULTY] / 1000
    return scale
}

internal fun enemy(
    id: String,
    role: Role,
    element: Element,
    scale: Long,
    rank: Long,
    skills: List<Skill>,
    kind: UnitKind = UnitKind.Monster,
    art: String? = null,
): BattleUnit {
    val boss = kind == UnitKind.Boss
    val hp = BattleTuning.ENEMY_HP * scale / SCALE * rank / 100 * if (boss) BattleTuning.BOSS_HP else 1
    val attack = BattleTuning.ENEMY_ATTACK * scale / SCALE * rank / 100
    return BattleUnit(
        id = id,
        side = Side.Enemy,
        row = if (role == Role.Guard || boss) Row.Front else Row.Back,
        kind = kind,
        role = role,
        element = element,
        stats = Stats(hp, if (boss) attack * BattleTuning.BOSS_ATTACK_PERCENT / 100 else attack),
        skills = skills,
        art = art,
    )
}

/**
 * [stage](1~480)의 적. 같은 [seed]면 같은 편성.
 *
 * [week]는 매주 바뀌는 밤의 성 보스의 속성을 정하는 주 번호.
 */
fun BattleContent.stageEnemies(
    stage: Int,
    seed: Long,
    week: Int,
): List<BattleUnit> {
    require(stage in 1..LAST_STAGE)
    val difficulty = (stage - 1) / PER_DIFFICULTY
    val local = (stage - 1) % PER_DIFFICULTY
    val land = local / REGION
    val step = local % REGION + 1
    val scale = enemyScale(stage)
    val random = WorldRandom(seed, "stage$stage")
    val element = lands[land].second ?: Element.entries[week.mod(Element.entries.size)]
    if (step == REGION / 2) {
        val kit = midBosses[land]
        val skills = (if (difficulty >= 1) kit.phase else emptyList()) + kit.skills
        val rank = BattleTuning.MID_RANK
        return listOf(enemy(kit.name, Role.Attack, element, scale, rank, skills, UnitKind.Boss, kit.art))
    }
    if (step == REGION) {
        val kit = landBosses[land]
        val borrowed =
            if (difficulty < 3) {
                emptyList()
            } else {
                val trait = random.pick(landBosses.filter { it !== kit }.flatMap { it.borrowable })
                val every = if (trait.cooldown == 0) BattleTuning.BOSS_SKILL_COOLDOWN else trait.cooldown
                listOf(trait.copy(cooldown = every * BattleTuning.HELL_TRAIT_COOLDOWN / 100))
            }
        val rank = if (difficulty < 3) BattleTuning.BOSS_RANK else BattleTuning.HELL_BOSS_RANK
        return listOf(
            enemy(kit.name, Role.Attack, element, scale, rank, kit.skills + borrowed, UnitKind.Boss, kit.art),
        )
    }
    val here = beasts.values.filter { it.land == lands[land].first }
    val count =
        if (stage < 5) {
            1
        } else if (stage < 15) {
            2
        } else {
            3
        }
    val elite = step == 5 || step == 15
    return List(count) { i ->
        val leads = elite && i == 0
        val beast = random.pick(here.filter { it.elite == leads })
        val trait =
            if (leads && difficulty >= 2) {
                listOf(random.pick(eliteTraits))
            } else {
                emptyList()
            }
        val rank = if (leads) BattleTuning.ELITE_RANK else 100L
        enemy("${beast.key}-$i", beast.role, beast.element, scale, rank, trait + beast.skills.asReversed())
    }
}

/**
 * 밤의 왕좌의 [gate](0~2) 관문. 세기는 그 [difficulty](0~3) 마지막 스테이지의 1.6배.
 *
 * 둘째 관문은 [seed]로 고른 지역 보스 셋의 특징을 하나씩 빌림.
 */
fun BattleContent.belmor(
    difficulty: Int,
    gate: Int,
    seed: Long,
): List<BattleUnit> {
    val kit = gates[gate]
    val random = WorldRandom(seed, "belmor$gate")
    val pool = landBosses.toMutableList()
    val shadows =
        if (gate == SHADOW_GATE) {
            List(3) { random.pick(pool.removeAt(random.below(pool.size)).borrowable) }
        } else {
            emptyList()
        }
    val skills = if (shadows.isEmpty()) kit.skills else kit.skills.drop(1) + shadows
    val scale = enemyScale((difficulty + 1) * PER_DIFFICULTY)
    return listOf(
        enemy(kit.name, Role.Attack, Element.Flame, scale, BattleTuning.BELMOR_RANK, skills, UnitKind.Boss, kit.art),
    )
}
