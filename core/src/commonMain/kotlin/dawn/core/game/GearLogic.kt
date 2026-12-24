package dawn.core.game

import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import kotlin.math.pow

private const val BAG_SIZE = 200
private const val SOLD_KEPT = 10
private const val SHOP_MILLIS = 3 * 24 * 60 * 60_000L
private const val PRICE_MILLIS = 6 * 60 * 60_000L
private const val SHOP_BASE = 3
private const val MERCHANT_ITEMS = 3
private const val MERCHANT_MARKET = 3
private const val MERCHANT_LEGEND = 10
private const val MATERIAL_HOURS = 0.01
private const val AUTO_SELL_PERCENT = 110
private const val MATERIAL_KEEP = 50.0
internal const val SUMMON_SHARDS = 100
private const val SUMMON_PITY = 40
private const val ENHANCE_STAGE = 10
private const val ENHANCE_SURE = 10
private const val ENHANCE_HALF = 15
private const val MID_ODDS = 55
private const val HIGH_ODDS = 35
private const val FAIL_BONUS = 10
private const val STONE_STEP = 5
private const val STONES_ENOUGH = 30
internal const val ORE_PER_STONE = 5
private const val REFINE_LEVEL = 5
private const val REFORGE_LEVEL = 2
private const val REFORGE_HOURS = 0.5
private const val REFORGE_GROWTH = 1.3
private const val COMBINE_LEVEL = 4
internal const val RUNE_INPUTS = 3
private const val RUNE_LEVEL = 6
private const val RUNE_HOURS = 1.0
private const val THRIFT_RATE = 0.95
private const val MARKET_JOB = "시장 장사"
private val GRADE_NAMES =
    mapOf(
        Grade.Common to "일반 장비",
        Grade.Rare to "희귀 장비",
        Grade.Epic to "영웅 장비",
        Grade.Legendary to "전설 장비",
        Grade.Mythic to "신화 장비",
    )

/** 증표로 만드는 여섯 부위. */
val SET_SLOTS =
    setOf(Slot.Weapon, Slot.Helm, Slot.Armor, Slot.Gloves, Slot.Boots, Slot.Necklace)
private val OPTION_COUNT = listOf(0, 1, 2, 3, 4)
private val RUNE_SLOTS = listOf(0, 0, 1, 2, 3)
private val MELT_STONES = listOf(1, 3, 8, 20, 60)
private val LOOT_ODDS = listOf(750, 210, 38, 2, 0)
private val SUMMON_ODDS = listOf(600, 280, 100, 18, 2)
private val SHOP_ODDS = listOf(700, 250, 50, 0, 0)
private val TOKEN_COST = mapOf(Grade.Epic to 10, Grade.Legendary to 40)
private val OPTION_KINDS =
    listOf(
        Modifier.Crit,
        Modifier.Burn,
        Modifier.Stagger,
        Modifier.BossDamage,
        Modifier.Healing,
        Modifier.Mana,
    )

/** 상점에 나온 장비 한 점. [price]는 골드. */
data class Offer(
    val id: String,
    val slot: Slot,
    val grade: Grade,
    val region: Int,
    val price: Double,
    val merchant: Boolean,
)

/** 스테이지의 지역 단계. 난이도를 이어서 셈. */
fun regionOf(
    state: GameState,
    content: GameContent,
): Int = (state.stage - 1) / content.economy.stages.region

private fun gearTier(
    state: GameState,
    content: GameContent,
): Int = regionOf(state, content) % (content.economy.stages.perDifficulty / content.economy.stages.region)

private fun itemRule(
    name: String,
    content: GameContent,
): ItemRule? = content.economy.items.firstOrNull { it.name == name }

/** 등급의 상점 가격(골드). 팔지 않는 등급은 0. */
fun gearPrice(
    state: GameState,
    grade: Grade,
    content: GameContent,
): Double = (itemRule(GRADE_NAMES.getValue(grade), content)?.price ?: 0.0) * goldPerHour(state, content)

private fun gradeOf(
    roll: Int,
    odds: List<Int>,
): Grade {
    var left = roll
    return Grade.entries[odds.indexOfFirst { share -> (left < share).also { left -= share } }]
}

private fun randomOption(random: WorldRandom): Option = Option(random.pick(OPTION_KINDS), random.below(5) + 2)

