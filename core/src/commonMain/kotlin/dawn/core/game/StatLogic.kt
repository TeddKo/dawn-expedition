package dawn.core.game

import dawn.core.usage.Tool
import kotlin.math.pow

private const val BASE_ATTACK = 10.0
private const val BASE_HEALTH = 100.0
private const val BONUS_CAP = 30.0
private const val BREAKTHROUGH_POWER = 0.05
private const val RELIC_POWER = 0.02
private const val STAR_POWER = 0.05
private const val MIN_STAR_POWER = 0.7
private const val SKILL_STEP = 4.0
private const val AWAKENING = 1.2
private const val QUICK_SPEED = 1.05
private val SET_STEPS = listOf(3, 6)
private val GRADE_POWER = listOf(1.0, 2.0, 4.0, 7.0, 10.0)
private val UNCONDITIONAL_NATURES = setOf("용맹", "강건", "온화", "느림보")
private val STAT_KEYS = mapOf("공격" to Modifier.Attack, "체력" to Modifier.Health, "회복" to Modifier.Healing)

/** 능력치를 계산할 대상. */
sealed interface Actor {
    /** 캐릭터. [powerPercent]는 [Fighter.powerPercent]. */
    data class Keeper(
        val tool: Tool,
        val powerPercent: Int,
    ) : Actor

    /** 환수. */
    data class Summoned(
        val species: String,
    ) : Actor

    /** 마물. */
    data class Captured(
        val id: Int,
    ) : Actor
}

/**
 * 전투에 쓰는 수치.
 *
 * [attack]과 [health]는 퍼센트 보정까지 적용한 값, [speed]는 행동 빠르기 배율,
 * [percent]는 나머지 퍼센트 보정. 조건이 붙는 직업, 특성, 성격 효과는 전투 엔진의 몫.
 */
data class ActorStats(
    val attack: Double,
    val health: Double,
    val speed: Double,
    val percent: Map<Modifier, Double>,
    val keys: List<String> = emptyList(),
)

/** [actor]의 능력치. 없는 대상이면 null. */
fun actorStats(
    state: GameState,
    actor: Actor,
    content: GameContent,
): ActorStats? {
    val team =
        (1 + content.economy.training.power * state.training) * (1 + RELIC_POWER * state.relics)
    return when (actor) {
        is Actor.Keeper -> keeperStats(state, actor, team, content)
        is Actor.Summoned -> petStats(state, actor.species, team, content)
        is Actor.Captured -> capturedStats(state, actor.id, team, content)
    }
}

private fun curve(
    level: Int,
    growth: Double,
    bonus: List<List<Double>>,
): Double = growth.pow(level - 1) * (bonus.firstOrNull { level >= it[0] }?.get(1) ?: 1.0)

private fun stats(
    power: Double,
    percent: Map<Modifier, Double>,
    speed: Double = 1.0,
) = ActorStats(
    attack = BASE_ATTACK * power * (1 + (percent[Modifier.Attack] ?: 0.0) / 100),
    health = BASE_HEALTH * power * (1 + (percent[Modifier.Health] ?: 0.0) / 100),
    speed = speed,
    percent = percent - Modifier.Attack - Modifier.Health,
)

private fun MutableMap<Modifier, Double>.add(
    modifier: Modifier,
    value: Double,
) {
    this[modifier] = (this[modifier] ?: 0.0) + value
}

private fun keeperStats(
    state: GameState,
    actor: Actor.Keeper,
    team: Double,
    content: GameContent,
): ActorStats? {
    val hero = state.heroes[actor.tool] ?: return null
    val rule = content.economy.hero
    val level = heroLevel(state, actor.tool, content)
    val percent = mutableMapOf<Modifier, Double>()
    for (gear in hero.gear.values.mapNotNull { state.bag[it] }) {
        val base = if (gear.slot == Slot.Weapon) Modifier.Attack else Modifier.Health
        percent.add(base, GRADE_POWER[gear.grade.ordinal] * (10 + gear.region) / 10)
        gear.options.forEach { percent.add(it.modifier, it.value.toDouble()) }
    }
    val awakened = if (level >= JobUnlock.Awakening.level) AWAKENING else 1.0
    percent.add(Modifier.SkillPower, ((100 + SKILL_STEP * (skillLevel(hero) - 1)) * awakened) - 100)
    val keys = traitKeys(hero) + setKeys(state, hero) + hero.runes.map { "rune:${it.kind}:${it.level}" }
    val enhanced =
        hero.enhance.values
            .sum()
            .toDouble() / Slot.entries.size
    val power =
        curve(level, rule.levelGrowth, rule.bonus) *
            (1 + rule.regionBonus * regionOf(state, content)) *
            (1 + content.economy.enhance.power * enhanced) *
            team *
            actor.powerPercent / 100
    return stats(power, percent).copy(keys = keys)
}

