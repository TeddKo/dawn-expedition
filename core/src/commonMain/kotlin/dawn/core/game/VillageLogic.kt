package dawn.core.game

import dawn.core.usage.Tool
import kotlin.math.pow

internal const val MAX_FACILITY = 10
private const val LIGHTHOUSE_HOURS = 20.0
private const val LIGHTHOUSE_GROWTH = 1.1
private const val TRAINING_HOURS = 48
internal const val MAX_SKILL = 10
internal const val SKILL_LIBRARY = 3
private const val SKILL_HOURS = 2
private const val TOOL_ORE = 5
private val POTION_HOURS = mapOf(Consumable.Elixir to 0.5)
private const val SMALL_HOURS = 0.1
private val TOOL_HOURS = listOf(0.5, 2.0, 8.0)
private val CHARM_NAMES =
    mapOf(
        Consumable.WoodCharm to "나무 부적",
        Consumable.SilverCharm to "은 부적",
        Consumable.GoldCharm to "금 부적",
    )
private val CHARM_STOCK =
    mapOf(Consumable.WoodCharm to 12, Consumable.SilverCharm to 2, Consumable.GoldCharm to 2)
private const val ROUNDING = 1e-12
private const val POTION_STOCK = 3
private const val POTION_STAGE = 10
private val STOCKED_POTIONS =
    listOf(
        Consumable.HealthPotion,
        Consumable.AttackPotion,
        Consumable.DefensePotion,
        Consumable.StaggerPotion,
        Consumable.ManaPotion,
        Consumable.Antidote,
        Consumable.ResistPotion,
    )

private class Recipe(
    val facility: Facility,
    val level: Int,
    val materials: Map<Material, Int>,
)

private fun recipe(item: Consumable): Recipe =
    when (item) {
        Consumable.WoodCharm -> Recipe(Facility.Pen, 4, mapOf(Material.Leather to 1))
        Consumable.SilverCharm -> Recipe(Facility.Pen, 4, mapOf(Material.Leather to 2))
        Consumable.GoldCharm -> Recipe(Facility.Pen, 4, mapOf(Material.Leather to 4))
        Consumable.Elixir -> Recipe(Facility.Herbs, 5, mapOf(Material.Herb to 5, Material.Fish to 2))
        Consumable.BeastFeed -> Recipe(Facility.Dock, 3, mapOf(Material.Fish to 2))
        else -> Recipe(Facility.Herbs, 2, mapOf(Material.Herb to 2))
    }

/** 시설 한 곳의 단계. */
fun facilityLevel(
    state: GameState,
    facility: Facility,
): Int = state.facilities[facility] ?: 0

internal fun facilityLevels(state: GameState): Int = state.facilities.values.sum()

/** 시설의 다음 단계 비용(골드). 다 지었거나 아직 닫혀 있으면 null. */
fun facilityCost(
    state: GameState,
    facility: Facility,
    content: GameContent,
): Double? {
    val rule = content.economy.facility
    val step = facilityLevel(state, facility) + 1
    if (step > MAX_FACILITY || !beastsOpen(state, content)) return null
    val opens = rule.openStages[step - 1]
    if (state.stage < opens) return null
    val gold = content.economy.gold
    return (rule.cost[0] + step * rule.cost[1]) * gold.base * gold.growth.pow(maxOf(opens, rule.stageFloor * step))
}

internal fun upgradeFacility(
    state: GameState,
    facility: Facility,
    content: GameContent,
): GameState {
    val cost = facilityCost(state, facility, content) ?: return state
    if (state.gold < cost) return state
    return state.copy(
        gold = state.gold - cost,
        facilities = state.facilities + (facility to facilityLevel(state, facility) + 1),
    )
}

/** 지금 마을 사업에 남은 비용(골드). */
fun projectCost(
    state: GameState,
    content: GameContent,
): Double {
    val rule = content.economy.project
    val turn = state.projects % (rule.kinds + 1)
    val hours =
        rule.cost * rule.growth.pow(state.projects / (rule.kinds + 1)) * if (turn == rule.kinds) rule.big else 1.0
    return (hours - state.projectPaidHours) * goldPerHour(state, content)
}

