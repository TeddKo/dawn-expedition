package dawn.core.game

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.core.world.WorldState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 저장 형식의 버전. */
const val SAVE_VERSION = 3

/** 원정대장의 성별. 능력에 영향 없음. */
enum class Gender { Female, Male, Undisclosed }

/** 캐릭터의 출전 설정. */
enum class FightMode { Auto, Always, Rest }

/** 환수 한 마리. 계열마다 하나이며 중복은 돌파. */
@Serializable
data class Pet(
    val species: String,
    val nature: String,
    val female: Boolean,
    val shiny: Boolean,
    val breakthrough: Int = 0,
    val xpTenths: Long = 0,
    val offeredNature: String? = null,
    val accessory: String? = null,
)

/** 특성 자리 하나. 고르기 전에는 `chosen`이 null. */
@Serializable
data class TraitSlot(
    val openedAt: Long,
    val candidates: List<String>,
    val chosen: String? = null,
    val changed: Boolean = false,
    val rerolls: Int = 0,
)

/** 직업 하나의 전직 선택. `chosen`은 갈래 0 또는 1. */
@Serializable
data class PathChoice(
    val openedAt: Long,
    val chosen: Int? = null,
    val changed: Boolean = false,
)

/** 도구 하나의 캐릭터. `tokens`와 `paid`의 키는 현지 날짜. */
@Serializable
data class Hero(
    val name: String,
    val gender: Gender,
    val look: Int,
    val job: String,
    val mainPet: String,
    val traits: List<TraitSlot>,
    val xp: Double = 0.0,
    val starlight: Long = 0,
    val eggs: Int = 1,
    val tokens: Map<Long, Long> = emptyMap(),
    val paid: Map<Long, Int> = emptyMap(),
    val paths: Map<String, PathChoice> = emptyMap(),
    val jobChangedDay: Long? = null,
    val gear: Map<Slot, Int> = emptyMap(),
    val enhance: Map<Slot, Int> = emptyMap(),
    val enhanceFails: Map<Slot, Int> = emptyMap(),
    val skills: Map<String, Int> = emptyMap(),
    val runes: List<Rune> = emptyList(),
)

/** 이미 받은 리셋 꾸러미. */
@Serializable
data class Bundle(
    val tool: Tool,
    val window: LimitWindow,
    val resetsAt: Long,
)

/**
 * 원정대의 저장 상태.
 *
 * `seen`은 도구와 날짜마다 이미 정산한 성장 토큰. 난수는 `seed`와 저장된 횟수로만 결정.
 */
@Serializable
data class GameState(
    val version: Int = SAVE_VERSION,
    val seed: Long = 0,
    val installedAt: Long = 0,
    val installDay: Long = 0,
    val installZone: Long? = null,
    val heroes: Map<Tool, Hero> = emptyMap(),
    val pets: Map<String, Pet> = emptyMap(),
    val companions: List<String?> = listOf(null, null),
    val leader: Tool? = null,
    val leaderSince: Long = 0,
    val pinned: Tool? = null,
    val modes: Map<Tool, FightMode> = emptyMap(),
    /** 아직 캐릭터가 없는 도구에 정해 둔 알 후보. */
    val eggOffers: Map<Tool, List<String>> = emptyMap(),
    val seen: Map<Tool, Map<Long, Long>> = emptyMap(),
    val zones: Map<Tool, Long> = emptyMap(),
    /** 이 날과 그 앞의 토큰 기록은 버렸고 다시 정산하지 않음. */
    val dayCut: Long = 0,
    val stage: Int = 1,
    val gold: Double = 0.0,
    val shards: Int = 0,
    val tickets: Int = 0,
    val ticketProgress: Int = 0,
    val sinceLegendary: Int = 0,
    val collectedAt: Long = 0,
    val bundles: List<Bundle> = emptyList(),
    /** 버린 꾸러미 기록의 가장 늦은 리셋 시각. 그 앞의 창은 다시 주지 않음. */
    val bundleCut: Long = 0,
    val shardWeeks: Set<Long> = emptySet(),
    val nextId: Int = 1,
    val bag: Map<Int, Gear> = emptyMap(),
    val sold: List<Sold> = emptyList(),
    val bought: Set<String> = emptySet(),
    val stones: Int = 0,
    val materials: Map<Material, Double> = emptyMap(),
    val items: Map<Consumable, Int> = emptyMap(),
    val workTools: Map<String, Int> = emptyMap(),
    val bossTokens: Map<String, Int> = emptyMap(),
    val summonPity: Int = 0,
    val runes: List<Rune> = emptyList(),
    val relics: Int = 0,
    val books: Double = 0.0,
    val huntUnits: Long = 0,
    val encounters: Int = 0,
    val captureFails: Int = 0,
    val beasts: Map<Int, Beast> = emptyMap(),
    val pinnedSlots: Set<Int> = emptySet(),
    val jobs: Map<String, Int> = emptyMap(),
    val pinnedJobs: Map<String, Int> = emptyMap(),
    val training: Int = 0,
    val facilities: Map<Facility, Int> = emptyMap(),
    val projects: Int = 0,
    val projectPaidHours: Double = 0.0,
    val lighthouse: Int = 0,
    val split: Map<Sink, Double> = emptyMap(),
    val reserve: Double = 0.0,
    val purses: Map<Sink, Double> = emptyMap(),
    /** 배분 비율에 들지 않아 따로 둔 골드. */
    val unshared: Double = 0.0,
    val cleared: Set<Int> = emptySet(),
    val slain: Set<String> = emptySet(),
    val thrones: Int = 0,
    val gates: Int = 0,
    val tower: Int = 0,
    val keys: Int = 0,
    val keyUnits: Long = 0,
    val favorite: Dungeon = Dungeon.Gold,
    val dungeons: Set<Dungeon> = emptySet(),
    val dungeonRuns: Int = 0,
    val labyrinths: Int = 0,
    val labyrinthAt: Long? = null,
    val labyrinthRuns: Int = 0,
    val accessories: Map<String, Int> = emptyMap(),
    val hunts: Int = 0,
    val captureTries: Int = 0,
    val summons: Int = 0,
    val tokenCrafts: Int = 0,
    val losses: Int = 0,
    val watched: Long = 0,
    val dex: Set<String> = emptySet(),
    val claimed: Set<String> = emptySet(),
    val abyss: Int = 0,
    val hiddenRooms: Set<Int> = emptySet(),
    val world: WorldState? = null,
    val landStep: Int = 0,
    val clearedLands: Set<String> = emptySet(),
    val rematches: Map<String, Int> = emptyMap(),
    val autoBoss: Boolean = true,
    val march: March = March(),
)