private fun newGear(
    state: GameState,
    slot: Slot,
    grade: Grade,
    worth: Double,
    random: WorldRandom,
    content: GameContent,
    boss: String? = null,
): GameState {
    val options = List(OPTION_COUNT[grade.ordinal]) { randomOption(random) }
    val gear = Gear(state.nextId, slot, grade, gearTier(state, content), worth, options, boss)
    return trimBag(state.copy(nextId = state.nextId + 1, bag = state.bag + (gear.id to gear)), content)
}

internal fun equippedIds(state: GameState): Set<Int> =
    state.heroes.values
        .flatMap { it.gear.values }
        .toSet()

private fun spareGear(state: GameState): List<Gear> {
    val worn = equippedIds(state)
    return state.bag.values.filter { it.id !in worn }
}

private fun trimBag(
    state: GameState,
    content: GameContent,
): GameState {
    val spares = spareGear(state)
    if (spares.size <= BAG_SIZE) return state
    val lowest = spares.filter { !it.locked }.minByOrNull { it.grade.ordinal } ?: return state
    if (lowest.grade != Grade.Mythic) return sell(state, lowest.id, content)
    return state.copy(bag = state.bag - lowest.id)
}

internal fun rewardGear(
    state: GameState,
    grade: Grade,
    key: String,
    content: GameContent,
): GameState {
    val random = WorldRandom(state.seed, key)
    val slot = random.pick(Slot.entries)
    return newGear(state, slot, grade, gearPrice(state, grade, content), random, content)
}

internal fun openBox(
    state: GameState,
    content: GameContent,
    key: String,
): GameState {
    val random = WorldRandom(state.seed, key)
    val grade = gradeOf(random.below(1000), LOOT_ODDS)
    val slot = random.pick(Slot.entries)
    val materials = state.materials + (Material.Leather to (state.materials[Material.Leather] ?: 0.0) + 1)
    val next = state.copy(materials = materials)
    return newGear(next, slot, grade, gearPrice(next, grade, content), random, content)
}

internal fun reforgeCost(
    state: GameState,
    gear: Gear,
    content: GameContent,
): Double = REFORGE_HOURS * REFORGE_GROWTH.pow(gear.reforges) * goldPerHour(state, content)

internal fun workshopOpen(
    state: GameState,
    command: GameCommand,
): Boolean =
    when (command) {
        is Reforge -> facilityLevel(state, Facility.Forge) >= REFORGE_LEVEL
        is Combine -> facilityLevel(state, Facility.Forge) >= COMBINE_LEVEL
        is CombineRunes -> facilityLevel(state, Facility.Forge) >= RUNE_LEVEL
        is RefineStones -> facilityLevel(state, Facility.Mine) >= REFINE_LEVEL
        else -> true
    }

internal fun runeCost(
    state: GameState,
    content: GameContent,
): Double = RUNE_HOURS * goldPerHour(state, content)

internal fun combineRule(
    from: Grade,
    content: GameContent,
): CombineRule? =
    Grade.entries.getOrNull(from.ordinal + 1)?.let {
        itemRule(GRADE_NAMES.getValue(it), content)?.combine
    }

internal fun tokenCost(grade: Grade): Int? = TOKEN_COST[grade]

internal fun bagFull(state: GameState): Boolean = spareGear(state).size >= BAG_SIZE

/** 지금의 판매가(골드). 시장에서 장사하는 마물이 있으면 더 받음. */
fun sellPrice(
    state: GameState,
    gear: Gear,
    content: GameContent,
): Double {
    val rule = content.economy.trade
    val bonus = if (MARKET_JOB in state.jobs) 1 + rule.marketBonus else 1.0
    return gear.worth * rule.sellRate * bonus * (1 + projectBonus(state, ProjectKind.Sale))
}

private fun sellable(
    state: GameState,
    id: Int,
): Gear? = state.bag[id]?.takeIf { !it.locked && it.grade != Grade.Mythic && id !in equippedIds(state) }

internal fun sell(
    state: GameState,
    id: Int,
    content: GameContent,
): GameState {
    val gear = sellable(state, id) ?: return state
    val price = sellPrice(state, gear, content)
    return state.copy(
        gold = state.gold + price,
        bag = state.bag - id,
        sold = (state.sold + Sold(gear, price)).takeLast(SOLD_KEPT),
    )
}

internal fun buyBack(
    state: GameState,
    command: BuyBack,
): GameState {
    val sold = state.sold.firstOrNull { it.gear.id == command.id } ?: return state
    if (state.gold < sold.price) return state
    return state.copy(
        gold = state.gold - sold.price,
        bag = state.bag + (sold.gear.id to sold.gear),
        sold = state.sold - sold,
    )
}