internal fun investProject(
    state: GameState,
    gold: Double,
    content: GameContent,
): GameState {
    val buildable = Facility.entries.any { facilityCost(state, it, content) != null }
    if (buildable || !beastsOpen(state, content) || gold <= 0) return state
    val left = projectCost(state, content)
    val paid = minOf(gold, state.gold, left)
    if (paid >= left) {
        return state.copy(gold = state.gold - paid, projects = state.projects + 1, projectPaidHours = 0.0)
    }
    val hours = state.projectPaidHours + paid / goldPerHour(state, content)
    return state.copy(gold = state.gold - paid, projectPaidHours = hours)
}

/** 등대의 다음 비용(골드). 마을이 완성되기 전에는 null. */
fun lighthouseCost(
    state: GameState,
    content: GameContent,
): Double? {
    if (Facility.entries.any { facilityLevel(state, it) < MAX_FACILITY }) return null
    return LIGHTHOUSE_HOURS * LIGHTHOUSE_GROWTH.pow(state.lighthouse) * goldPerHour(state, content)
}

internal fun offerLighthouse(
    state: GameState,
    content: GameContent,
): GameState {
    val cost = lighthouseCost(state, content) ?: return state
    if (state.gold < cost) return state
    return state.copy(gold = state.gold - cost, lighthouse = state.lighthouse + 1)
}

/** 다음 팀 단련의 비용(골드). */
fun trainingCost(
    state: GameState,
    content: GameContent,
): Double =
    content.economy.training.cost *
        content.economy.training.growth
            .pow(state.training)

internal fun buyTraining(
    state: GameState,
    content: GameContent,
): GameState {
    val cost = trainingCost(state, content)
    if (state.gold < cost) return state
    return state.copy(gold = state.gold - cost, training = state.training + 1)
}

/** 캐릭터의 지금 직업 스킬 레벨. */
fun skillLevel(hero: Hero): Int = hero.skills[hero.job] ?: 1

internal fun trainSkill(
    state: GameState,
    tool: Tool,
    content: GameContent,
): GameState {
    val hero = state.heroes[tool] ?: return state
    val level = skillLevel(hero)
    val cost = skillCost(state, level, content)
    val open = facilityLevel(state, Facility.Library) >= SKILL_LIBRARY
    if (!open || level >= MAX_SKILL || state.books < 1 || state.gold < cost) return state
    return state
        .copy(gold = state.gold - cost, books = state.books - 1)
        .updateHero(tool) { it.copy(skills = it.skills + (it.job to level + 1)) }
}

internal fun craftOpen(
    state: GameState,
    item: Consumable,
): Boolean = recipe(item).let { facilityLevel(state, it.facility) >= it.level }

internal fun skillCost(
    state: GameState,
    level: Int,
    content: GameContent,
): Double = SKILL_HOURS * level * goldPerHour(state, content)

internal fun craftCost(
    state: GameState,
    command: CraftItem,
    content: GameContent,
): Double = itemPrice(state, command.item, content) * command.count * (1 - content.economy.trade.craftDiscount)

internal fun craftNeeds(command: CraftItem): Map<Material, Int> =
    recipe(command.item).materials.mapValues { it.value * command.count }

internal fun workToolCost(
    state: GameState,
    command: GetWorkTool,
    content: GameContent,
): Double? {
    val hours = TOOL_HOURS.getOrNull(command.tier - 1) ?: return null
    val rate = if (command.craft) 1 - content.economy.trade.craftDiscount else 1.0
    return hours * rate * goldPerHour(state, content)
}

internal fun workToolNeeds(command: GetWorkTool): Map<Material, Int> =
    if (command.craft) mapOf(Material.Ore to TOOL_ORE * command.tier) else emptyMap()

/** 소모품 하나의 상점 가격(골드). */
fun itemPrice(
    state: GameState,
    item: Consumable,
    content: GameContent,
): Double {
    val charm =
        CHARM_NAMES[item]?.let { name ->
            content.economy.items
                .firstOrNull { it.name == name }
                ?.price
        }
    return (charm ?: POTION_HOURS[item] ?: SMALL_HOURS) * goldPerHour(state, content)
}

private fun GameState.receive(
    item: Consumable,
    count: Int,
    cost: Double,
): GameState = copy(gold = gold - cost, items = items + (item to (items[item] ?: 0) + count))

internal fun buyItem(
    state: GameState,
    command: BuyItem,
    content: GameContent,
): GameState {
    val cost = itemPrice(state, command.item, content) * command.count
    if (command.count <= 0 || state.gold < cost) return state
    return state.receive(command.item, command.count, cost)
}