private const val SAVE_MAX_STAGE = 480
private const val SAVE_MAX_UNITS = 8 * 3_600_000L * 100
private const val COMPANION_SLOTS = 2
private val TOOL_MAPS = listOf("heroes", "modes", "seen", "zones", "eggOffers")
private val TOOL_FIELDS = listOf("leader", "pinned")

private val saveJson =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        allowSpecialFloatingPointValues = true
    }

/** 저장 파일을 읽은 결과. */
sealed interface SaveRead {
    /** 읽은 상태. 어긋난 값은 고친 뒤. */
    data class Loaded(
        val state: GameState,
    ) : SaveRead

    /** 더 새 버전의 앱이 쓴 저장. 덮어쓰면 안 됨. */
    data object Newer : SaveRead

    /** 깨진 저장. */
    data object Corrupt : SaveRead
}

/** 저장 파일에 쓸 글. */
fun encodeSave(state: GameState): String = saveJson.encodeToString(GameState.serializer(), state)

/** 저장 파일의 상태와 읽지 못한 까닭. 모르는 도구의 기록은 버림. */
fun readSave(text: String): SaveRead =
    runCatching {
        val root = saveJson.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: SAVE_VERSION
        if (version > SAVE_VERSION) {
            SaveRead.Newer
        } else {
            val state = saveJson.decodeFromJsonElement(GameState.serializer(), knownTools(root))
            SaveRead.Loaded(repair(state).copy(version = SAVE_VERSION))
        }
    }.getOrDefault(SaveRead.Corrupt)

/** 저장 파일의 상태. 읽을 수 없거나 앞선 버전이면 null. */
fun decodeSave(text: String): GameState? = (readSave(text) as? SaveRead.Loaded)?.state

private fun knownTools(root: JsonObject): JsonObject {
    val names = Tool.entries.map { it.name }.toSet()

    fun known(element: JsonElement?) = (element as? JsonPrimitive)?.content in names
    val fixed = root.toMutableMap()
    for (key in TOOL_MAPS) {
        (root[key] as? JsonObject)?.let { map -> fixed[key] = JsonObject(map.filterKeys { it in names }) }
    }
    for (key in TOOL_FIELDS) {
        if (key in root && !known(root[key])) fixed[key] = JsonNull
    }
    (root["bundles"] as? JsonArray)?.let { list ->
        fixed["bundles"] = JsonArray(list.filter { known((it as? JsonObject)?.get("tool")) })
    }
    return JsonObject(fixed)
}

private fun sane(value: Double): Double = if (value.isFinite() && value >= 0) value else 0.0

private fun <K> sane(values: Map<K, Double>): Map<K, Double> = values.mapValues { sane(it.value) }

private fun units(value: Long): Long = value.takeIf { it in 0..SAVE_MAX_UNITS } ?: 0

private fun repair(state: GameState): GameState =
    state.copy(
        stage = state.stage.coerceIn(1, SAVE_MAX_STAGE),
        companions = List(COMPANION_SLOTS) { state.companions.getOrNull(it) },
        gold = sane(state.gold),
        books = sane(state.books),
        reserve = sane(state.reserve),
        projectPaidHours = sane(state.projectPaidHours),
        unshared = sane(state.unshared),
        purses = sane(state.purses),
        materials = sane(state.materials),
        split = sane(state.split),
        huntUnits = units(state.huntUnits),
        keyUnits = units(state.keyUnits),
        watched = state.watched.coerceAtLeast(0),
        heroes = state.heroes.mapValues { it.value.copy(xp = sane(it.value.xp), eggs = maxOf(1, it.value.eggs)) },
        beasts = state.beasts.mapValues { it.value.copy(xp = sane(it.value.xp)) },
        bag = state.bag.mapValues { it.value.copy(worth = sane(it.value.worth)) },
        sold = state.sold.map { it.copy(price = sane(it.price)) },
    )