private fun traitKeys(hero: Hero?): List<String> =
    hero
        ?.traits
        .orEmpty()
        .mapNotNull { it.chosen }
        .filter { it in BATTLE_TRAITS }
        .map { "trait:$it" }

private fun setKeys(
    state: GameState,
    hero: Hero,
): List<String> =
    hero.gear.values
        .mapNotNull { state.bag[it]?.boss }
        .groupingBy { it }
        .eachCount()
        .flatMap { (boss, count) -> SET_STEPS.filter { count >= it }.map { "set:$boss:$it" } }

private fun petStats(
    state: GameState,
    key: String,
    team: Double,
    content: GameContent,
): ActorStats? {
    val pet = state.pets[key] ?: return null
    val species = content.species.firstOrNull { it.key == key } ?: return null
    val rule = content.economy.pet
    val owner = state.heroes.values.firstOrNull { it.mainPet == key } ?: state.heroes[state.leader]
    val traits = owner?.traits?.mapNotNull { it.chosen }.orEmpty()
    val sources =
        traits.filter { applies(it, pet, species) }.mapNotNull { content.traitBonus[it] } +
            listOfNotNull(content.natureBonus[pet.nature]?.takeIf { pet.nature in UNCONDITIONAL_NATURES })
    val percent = mutableMapOf<Modifier, Double>()
    for (source in sources) {
        source.forEach { (name, value) -> STAT_KEYS[name]?.let { percent.add(it, value.toDouble()) } }
    }
    percent.keys.toList().forEach { percent[it] = minOf(BONUS_CAP, percent.getValue(it)) }
    if (pet.nature == "예리") percent.add(Modifier.Crit, 5.0)
    if (pet.nature == "침착") percent.add(Modifier.SkillPower, 10.0)
    if ("공명" in traits) percent.add(Modifier.SkillPower, 6.0)
    accessoryBonus(pet.accessory).forEach(percent::add)
    val power =
        curve(petLevel(state, pet, content), rule.levelGrowth, rule.bonus) *
            (1 + BREAKTHROUGH_POWER * pet.breakthrough) *
            team
    val natureKeys = if (pet.nature in BATTLE_NATURES) listOf("nature:${pet.nature}") else emptyList()
    val keys = traitKeys(owner) + natureKeys
    return stats(power, percent, if (pet.nature == "민첩") QUICK_SPEED else 1.0).copy(keys = keys)
}

private fun applies(
    trait: String,
    pet: Pet,
    species: Species,
): Boolean =
    when (trait) {
        "성스러운 손길" -> species.role == "치유"
        "수호의 맹세" -> species.role == "수호"
        "사냥꾼의 감" -> species.role == "공격"
        "굳은 인연" -> pet.breakthrough >= 3
        else -> trait == "${species.element}의 벗"
    }

private fun capturedStats(
    state: GameState,
    id: Int,
    team: Double,
    content: GameContent,
): ActorStats? {
    val beast = state.beasts[id] ?: return null
    val rule = content.economy.pet
    val quality = MIN_STAR_POWER + STAR_POWER * (beast.stars - 1)
    val power = curve(beastLevel(state, beast, content), rule.levelGrowth, rule.bonus) * quality * team
    return stats(power, accessoryBonus(beast.accessory))
}

internal fun autoTeam(
    state: GameState,
    content: GameContent,
): GameState {
    val slots = state.companions.indices.filter { it !in state.pinnedSlots && slotOpen(state, it, content) }
    val kept =
        state.companions
            .withIndex()
            .filter { it.index !in slots }
            .mapNotNull { it.value }
    val main = leaderPet(state)?.species
    val working =
        state.pinnedJobs.values
            .map(::beastRef)
            .toSet()
    val pets = state.pets.keys.map { it to Actor.Summoned(it) as Actor }
    val beasts = state.beasts.keys.map { beastRef(it) to Actor.Captured(it) as Actor }
    val best =
        (pets + beasts)
            .filter { it.first != main && it.first !in kept && it.first !in working }
            .map { (ref, actor) -> ref to (actorStats(state, actor, content)?.let { it.attack * it.health } ?: 0.0) }
            .sortedByDescending { it.second }
    val companions = state.companions.toMutableList()
    slots.forEachIndexed { rank, slot -> companions[slot] = best.getOrNull(rank)?.first }
    return state.copy(companions = companions)
}
