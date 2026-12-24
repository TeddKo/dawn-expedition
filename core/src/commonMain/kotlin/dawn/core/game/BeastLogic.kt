package dawn.core.game

import dawn.core.world.WorldRandom
import kotlin.math.pow

private const val MAX_ENCOUNTERS = 12
private const val SURE_AFTER = 5
private const val PEN_SIZE = 30
private const val PEN_STEP = 5
internal const val MAX_STARS = 5
internal const val RELEASE_COUNT = 5
private const val TRAIN_GAP = 5
private const val TRAIN_HOURS = 0.2
private const val FEED_LEVELS = 0.5
private const val ELITE = "정예"
private val STAR_ODDS = listOf(40, 30, 18, 9, 3)
private val CHARM_ODDS =
    mapOf(
        Consumable.WoodCharm to (20 to 10),
        Consumable.SilverCharm to (40 to 20),
        Consumable.GoldCharm to (70 to 35),
    )

/** 원정대장의 레벨. */
fun leaderLevel(
    state: GameState,
    content: GameContent,
): Int = state.leader?.let { heroLevel(state, it, content) } ?: 0

/** 원정대 전체에서 가장 높은 캐릭터 레벨. 마물과 일터, 마을을 여는 기준이며 마물 레벨의 상한. */
fun partyLevel(
    state: GameState,
    content: GameContent,
): Int = state.heroes.keys.maxOfOrNull { heroLevel(state, it, content) } ?: 0

internal fun beastsOpen(
    state: GameState,
    content: GameContent,
): Boolean = partyLevel(state, content) >= content.economy.monster.openLevel

/** 마물의 레벨. 원정대의 최고 캐릭터 레벨을 넘지 않음. */
fun beastLevel(
    state: GameState,
    beast: Beast,
    content: GameContent,
): Int {
    val rule = content.economy.level
    return minOf(levelOf(beast.xp, rule.caps.last(), rule.xp[0], rule.xp[1]), partyLevel(state, content))
}

/** 우리에 둘 수 있는 마물 수. */
fun penSize(state: GameState): Int = PEN_SIZE + PEN_STEP * facilityLevel(state, Facility.Pen)

internal fun encounter(
    state: GameState,
    content: GameContent,
): GameState {
    if (!beastsOpen(state, content)) return state
    var next = state.copy(encounters = minOf(MAX_ENCOUNTERS, state.encounters + 1))
    while (next.encounters > 0) {
        next = capture(next, content) ?: break
    }
    return next
}

private fun capture(
    state: GameState,
    content: GameContent,
): GameState? {
    val random = WorldRandom(state.seed, "capture:${state.captureTries}")
    val lands = content.beasts.map { it.land }.distinct()
    val land = lands[regionOf(state, content) % lands.size]
    val species = random.pick(content.beasts.filter { it.land == land })
    val elite = species.grade == ELITE
    val preferred =
        when {
            state.beasts.values.any { it.species == species.key } -> Consumable.WoodCharm
            elite -> Consumable.GoldCharm
            else -> Consumable.SilverCharm
        }
    val charm =
        CHARM_ODDS.keys.filter { (state.items[it] ?: 0) > 0 }.let { held ->
            held.lastOrNull { it.ordinal <= preferred.ordinal } ?: held.firstOrNull()
        } ?: return null
    val (common, rare) = CHARM_ODDS.getValue(charm)
    val caught = state.captureFails >= SURE_AFTER || random.below(100) < if (elite) rare else common
    val spent =
        state.copy(
            captureTries = state.captureTries + 1,
            encounters = state.encounters - 1,
            items = state.items + (charm to (state.items[charm] ?: 0) - 1),
            captureFails = if (caught) 0 else state.captureFails + 1,
        )
    if (!caught) return spent
    var roll = random.below(100)
    val stars = STAR_ODDS.indexOfFirst { odds -> (roll < odds).also { roll -= odds } } + 1
    val beast = Beast(spent.nextId, species.key, stars)
    return trimPen(
        spent.copy(
            nextId = spent.nextId + 1,
            beasts = spent.beasts + (beast.id to beast),
            dex = spent.dex + species.key,
        ),
    )
}

private fun trimPen(state: GameState): GameState {
    if (state.beasts.size <= penSize(state)) return state
    val weakest =
        state.beasts.values
            .filter { !it.locked && beastRef(it.id) !in state.companions }
            .minByOrNull { it.stars } ?: return state
    return removeBeasts(state, setOf(weakest.id))
}