private fun GameState.consume(
    needs: Map<Material, Int>,
    count: Int,
): GameState? {
    if (needs.any { (material, amount) -> (materials[material] ?: 0.0) < amount.toDouble() * count }) return null
    val left =
        needs.entries.fold(materials) { all, (material, amount) ->
            all + (material to (all[material] ?: 0.0) - amount.toDouble() * count)
        }
    return copy(materials = left)
}

internal fun craftItem(
    state: GameState,
    command: CraftItem,
    content: GameContent,
): GameState {
    val recipe = recipe(command.item)
    val cost = craftCost(state, command, content)
    val open = craftOpen(state, command.item)
    if (!open || command.count <= 0 || state.gold < cost) return state
    return state.consume(recipe.materials, command.count)?.receive(command.item, command.count, cost) ?: state
}

internal fun getWorkTool(
    state: GameState,
    command: GetWorkTool,
    content: GameContent,
): GameState {
    val cost = workToolCost(state, command, content) ?: return state
    if (content.economy.jobs.list
            .none { it.name == command.job }
    ) {
        return state
    }
    if (state.gold < cost) return state
    val supplied =
        if (command.craft) {
            val forge = facilityLevel(state, Facility.Forge) >= 1
            state.takeIf { forge }?.consume(workToolNeeds(command), 1) ?: return state
        } else {
            state
        }
    val key = workToolKey(command.job, command.tier)
    return supplied.copy(
        gold = supplied.gold - cost,
        workTools = supplied.workTools + (key to (supplied.workTools[key] ?: 0) + 1),
    )
}

/** 골드 배분 비율. [name]은 균형, 전투 우선, 마을 우선 가운데 하나. */
fun splitPreset(
    name: SpendStyle,
    content: GameContent,
): Map<Sink, Double> =
    when (name) {
        SpendStyle.Balanced -> Sink.entries.associateWith { content.economy.split[it.name.lowercase()] ?: 0.0 }
        SpendStyle.Battle -> Sink.entries.zip(listOf(0.4, 0.4, 0.1, 0.1)).toMap()
        SpendStyle.Village -> Sink.entries.zip(listOf(0.25, 0.2, 0.45, 0.1)).toMap()
    }

internal fun setSpending(
    state: GameState,
    command: SetSpending,
): GameState {
    val valid = command.split.values.all { it >= 0 } && command.split.values.sum() <= 1 + 1e-9 && command.reserve >= 0
    if (!valid) return state
    return state.copy(split = command.split, reserve = command.reserve, purses = emptyMap(), unshared = 0.0)
}

internal fun autoSpend(
    state: GameState,
    content: GameContent,
): GameState {
    var next = passTraining(fillPurses(state, content), content)
    next = spend(next, Sink.Training) { buyTraining(it, content) }
    next = spendEquipment(next, content)
    next = spendVillage(next, content)
    next = spendSupplies(next, content)
    return next
}

private fun fillPurses(
    state: GameState,
    content: GameContent,
): GameState {
    val split = state.split.ifEmpty { splitPreset(SpendStyle.Balanced, content) }
    val usable = (state.gold - state.reserve).coerceAtLeast(0.0)
    val held = state.purses.values.sum() + state.unshared
    val drift = usable * ROUNDING
    val shrink = if (held > usable + drift) usable / held else 1.0
    val free = (usable - held).takeIf { it > drift } ?: 0.0
    val rest = (1 - split.values.sum()).takeIf { it > ROUNDING } ?: 0.0
    val purses = Sink.entries.associateWith { (state.purses[it] ?: 0.0) * shrink + free * (split[it] ?: 0.0) }
    return state.copy(purses = purses, unshared = state.unshared * shrink + free * rest)
}

/** 모든 난이도를 끝낸 뒤 다음 단련이 [TRAINING_HOURS]시간분을 넘으면 단련 몫은 끝없는 마을 사업에 씀. */
private fun passTraining(
    state: GameState,
    content: GameContent,
): GameState {
    val far = trainingCost(state, content) > TRAINING_HOURS * goldPerHour(state, content)
    if (state.thrones < THRONES || !far) return state
    val purse = state.purses[Sink.Training] ?: 0.0
    val village = (state.purses[Sink.Village] ?: 0.0) + purse
    return state.copy(purses = state.purses + (Sink.Training to 0.0) + (Sink.Village to village))
}

