package dawn.core.battle

import dawn.core.world.Land
import dawn.core.world.WorldRandom
import kotlinx.serialization.Serializable

private const val TOWER_GROWTH = 106
private const val ABYSS_GROWTH = 103
private const val ABYSS_CAP = SCALE * 1_000_000_000
private const val FOES = 3

/** 별의 탑의 마지막 층. */
const val TOP_FLOOR = 100

/** 탑의 시련. */
enum class Trial { HalfHeal, Mirror, TwoElements, SealedHero, Giant, ShortLimit, Revival }

/** 규칙이 붙은 전투 하나. [allies]는 시련이 막은 기술을 뺀 편성. */
@Serializable
data class Encounter(
    val allies: List<BattleUnit>,
    val enemies: List<BattleUnit>,
    val rules: BattleRules,
    val trials: List<Trial>,
) {
    /** 이 규칙으로 싸운 결과. */
    fun fight(seed: Long): BattleResult = fight(allies, enemies, seed, rules)
}

private fun compound(
    percent: Int,
    steps: Int,
): Long {
    var scale = SCALE
    repeat(steps) { scale = scale * percent / 100 }
    return scale
}

private fun trialsOf(floor: Int): List<Trial> {
    val band = (floor - 1) / 10
    val all = Trial.entries
    return when {
        floor == TOP_FLOOR -> listOf(Trial.HalfHeal, Trial.SealedHero)
        band == 0 -> emptyList()
        band <= all.size -> listOf(all[band - 1])
        band == 8 -> listOf(all[floor % all.size], all[(floor + 3) % all.size])
        else -> listOf(all[(floor - 1) % 10 % all.size], all[((floor - 1) % 10 + 2) % all.size]).take(1 + floor % 2)
    }
}

/** [floor](1~100)의 전투. [team]과 [seed]가 같으면 같은 전투. */
fun BattleContent.towerFloor(
    floor: Int,
    team: List<BattleUnit>,
    seed: Long,
): Encounter {
    require(floor in 1..TOP_FLOOR)
    val random = WorldRandom(seed, "tower$floor")
    val trials = trialsOf(floor)
    val scale = compound(TOWER_GROWTH, floor)
    val elements = Element.entries.toMutableList()
    val allowed = List(2) { elements.removeAt(random.below(elements.size)) }
    val allies =
        team.map { unit ->
            val sealedHero = Trial.SealedHero in trials && unit.kind == UnitKind.Hero
            val storm = Trial.TwoElements in trials && unit.kind != UnitKind.Hero && unit.element !in allowed
            if (sealedHero || storm) unit.copy(skills = emptyList()) else unit
        }
    val guardian = floor % 10 == 0
    val roles =
        when {
            Trial.Mirror in trials -> team.map { it.role }
            Trial.Giant in trials -> listOf(Role.Guard)
            else -> List(FOES) { null }
        }
    val enemies =
        if (guardian) {
            val kit = guardians[floor / 10 - 1]
            val element = random.pick(Element.entries)
            val rank = BattleTuning.MID_RANK
            listOf(enemy(kit.name, Role.Attack, element, scale, rank, kit.skills, UnitKind.Boss, kit.art))
        } else {
            roles.mapIndexed { i, role ->
                val beast = random.pick(beasts.values.filter { role == null || it.role == role })
                val rank = if (Trial.Giant in trials) BattleTuning.GIANT_RANK else 100L
                enemy("${beast.key}-$i", beast.role, beast.element, scale, rank, beast.skills.asReversed())
            }
        }
    val rules =
        BattleRules(
            timeLimit = if (Trial.ShortLimit in trials) BattleTuning.SHORT_LIMIT else null,
            allyHealPercent = if (Trial.HalfHeal in trials) 50 else 100,
            enemyRevive = Trial.Revival in trials,
        )
    return Encounter(allies, enemies, rules, trials)
}

