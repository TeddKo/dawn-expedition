package dawn.core.game

import dawn.core.battle.TOP_FLOOR
import dawn.core.world.WorldRandom
import kotlin.math.min

private const val WEEK_MILLIS = 7 * 24 * 60 * 60_000L
private const val TOWER_STAGE = 10
private const val DUNGEON_STAGE = 20
private const val LABYRINTH_STAGE = 40

/** 밤의 왕좌를 여는 난이도의 수. */
internal const val THRONES = 4
private const val GUARDIAN_FLOORS = 10
private const val GUARDIAN_SHARDS = 200
private const val MID_SHARDS = 100
private const val LAND_SHARDS = 300
private const val FIRST_TOKENS = 5
private const val RETRY_PERCENT = 25
internal const val GATES = 3

/** 쌓이는 던전 열쇠의 최대 수. */
const val MAX_KEYS = 9
private const val KEY_UNITS = 8 * 3_600_000L * 100
private const val DUNGEON_GOLD_HOURS = 2
private const val DUNGEON_STONES = 10

/** 쌓이는 미궁 입장의 최대 수. */
const val MAX_LABYRINTHS = 3
private const val LABYRINTH_SHARDS = 100
private const val ACCESSORY_HOURS = 2
private const val ACCESSORY_PERCENT = 8.0
private const val ACCESSORY_MANA_PERCENT = 10.0
private val BOSS_POTIONS =
    listOf(Consumable.HealthPotion, Consumable.AttackPotion, Consumable.DefensePotion, Consumable.StaggerPotion)
private val POTIONS =
    BOSS_POTIONS + listOf(Consumable.ManaPotion, Consumable.Antidote, Consumable.ResistPotion, Consumable.Elixir)

/** 전투 콘텐츠의 종류. 물약 자동 사용의 기준. */
enum class Challenge { MidBoss, LandBoss, Throne, Tower, Labyrinth }

/** 던전 세 곳. */
enum class Dungeon { Gold, Forge, Library }

/** 동료 장신구의 유형. */
enum class AccessoryKind { Attack, Guard, Mana }

/** 동료 장신구의 키. [element]는 속성 이름. */
fun accessoryKey(
    element: String,
    kind: AccessoryKind,
): String = "$element/$kind"

/**
 * [challenge]에 들고 갈 물약. 가진 것만 종류마다 하나.
 *
 * 전투 엔진은 이 목록을 효과 키로 쓰고 결과 명령의 `used`에 그대로 담음.
 */
fun potionsFor(
    state: GameState,
    challenge: Challenge,
): List<Consumable> {
    fun has(item: Consumable) = (state.items[item] ?: 0) > 0
    val wanted =
        when (challenge) {
            Challenge.MidBoss, Challenge.LandBoss, Challenge.Tower -> {
                BOSS_POTIONS
            }

            Challenge.Throne -> {
                BOSS_POTIONS + Consumable.ResistPotion
            }

            Challenge.Labyrinth -> {
                val heal = if (has(Consumable.Elixir)) Consumable.Elixir else Consumable.HealthPotion
                listOf(heal, Consumable.ManaPotion, Consumable.Antidote, Consumable.ResistPotion)
            }
        }
    return wanted.filter(::has)
}

private fun drink(
    state: GameState,
    used: List<Consumable>,
): GameState =
    used.filter { it in POTIONS }.fold(state) { next, item ->
        val stock = next.items[item] ?: 0
        if (stock > 0) next.copy(items = next.items + (item to stock - 1)) else next
    }

private fun loseTicket(state: GameState): GameState {
    val lucky =
        state.heroes[state.leader]?.has(RETRY_TRAIT) == true &&
            WorldRandom(state.seed, "retry:${state.losses}").below(100) < RETRY_PERCENT
    return state.copy(tickets = state.tickets - if (lucky) 0 else 1, losses = state.losses + 1)
}

internal fun stageResult(
    state: GameState,
    command: StageResult,
    content: GameContent,
): GameState {
    val stage = command.stage
    if (stage !in 1..state.stage || stage in state.cleared) return state
    val rule = content.economy.stages
    val spot = (stage - 1) % rule.region + 1
    val land = spot == rule.region
    val mid = spot == rule.region / 2
    val elite = spot == rule.region / 4 || spot == rule.region * 3 / 4
    if (land && state.tickets < 1) return state
    val used = drink(state, command.used)
    if (!command.won) return if (land) loseTicket(used) else used
    val advance = stage == used.stage && stage % rule.perDifficulty != 0
    val moved = if (advance) used.copy(stage = min(rule.total, stage + 1)) else used
    if (!land && !mid && !elite) return moved
    val cleared = moved.copy(cleared = moved.cleared + stage)
    if (elite) return openBox(cleared, content, "elite:$stage")
    val names = if (land) content.landBosses else content.midBosses
    val boss = names[(stage - 1) / rule.region % names.size]
    val shards =
        when {
            boss in cleared.slain -> 0
            land -> LAND_SHARDS
            else -> MID_SHARDS
        }
    val paid =
        cleared.copy(
            slain = cleared.slain + boss,
            shards = cleared.shards + shards,
            bossTokens = cleared.bossTokens + (boss to (cleared.bossTokens[boss] ?: 0) + FIRST_TOKENS),
        )
    val grade = if (land) Grade.Epic else Grade.Rare
    return recharge(rewardGear(paid, grade, "boss:$stage", content), command.now)
}