internal fun melt(
    state: GameState,
    id: Int,
): GameState {
    val gear = sellable(state, id) ?: return state
    return state.copy(bag = state.bag - id, stones = state.stones + MELT_STONES[gear.grade.ordinal])
}

private fun pricePercent(
    seed: Long,
    material: Material,
    now: Long,
): Int = 70 + WorldRandom(seed, "price:$material:${now.floorDiv(PRICE_MILLIS)}").below(61)

/** 재료 하나의 지금 시세(골드). 6시간마다 0.7~1.3배. */
fun materialPrice(
    state: GameState,
    material: Material,
    now: Long,
    content: GameContent,
): Double = MATERIAL_HOURS * goldPerHour(state, content) * pricePercent(state.seed, material, now) / 100

internal fun sellMaterial(
    state: GameState,
    command: SellMaterial,
    content: GameContent,
): GameState {
    val stock = state.materials[command.material] ?: 0.0
    if (command.count <= 0 || stock < command.count) return state
    val gain = command.count * materialPrice(state, command.material, command.now, content)
    return state.copy(
        gold = state.gold + gain,
        materials = state.materials + (command.material to stock - command.count),
    )
}

/** 상점과 떠돌이 상인의 지금 장비. 사흘마다 바뀌고 산 물건은 빠짐. */
fun shopOffers(
    state: GameState,
    now: Long,
    content: GameContent,
): List<Offer> {
    val period = now.floorDiv(SHOP_MILLIS)
    val market = facilityLevel(state, Facility.Market)

    fun offer(
        id: String,
        grade: Grade,
        random: WorldRandom,
        merchant: Boolean,
    ) = Offer(
        id,
        random.pick(Slot.entries),
        grade,
        gearTier(state, content),
        gearPrice(state, grade, content),
        merchant,
    )
    val shop =
        List(SHOP_BASE + market / 2) {
            val random = WorldRandom(state.seed, "shop:$period:$it")
            offer("shop:$period:$it", gradeOf(random.below(1000), SHOP_ODDS), random, false)
        }
    val merchant =
        List(if (market >= MERCHANT_MARKET) MERCHANT_ITEMS else 0) {
            val random = WorldRandom(state.seed, "merchant:$period:$it")
            val legend = it == 0 && WorldRandom(state.seed, "legend:$period").below(MERCHANT_LEGEND) == 0
            val grade = if (legend) Grade.Legendary else random.pick(listOf(Grade.Rare, Grade.Epic))
            offer("merchant:$period:$it", grade, random, true)
        }
    return (shop + merchant).filterNot { it.id in state.bought }
}

internal fun buyGear(
    state: GameState,
    command: BuyGear,
    content: GameContent,
): GameState {
    val offer = shopOffers(state, command.now, content).firstOrNull { it.id == command.offer } ?: return state
    if (state.gold < offer.price || spareGear(state).size >= BAG_SIZE) return state
    val period = ":${command.now.floorDiv(SHOP_MILLIS)}:"
    val paid =
        state.copy(
            gold = state.gold - offer.price,
            bought = state.bought.filter { period in it }.toSet() + offer.id,
        )
    return newGear(paid, offer.slot, offer.grade, offer.price, WorldRandom(state.seed, offer.id), content)
}

internal fun summon(
    state: GameState,
    content: GameContent,
): GameState {
    if (state.shards < SUMMON_SHARDS || spareGear(state).size >= BAG_SIZE) return state
    val random = WorldRandom(state.seed, "summon:${state.summons}")
    val rolled = gradeOf(random.below(1000), SUMMON_ODDS)
    val grade = if (state.summonPity >= SUMMON_PITY && rolled < Grade.Legendary) Grade.Legendary else rolled
    val paid =
        state.copy(
            shards = state.shards - SUMMON_SHARDS,
            summons = state.summons + 1,
            summonPity = if (grade >= Grade.Legendary) 0 else state.summonPity + 1,
        )
    return newGear(paid, random.pick(Slot.entries), grade, gearPrice(paid, grade, content), random, content)
}

internal fun craftFromTokens(
    state: GameState,
    command: CraftFromTokens,
    content: GameContent,
): GameState {
    val cost = TOKEN_COST[command.grade] ?: return state
    val owned = state.bossTokens[command.boss] ?: 0
    if (command.slot !in SET_SLOTS || owned < cost || spareGear(state).size >= BAG_SIZE) return state
    val paid =
        state.copy(
            bossTokens = state.bossTokens + (command.boss to owned - cost),
            tokenCrafts =
                state.tokenCrafts + 1,
        )
    val worth = gearPrice(paid, command.grade, content)
    val random = WorldRandom(state.seed, "token:${state.tokenCrafts}")
    return newGear(paid, command.slot, command.grade, worth, random, content, command.boss)
}