/** [dungeon]번 던전의 보스. [level]은 난이도 0~3이고 세기는 그 난이도의 가운데 스테이지. */
fun BattleContent.dungeonEnemies(
    dungeon: Int,
    level: Int,
): List<BattleUnit> {
    val kit = dungeonBosses[dungeon]
    val scale = enemyScale(level * PER_DIFFICULTY + PER_DIFFICULTY / 2)
    return listOf(
        enemy(
            kit.name,
            Role.Attack,
            Element.Crystal,
            scale,
            BattleTuning.BOSS_RANK,
            kit.skills,
            UnitKind.Boss,
            kit.art,
        ),
    )
}

/** 심연의 [depth](1부터)층. 다섯 층마다 다른 보스의 특징 둘을 빌린 보스. */
fun BattleContent.abyssEnemies(
    depth: Int,
    seed: Long,
): List<BattleUnit> {
    require(depth >= 1)
    val random = WorldRandom(seed, "abyss$depth")
    var scale = enemyScale(LAST_STAGE)
    repeat(depth) { scale = minOf(ABYSS_CAP, scale * ABYSS_GROWTH / 100) }
    if (depth % 5 == 0) {
        val kit = random.pick(midBosses + landBosses)
        val pool = landBosses.filter { it !== kit }.flatMap { it.borrowable }.toMutableList()
        val borrowed = List(2) { pool.removeAt(random.below(pool.size)) }
        val element = random.pick(Element.entries)
        val skills = kit.skills + borrowed
        val rank = BattleTuning.BOSS_RANK
        return listOf(enemy(kit.name, Role.Attack, element, scale, rank, skills, UnitKind.Boss, kit.art))
    }
    return List(FOES) { i ->
        val beast = random.pick(beasts.values.toList())
        val skills = listOf(random.pick(eliteTraits)) + beast.skills.asReversed()
        enemy("${beast.key}-$i", beast.role, beast.element, scale, BattleTuning.ELITE_RANK, skills)
    }
}

private fun LandTemplates.kit(
    name: String,
    biome: String,
    boss: Boolean,
    random: WorldRandom,
): BossKit {
    val prefixes = words.getValue(biome)

    fun take(
        from: List<Skill>,
        count: Int,
    ): List<Skill> {
        val pool = from.toMutableList()
        return List(count) {
            val skill = pool.removeAt(random.below(pool.size))
            skill.copy(name = "${random.pick(prefixes)} ${skill.name}")
        }
    }
    val skills = take(normal, 2) + take(big, 1) + if (boss) take(phase, 1) else emptyList()
    return BossKit(name, skills, emptyList())
}

/**
 * 새 땅 [land]의 [step](1~20) 적. 세기는 땅이 열릴 때의 스테이지.
 *
 * 직접 쓴 땅의 보스는 정해진 기술, 만든 땅의 보스는 [seed]와 땅 id로 고른 틀.
 * 만든 땅의 보스 그림은 같은 지형의 지역 보스.
 */
fun BattleContent.landEnemies(
    land: Land,
    step: Int,
    seed: Long,
): List<BattleUnit> {
    val random = WorldRandom(seed, "land${land.id}$step")
    val scale = enemyScale(land.stage.coerceIn(1, LAST_STAGE))
    val element = random.pick(Element.entries)
    if (step % 10 == 0) {
        val boss = step % 20 == 0
        val name = if (boss) land.boss else land.midBoss
        val kit =
            writtenBosses[name]
                ?: landTemplates.kit(name, land.biome, boss, WorldRandom(seed, "kit${land.id}$step"))
        val rank = if (boss) BattleTuning.BOSS_RANK else BattleTuning.MID_RANK
        val art = kit.art.ifEmpty { "${if (boss) "land" else "mid"}-${land.scene}" }
        return listOf(enemy(name, Role.Attack, element, scale, rank, kit.skills, UnitKind.Boss, art))
    }
    return List(FOES) { i ->
        val beast = random.pick(beasts.values.toList())
        enemy("${beast.key}-$i", beast.role, beast.element, scale, 100, beast.skills.asReversed())
    }
}