internal fun bossRematch(
    state: GameState,
    command: BossRematch,
): GameState {
    if (command.boss !in state.slain || state.tickets < 1) return state
    val used = drink(state, command.used)
    if (!command.won) return loseTicket(used)
    val owned = used.bossTokens[command.boss] ?: 0
    return used.copy(tickets = used.tickets - 1, bossTokens = used.bossTokens + (command.boss to owned + 1))
}

internal fun throneResult(
    state: GameState,
    command: ThroneResult,
    content: GameContent,
): GameState {
    val rule = content.economy.stages
    val difficulty = state.stage / rule.perDifficulty
    val open =
        state.stage % rule.perDifficulty == 0 &&
            state.stage in state.cleared &&
            difficulty > state.thrones &&
            command.gate == state.gates + 1 &&
            command.gate <= GATES
    if (!open) return state
    val used = drink(state, command.used)
    if (!command.won) return used
    if (command.gate < GATES) return used.copy(gates = command.gate)
    val unlocked = used.copy(gates = 0, thrones = difficulty, stage = min(rule.total, used.stage + 1))
    return rewardGear(unlocked, Grade.Legendary, "throne:$difficulty", content)
}

internal fun towerCleared(
    state: GameState,
    command: TowerCleared,
): GameState {
    val floor = command.floor
    if (!towerOpen(state) || floor != state.tower + 1 || floor > TOP_FLOOR) return state
    val found = command.hidden && floor !in state.hiddenRooms
    val secret =
        if (found) state.copy(hiddenRooms = state.hiddenRooms + floor, books = state.books + 1) else state
    val climbed = drink(secret, command.used).copy(tower = floor)
    if (floor % GUARDIAN_FLOORS != 0) return climbed
    return climbed.copy(relics = climbed.relics + 1, shards = climbed.shards + GUARDIAN_SHARDS)
}

private fun dungeonReward(
    state: GameState,
    dungeon: Dungeon,
    content: GameContent,
): GameState {
    val next = state.copy(dungeonRuns = state.dungeonRuns + 1)
    return when (dungeon) {
        Dungeon.Gold -> {
            next.copy(gold = next.gold + goldPerHour(next, content) * DUNGEON_GOLD_HOURS)
        }

        Dungeon.Forge -> {
            openBox(next.copy(stones = next.stones + DUNGEON_STONES), content, "dungeon:${state.dungeonRuns}")
        }

        Dungeon.Library -> {
            next.copy(books = next.books + 1)
        }
    }
}

internal fun dungeonResult(
    state: GameState,
    command: DungeonResult,
    content: GameContent,
): GameState {
    if (state.stage <= DUNGEON_STAGE || state.keys < 1) return state
    val used = drink(state, command.used)
    if (!command.won) return used
    val paid = used.copy(keys = used.keys - 1, dungeons = used.dungeons + command.dungeon)
    return dungeonReward(paid, command.dungeon, content)
}

internal fun addKeys(
    state: GameState,
    units: Long,
    content: GameContent,
): GameState {
    if (state.stage <= DUNGEON_STAGE) return state
    var next = state.copy(keyUnits = state.keyUnits + units)
    while (next.keyUnits >= KEY_UNITS) {
        next = next.copy(keyUnits = next.keyUnits - KEY_UNITS)
        next = next.copy(keys = next.keys + 1)
    }
    val target = next.favorite.takeIf { it in next.dungeons } ?: next.dungeons.minOrNull() ?: return next
    while (next.keys > MAX_KEYS) {
        next = dungeonReward(next.copy(keys = next.keys - 1), target, content)
    }
    return next
}

internal fun towerOpen(state: GameState): Boolean = state.stage > TOWER_STAGE

internal fun dungeonsOpen(state: GameState): Boolean = state.stage > DUNGEON_STAGE

internal fun labyrinthOpen(state: GameState): Boolean = state.stage > LABYRINTH_STAGE

internal fun recharge(
    state: GameState,
    now: Long,
): GameState {
    if (state.stage <= LABYRINTH_STAGE) return state
    val since = state.labyrinthAt ?: return state.copy(labyrinths = 1, labyrinthAt = now)
    val weeks = (now - since) / WEEK_MILLIS
    if (weeks <= 0) return state
    val charges = min(MAX_LABYRINTHS.toLong(), state.labyrinths + weeks).toInt()
    val from = if (charges == MAX_LABYRINTHS) now else since + weeks * WEEK_MILLIS
    return state.copy(labyrinths = charges, labyrinthAt = from)
}