private fun score(gear: Gear): Int = gear.grade.ordinal * 1000 + gear.region * 100 + gear.options.sumOf { it.value }

internal fun equip(
    state: GameState,
    command: Equip,
): GameState {
    val gear = state.bag[command.id] ?: return state
    if (command.tool !in state.heroes || command.id in equippedIds(state)) return state
    return fitRunes(state.updateHero(command.tool) { it.copy(gear = it.gear + (gear.slot to gear.id)) })
}

private fun runeRoom(
    state: GameState,
    hero: Hero,
): Int = hero.gear.values.sumOf { id -> state.bag[id]?.let { RUNE_SLOTS[it.grade.ordinal] } ?: 0 }

private fun fitRunes(state: GameState): GameState =
    state.copy(
        heroes =
            state.heroes.mapValues { (_, hero) ->
                hero.copy(runes = hero.runes.take(runeRoom(state, hero)))
            },
    )

private fun leaderFirst(state: GameState): List<Tool> =
    Tool.entries.filter { it in state.heroes }.sortedBy { it != state.leader }

internal fun tidy(
    state: GameState,
    command: Tidy,
    content: GameContent,
): GameState {
    var next = state
    for (tool in leaderFirst(next)) {
        for (slot in Slot.entries) {
            val current =
                next.heroes[tool]
                    ?.gear
                    ?.get(slot)
                    ?.let { next.bag[it] }
            if (current?.locked == true) continue
            val best = spareGear(next).filter { it.slot == slot && !it.locked }.maxByOrNull(::score) ?: continue
            if (current == null || score(best) > score(current)) next = equip(next, Equip(tool, best.id))
        }
    }
    for (gear in spareGear(next).filter { !it.locked && it.grade <= Grade.Epic }) {
        next = if (next.stones < STONES_ENOUGH) melt(next, gear.id) else sell(next, gear.id, content)
    }
    for (material in Material.entries) {
        val extra = ((next.materials[material] ?: 0.0) - MATERIAL_KEEP).toInt()
        if (extra > 0 && pricePercent(next.seed, material, command.now) >= AUTO_SELL_PERCENT) {
            next = sellMaterial(next, SellMaterial(material, extra, command.now), content)
        }
    }
    return equipTeam(autoTeam(next, content), content)
}

/** 강화 한 번의 비용(골드)과 강화석. */
data class EnhanceCost(
    val gold: Double,
    val stones: Int,
)

/** [tool] 캐릭터 [slot] 칸의 다음 강화 비용. 더 올릴 수 없으면 null. */
fun enhanceCost(
    state: GameState,
    tool: Tool,
    slot: Slot,
    content: GameContent,
): EnhanceCost? {
    val hero = state.heroes[tool] ?: return null
    val rule = content.economy.enhance
    val level = hero.enhance[slot] ?: 0
    if (state.stage < ENHANCE_STAGE || slot !in hero.gear ||
        level >= rule.caps[difficultyOf(state, content)]
    ) {
        return null
    }
    val thrift = if (hero.has(THRIFT_TRAIT)) THRIFT_RATE else 1.0
    val gold = rule.cost * rule.growth.pow(level) * goldPerHour(state, content) * thrift
    return EnhanceCost(gold, 1 + level / STONE_STEP)
}

/** 다음 강화의 성공 확률(백분율). 실패하면 비용만 쓰고 단계는 그대로이며 다음 확률이 오름. */
fun enhanceOdds(
    hero: Hero,
    slot: Slot,
): Int {
    val level = hero.enhance[slot] ?: 0
    val bonus = FAIL_BONUS * (hero.enhanceFails[slot] ?: 0)
    val odds =
        when {
            level < ENHANCE_SURE -> 100
            level < ENHANCE_HALF -> MID_ODDS + bonus
            else -> HIGH_ODDS + bonus
        }
    return odds.coerceAtMost(100)
}

