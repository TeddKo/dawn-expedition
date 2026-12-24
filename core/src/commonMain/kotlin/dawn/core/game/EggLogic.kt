package dawn.core.game

import dawn.core.usage.Tool
import dawn.core.world.WorldRandom

private val EARLY_EGGS = listOf(60L, 120L, 200L)
private const val LATER_EGG_STEP = 300L
private val NEW_FAMILY_EGGS = 2..4
private const val PITY = 20
private const val COMMON_PERCENT = 70
private const val RARE_PERCENT = 25
private const val SHINY_PERCENT = 1
private const val BLESSED_PERMILLE = 15
private const val OWNED_WEIGHT = 100
private const val NEW_WEIGHT = 115
private const val APPRAISAL_BONUS = 1.3
private const val CHOICES = 3
private const val MAX_BREAKTHROUGH = 5
private const val SPARE_GOLD_HOURS = 6

/** 알 `eggs`개를 부화한 캐릭터의 다음 알에 필요한 누적 별빛. */
fun nextEggAt(eggs: Int): Long =
    EARLY_EGGS.getOrNull(eggs - 1) ?: (EARLY_EGGS.last() + LATER_EGG_STEP * (eggs - EARLY_EGGS.size))

/** 첫 실행에서 고를 알 셋의 계열. */
fun firstEggCandidates(
    seed: Long,
    tool: Tool,
    content: GameContent,
): List<String> = choices(GameState(seed = seed), tool, content)

/** 원정대원을 만들 때 고를 알 셋의 계열. */
fun eggCandidates(
    state: GameState,
    tool: Tool,
    content: GameContent,
): List<String> = state.eggOffers[tool] ?: choices(state, tool, content)

internal fun offerEggs(
    state: GameState,
    content: GameContent,
): GameState {
    val open = state.seen.keys - state.heroes.keys - state.eggOffers.keys
    return state.copy(eggOffers = state.eggOffers + open.associateWith { choices(state, it, content) })
}

private fun choices(
    state: GameState,
    tool: Tool,
    content: GameContent,
): List<String> {
    val random = WorldRandom(state.seed, "choice:$tool")
    val picked = mutableListOf<String>()
    repeat(CHOICES) {
        val rarity = rollRarity(random, state.sinceLegendary)
        val free = content.species.filterNot { it.key in picked }
        val unowned = free.filterNot { it.key in state.pets }.ifEmpty { free }
        picked += random.pick(unowned.filter { it.rarity == rarity }.ifEmpty { unowned }).key
    }
    return picked
}

private fun rollRarity(
    random: WorldRandom,
    sinceLegendary: Int,
): Rarity {
    val roll = random.below(100)
    return when {
        sinceLegendary >= PITY -> Rarity.Legendary
        roll < COMMON_PERCENT -> Rarity.Common
        roll < COMMON_PERCENT + RARE_PERCENT -> Rarity.Rare
        else -> Rarity.Legendary
    }
}

internal fun hatchChosen(
    state: GameState,
    tool: Tool,
    species: String,
    content: GameContent,
): GameState {
    val chosen = content.species.firstOrNull { it.key == species } ?: return state
    return receive(state, tool, chosen, WorldRandom(state.seed, "egg:$tool:1"), content)
}

internal tailrec fun hatchDue(
    state: GameState,
    tool: Tool,
    content: GameContent,
): GameState {
    val hero = state.heroes[tool] ?: return state
    if (hero.starlight < eggCost(hero)) return state
    val egg = hero.eggs + 1
    val random = WorldRandom(state.seed, "egg:$tool:$egg")
    val rarity = rollRarity(random, state.sinceLegendary)
    val allowed =
        if (egg in NEW_FAMILY_EGGS) {
            content.species.filterNot { it.key in state.pets }.ifEmpty { content.species }
        } else {
            content.species
        }
    val pool = allowed.filter { it.rarity == rarity }.ifEmpty { allowed }
    val species = if (hero.has(CURIOUS_TRAIT)) pickCurious(pool, state.pets.keys, random) else random.pick(pool)
    val next = receive(state.updateHero(tool) { it.copy(eggs = egg) }, tool, species, random, content)
    return hatchDue(next, tool, content)
}

private fun pickCurious(
    pool: List<Species>,
    owned: Set<String>,
    random: WorldRandom,
): Species {
    val weights = pool.map { if (it.key in owned) OWNED_WEIGHT else NEW_WEIGHT }
    var roll = random.below(weights.sum())
    return pool[weights.indexOfFirst { weight -> (roll < weight).also { roll -= weight } }]
}

private fun receive(
    state: GameState,
    tool: Tool,
    species: Species,
    random: WorldRandom,
    content: GameContent,
): GameState {
    val nature = random.pick(content.natures)
    val female = random.below(2) == 0
    val hero = state.heroes[tool]
    val blessed = hero?.has(BLESSED_TRAIT) == true
    val shiny =
        if (blessed) random.below(1000) < BLESSED_PERMILLE else random.below(100) < SHINY_PERCENT
    val counted = state.copy(sinceLegendary = if (species.rarity == Rarity.Legendary) 0 else state.sinceLegendary + 1)
    val owned = counted.pets[species.key]
    val pet =
        owned?.copy(
            breakthrough = minOf(owned.breakthrough + 1, MAX_BREAKTHROUGH),
            shiny = owned.shiny || shiny,
            offeredNature = owned.offeredNature ?: nature.takeIf { it != owned.nature },
        ) ?: Pet(species.key, nature, female, shiny)
    val spare = owned?.breakthrough == MAX_BREAKTHROUGH
    val appraisal = if (hero?.has(APPRAISER_TRAIT) == true) APPRAISAL_BONUS else 1.0
    return counted.copy(
        pets = counted.pets + (species.key to pet),
        gold = counted.gold + if (spare) goldPerHour(counted, content) * SPARE_GOLD_HOURS * appraisal else 0.0,
    )
}

internal fun chooseNature(
    state: GameState,
    command: ChooseNature,
): GameState {
    val pet = state.pets[command.species] ?: return state
    val offered = pet.offeredNature ?: return state
    val nature = if (command.takeNew) offered else pet.nature
    return state.copy(pets = state.pets + (pet.species to pet.copy(nature = nature, offeredNature = null)))
}