private fun spend(
    state: GameState,
    sink: Sink,
    buy: (GameState) -> GameState,
): GameState {
    var next = state
    while (true) {
        val purse = next.purses[sink] ?: 0.0
        val bought = buy(next.copy(gold = purse))
        if (bought.gold == purse) return next
        next = bought.copy(gold = next.gold - (purse - bought.gold), purses = next.purses + (sink to bought.gold))
    }
}

private fun spendEquipment(
    state: GameState,
    content: GameContent,
): GameState {
    val tools = Tool.entries.filter { it in state.heroes }.sortedBy { it != state.leader }
    val cap = content.economy.enhance.caps[difficultyOf(state, content)]
    val done = tools.all { tool -> Slot.entries.all { (state.heroes[tool]?.enhance?.get(it) ?: 0) >= cap } }
    if (done) {
        val purse = state.purses[Sink.Equipment] ?: 0.0
        val village = purse * content.economy.project.equipmentShare
        return state.copy(
            purses =
                state.purses +
                    (Sink.Equipment to 0.0) +
                    (Sink.Village to (state.purses[Sink.Village] ?: 0.0) + village) +
                    (Sink.Training to (state.purses[Sink.Training] ?: 0.0) + purse - village),
        )
    }
    return spend(state, Sink.Equipment) { funded ->
        tools
            .firstNotNullOfOrNull { tool ->
                Slot.entries
                    .sortedBy { funded.heroes[tool]?.enhance?.get(it) ?: 0 }
                    .firstOrNull { slot ->
                        val cost = enhanceCost(funded, tool, slot, content)
                        cost != null && cost.gold <= funded.gold && cost.stones <= funded.stones
                    }?.let { enhance(funded, Enhance(tool, it), content) }
            } ?: funded
    }
}

private fun spendVillage(
    state: GameState,
    content: GameContent,
): GameState {
    val built =
        spend(state, Sink.Village) { funded ->
            val lowest =
                Facility.entries
                    .filter { facilityCost(funded, it, content) != null }
                    .minByOrNull { facilityLevel(funded, it) }
            lowest?.let { upgradeFacility(funded, it, content) } ?: funded
        }
    return spend(built, Sink.Village) { investProject(it, it.gold, content) }
}

private fun suppliesLeft(
    state: GameState,
    content: GameContent,
): Boolean =
    CHARM_STOCK.any { (charm, stock) -> (state.items[charm] ?: 0) < stock } ||
        STOCKED_POTIONS.any { (state.items[it] ?: 0) < POTION_STOCK } ||
        buyTeamAccessory(state.copy(gold = Double.MAX_VALUE), content).accessories != state.accessories ||
        state.heroes[state.leader]?.let { skillLevel(it) < MAX_SKILL } == true

private fun passSupplies(state: GameState): GameState {
    val purse = state.purses[Sink.Supplies] ?: 0.0
    val training = (state.purses[Sink.Training] ?: 0.0) + purse
    return state.copy(purses = state.purses + (Sink.Supplies to 0.0) + (Sink.Training to training))
}

private fun spendSupplies(
    state: GameState,
    content: GameContent,
): GameState {
    val stocked =
        spend(state, Sink.Supplies) { funded ->
            val short =
                CHARM_STOCK.entries.firstOrNull { (charm, stock) ->
                    (funded.items[charm] ?: 0) < stock && itemPrice(funded, charm, content) <= funded.gold
                }
            if (short == null || !beastsOpen(funded, content)) funded else buyItem(funded, BuyItem(short.key), content)
        }
    val dressed = spend(stocked, Sink.Supplies) { buyTeamAccessory(it, content) }
    val brewed =
        spend(dressed, Sink.Supplies) { funded ->
            val short = STOCKED_POTIONS.firstOrNull { (funded.items[it] ?: 0) < POTION_STOCK }
            if (funded.stage >= POTION_STAGE && short != null) buyItem(funded, BuyItem(short), content) else funded
        }
    val leader = brewed.leader ?: return brewed
    val trained = spend(brewed, Sink.Supplies) { trainSkill(it, leader, content) }
    return if (suppliesLeft(trained, content)) trained else passSupplies(trained)
}