internal fun enhance(
    state: GameState,
    command: Enhance,
    content: GameContent,
): GameState {
    val cost = enhanceCost(state, command.tool, command.slot, content) ?: return state
    if (state.gold < cost.gold || state.stones < cost.stones) return state
    val hero = state.heroes[command.tool] ?: return state
    val level = hero.enhance[command.slot] ?: 0
    val fails = hero.enhanceFails[command.slot] ?: 0
    val odds = enhanceOdds(hero, command.slot)
    val key = "enhance:${command.tool}:${command.slot}:$level:$fails"
    val success = WorldRandom(state.seed, key).below(100) < odds
    return state
        .copy(gold = state.gold - cost.gold, stones = state.stones - cost.stones)
        .updateHero(command.tool) {
            it.copy(
                enhance = if (success) it.enhance + (command.slot to level + 1) else it.enhance,
                enhanceFails = it.enhanceFails + (command.slot to if (success) 0 else fails + 1),
            )
        }
}

internal fun reforge(
    state: GameState,
    command: Reforge,
    content: GameContent,
): GameState {
    val gear = state.bag[command.id] ?: return state
    val cost = reforgeCost(state, gear, content)
    val open = facilityLevel(state, Facility.Forge) >= REFORGE_LEVEL
    if (!open || gear.reforged != null || command.index !in gear.options.indices || state.gold < cost) return state
    val option = randomOption(WorldRandom(state.seed, "reforge:${gear.id}:${gear.reforges}"))
    val pending = gear.copy(reforges = gear.reforges + 1, reforged = Reforged(command.index, option))
    return state.copy(gold = state.gold - cost, bag = state.bag + (gear.id to pending))
}

internal fun chooseReforge(
    state: GameState,
    command: ChooseReforge,
): GameState {
    val gear = state.bag[command.id] ?: return state
    val pending = gear.reforged ?: return state
    val options = gear.options.toMutableList()
    if (command.takeNew) options[pending.index] = pending.option
    return state.copy(bag = state.bag + (gear.id to gear.copy(options = options, reforged = null)))
}

internal fun combine(
    state: GameState,
    command: Combine,
    content: GameContent,
): GameState {
    val inputs = command.ids.distinct().mapNotNull { sellable(state, it) }
    val from = inputs.firstOrNull()?.grade ?: return state
    val result = Grade.entries.getOrNull(from.ordinal + 1) ?: return state
    val rule = itemRule(GRADE_NAMES.getValue(result), content)?.combine ?: return state
    val valid =
        facilityLevel(state, Facility.Forge) >= COMBINE_LEVEL &&
            command.ids.size == rule.count &&
            inputs.size == rule.count &&
            inputs.all { it.grade == from }
    val fee = rule.fee * goldPerHour(state, content)
    if (!valid || state.gold < fee) return state
    val worth = minOf(gearPrice(state, result, content), inputs.sumOf { it.worth })
    val paid =
        state.copy(
            gold = state.gold - fee,
            bag = state.bag - command.ids.toSet(),
        )
    val random = WorldRandom(state.seed, "combine:${command.ids.sorted()}")
    return newGear(paid, inputs.first().slot, result, worth, random, content)
}

internal fun refineStones(
    state: GameState,
    command: RefineStones,
): GameState {
    val ore = state.materials[Material.Ore] ?: 0.0
    val need = command.count.toDouble() * ORE_PER_STONE
    val open = facilityLevel(state, Facility.Mine) >= REFINE_LEVEL
    if (!open || command.count <= 0 || ore < need) return state
    return state.copy(stones = state.stones + command.count, materials = state.materials + (Material.Ore to ore - need))
}

internal fun combineRunes(
    state: GameState,
    command: CombineRunes,
    content: GameContent,
): GameState {
    val free = freeRunes(state, command.rune)
    val cost = runeCost(state, content)
    if (!workshopOpen(state, command) || free < RUNE_INPUTS || state.gold < cost) return state
    val runes = state.runes.toMutableList()
    repeat(RUNE_INPUTS) { runes.remove(command.rune) }
    return state.copy(gold = state.gold - cost, runes = runes + command.rune.copy(level = command.rune.level + 1))
}

/** 어느 캐릭터도 끼지 않은 [rune]의 수. */
internal fun freeRunes(
    state: GameState,
    rune: Rune,
): Int = state.runes.count { it == rune } - state.heroes.values.sumOf { hero -> hero.runes.count { it == rune } }

internal fun socketRunes(
    state: GameState,
    command: SocketRunes,
): GameState {
    val hero = state.heroes[command.tool] ?: return state
    val others =
        state.heroes
            .filterKeys { it != command.tool }
            .values
            .flatMap { it.runes }
    val fits =
        (others + command.runes).groupingBy { it }.eachCount().all { (rune, used) ->
            used <=
                state.runes.count { it == rune }
        }
    if (!fits || command.runes.size > runeRoom(state, hero)) return state
    return state.updateHero(command.tool) { it.copy(runes = command.runes) }
}