private fun removeBeasts(
    state: GameState,
    ids: Set<Int>,
): GameState {
    val tools = ids.mapNotNull { state.beasts[it]?.tool }
    val refs = ids.map(::beastRef).toSet()
    val accessories = ids.mapNotNull { state.beasts[it]?.accessory }
    return state.copy(
        accessories = accessories.fold(state.accessories) { all, key -> all + (key to (all[key] ?: 0) + 1) },
        beasts = state.beasts - ids,
        workTools = tools.fold(state.workTools) { all, key -> all + (key to (all[key] ?: 0) + 1) },
        companions = state.companions.map { if (it in refs) null else it },
        jobs = state.jobs.filterValues { it !in ids },
        pinnedJobs = state.pinnedJobs.filterValues { it !in ids },
    )
}

/** 놓아줄 수 없는 마물. 잠금, 동료, 일터에 지정한 마물. */
internal fun held(
    state: GameState,
    beast: Beast,
): Boolean = beast.locked || beastRef(beast.id) in state.companions || beast.id in state.pinnedJobs.values

/**
 * [keep]의 자질을 올릴 때 자동으로 놓아줄 마물. 다섯이 안 되면 빈 목록.
 *
 * 놓아줄 수 없는 마물, [keep]보다 자질이 높은 마물, 작업 도구를 든 마물은 고르지 않음.
 */
fun releaseOthers(
    state: GameState,
    keep: Int,
): List<Int> {
    val kept = state.beasts[keep] ?: return emptyList()
    val spare =
        state.beasts.values
            .filter { it.id != keep && it.species == kept.species && it.stars <= kept.stars && it.tool == null }
            .filterNot { held(state, it) }
            .sortedWith(compareBy({ it.stars }, { it.xp }, { it.id }))
    return if (spare.size < RELEASE_COUNT) emptyList() else spare.take(RELEASE_COUNT).map { it.id }
}

internal fun release(
    state: GameState,
    command: Release,
): GameState {
    val keep = state.beasts[command.keep] ?: return state
    val others = command.others.toSet()
    val valid =
        keep.stars < MAX_STARS &&
            others.size == RELEASE_COUNT &&
            command.keep !in others &&
            others.all { id ->
                val other = state.beasts[id]
                other != null && !held(state, other) && other.species == keep.species
            }
    if (!valid) return state
    val grown = state.copy(beasts = state.beasts + (keep.id to keep.copy(stars = keep.stars + 1)))
    return removeBeasts(grown, others)
}

internal fun trainBeastCost(
    state: GameState,
    beast: Beast,
    content: GameContent,
): Double? {
    val level = beastLevel(state, beast, content)
    val target = partyLevel(state, content) - TRAIN_GAP
    return if (level >= target) null else TRAIN_HOURS * (target - level) * goldPerHour(state, content)
}

internal fun trainBeast(
    state: GameState,
    command: TrainBeast,
    content: GameContent,
): GameState {
    val beast = state.beasts[command.id] ?: return state
    val target = partyLevel(state, content) - TRAIN_GAP
    val cost = trainBeastCost(state, beast, content) ?: return state
    if (state.gold < cost) return state
    val rule = content.economy.level
    val xp = (1 until target).sumOf { rule.xp[0] * it.toDouble().pow(rule.xp[1]) }
    return state.copy(gold = state.gold - cost, beasts = state.beasts + (beast.id to beast.copy(xp = xp)))
}

internal fun feedBeast(
    state: GameState,
    command: FeedBeast,
    content: GameContent,
): GameState {
    val beast = state.beasts[command.id] ?: return state
    val stock = state.items[Consumable.BeastFeed] ?: 0
    if (stock <= 0) return state
    val rule = content.economy.level
    val xp = FEED_LEVELS * rule.xp[0] * beastLevel(state, beast, content).toDouble().pow(rule.xp[1])
    return state.copy(
        items = state.items + (Consumable.BeastFeed to stock - 1),
        beasts = state.beasts + (beast.id to beast.copy(xp = beast.xp + xp)),
    )
}

internal fun assignJob(
    state: GameState,
    command: AssignJob,
    content: GameContent,
): GameState {
    if (command.id !in state.beasts) return state
    val cleared = state.pinnedJobs.filterValues { it != command.id }
    val job = command.job ?: return state.copy(pinnedJobs = cleared)
    val known =
        content.economy.jobs.list
            .any { it.name == job }
    val full = job !in cleared && cleared.size >= jobSlots(state, content)
    if (!known || full || beastRef(command.id) in state.companions) return state
    return state.copy(pinnedJobs = cleared + (job to command.id))
}

internal fun equipWorkTool(
    state: GameState,
    command: EquipWorkTool,
): GameState {
    val beast = state.beasts[command.id] ?: return state
    val key = command.tool
    if (key != null && (state.workTools[key] ?: 0) <= 0) return state
    val stock = state.workTools.toMutableMap()
    beast.tool?.let { stock[it] = (stock[it] ?: 0) + 1 }
    key?.let { stock[it] = (stock[it] ?: 0) - 1 }
    return state.copy(workTools = stock, beasts = state.beasts + (beast.id to beast.copy(tool = key)))
}