internal fun labyrinthFinished(
    state: GameState,
    command: LabyrinthFinished,
): GameState {
    val ready = recharge(state, command.now)
    if (ready.labyrinths < 1) return state
    val used = drink(ready, command.used)
    if (!command.won) return used
    val rune = Rune(WorldRandom(used.seed, "labyrinth:${used.labyrinthRuns}").pick(RuneKind.entries))
    return used.copy(
        labyrinths = used.labyrinths - 1,
        labyrinthRuns = used.labyrinthRuns + 1,
        shards = used.shards + LABYRINTH_SHARDS,
        runes = used.runes + rune,
    )
}

private fun elementOf(
    state: GameState,
    ref: String,
    content: GameContent,
): String? {
    val beast = state.beasts.values.firstOrNull { beastRef(it.id) == ref }
    if (beast != null) return content.beasts.firstOrNull { it.key == beast.species }?.element
    return if (ref in state.pets) content.species.firstOrNull { it.key == ref }?.element else null
}

private fun accessoryOf(
    state: GameState,
    ref: String,
): String? =
    state.pets[ref]?.accessory ?: state.beasts.values
        .firstOrNull { beastRef(it.id) == ref }
        ?.accessory

private fun wantedAccessory(
    state: GameState,
    ref: String,
    content: GameContent,
): String? {
    val element = elementOf(state, ref, content) ?: return null
    val beast = state.beasts.values.firstOrNull { beastRef(it.id) == ref }
    val role =
        if (beast != null) {
            content.beasts.firstOrNull { it.key == beast.species }?.role
        } else {
            content.species.firstOrNull { it.key == ref }?.role
        }
    val kind =
        when (role) {
            "수호" -> AccessoryKind.Guard
            "치유" -> AccessoryKind.Mana
            else -> AccessoryKind.Attack
        }
    return accessoryKey(element, kind)
}

private fun bareMembers(state: GameState): List<String> =
    (listOfNotNull(leaderPet(state)?.species) + state.companions.filterNotNull())
        .distinct()
        .filter { accessoryOf(state, it) == null }

private fun GameState.stock(
    key: String,
    change: Int,
): GameState = copy(accessories = accessories + (key to (accessories[key] ?: 0) + change))

internal fun accessoryCost(
    state: GameState,
    content: GameContent,
): Double = goldPerHour(state, content) * ACCESSORY_HOURS

internal fun buyAccessory(
    state: GameState,
    command: BuyAccessory,
    content: GameContent,
): GameState {
    val known =
        content.species.any { species ->
            AccessoryKind.entries.any { accessoryKey(species.element, it) == command.key }
        }
    val cost = accessoryCost(state, content)
    if (!known || state.gold < cost) return state
    return state.copy(gold = state.gold - cost).stock(command.key, 1)
}

internal fun equipAccessory(
    state: GameState,
    command: EquipAccessory,
    content: GameContent,
): GameState {
    val element = elementOf(state, command.ref, content) ?: return state
    val key = command.key
    val fits = key == null || (key.startsWith("$element/") && (state.accessories[key] ?: 0) > 0)
    if (!fits) return state
    var next = state
    accessoryOf(state, command.ref)?.let { next = next.stock(it, 1) }
    if (key != null) next = next.stock(key, -1)
    val pet = next.pets[command.ref]
    if (pet != null) return next.copy(pets = next.pets + (pet.species to pet.copy(accessory = key)))
    val beast = next.beasts.values.firstOrNull { beastRef(it.id) == command.ref } ?: return state
    return next.copy(beasts = next.beasts + (beast.id to beast.copy(accessory = key)))
}

internal fun buyTeamAccessory(
    state: GameState,
    content: GameContent,
): GameState {
    val short =
        bareMembers(state)
            .mapNotNull { wantedAccessory(state, it, content) }
            .groupingBy { it }
            .eachCount()
            .entries
            .firstOrNull { (key, count) -> (state.accessories[key] ?: 0) < count } ?: return state
    return buyAccessory(state, BuyAccessory(short.key), content)
}

internal fun equipTeam(
    state: GameState,
    content: GameContent,
): GameState =
    bareMembers(state).fold(state) { next, ref ->
        val key = wantedAccessory(next, ref, content)
        if (key == null) next else equipAccessory(next, EquipAccessory(ref, key), content)
    }

internal fun accessoryBonus(key: String?): Map<Modifier, Double> =
    when (key?.substringAfter('/')) {
        AccessoryKind.Attack.name -> mapOf(Modifier.Attack to ACCESSORY_PERCENT)
        AccessoryKind.Guard.name -> mapOf(Modifier.Health to ACCESSORY_PERCENT)
        AccessoryKind.Mana.name -> mapOf(Modifier.Mana to ACCESSORY_MANA_PERCENT)
        else -> emptyMap()
    }
