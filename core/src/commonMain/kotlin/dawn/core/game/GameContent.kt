package dawn.core.game

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** 환수의 희귀도. */
@Serializable
enum class Rarity {
    @SerialName("일반")
    Common,

    @SerialName("희귀")
    Rare,

    @SerialName("전설")
    Legendary,
}

/** 환수 한 계열. `names`는 성장 단계 순서. */
@Serializable
data class Species(
    val key: String,
    val names: List<String>,
    val rarity: Rarity,
    val element: String,
    val role: String,
)

/** 마물 한 종. `grade`는 일반 또는 정예. */
@Serializable
data class BeastSpecies(
    val key: String,
    val land: String,
    val element: String,
    val role: String,
    val grade: String,
    val aptitudes: List<String>,
)

/** 별빛 환산값. */
@Serializable
data class StarlightRule(
    @SerialName("per_day") val perDay: Int,
    val tokens: Long,
)

/** 도전권 규칙. */
@Serializable
data class TicketRule(
    val max: Int,
    val starlight: Int,
    val weekly: Int,
)

/** 레벨 필요 경험치 계수와 난이도별 상한. */
@Serializable
data class LevelRule(
    val xp: List<Double>,
    val caps: List<Int>,
)

/** 스테이지 수. */
@Serializable
data class StageRule(
    @SerialName("per_difficulty") val perDifficulty: Int,
    val total: Int,
    val region: Int,
)

/** 원정대장의 시간 경험치와 능력치. `bonus`는 [레벨, 배율] 목록. */
@Serializable
data class HeroRule(
    @SerialName("xp_per_hour") val xpPerHour: Double,
    @SerialName("xp_growth") val xpGrowth: Double,
    @SerialName("xp_stage_cap") val xpStageCap: Int,
    @SerialName("level_growth") val levelGrowth: Double,
    val bonus: List<List<Double>>,
    @SerialName("region_bonus") val regionBonus: Double,
)

/** 환수 경험치와 동료 자리. `openStages`의 첫 값은 메인 환수 자리. */
@Serializable
data class PetRule(
    @SerialName("xp_share") val xpShare: List<Double>,
    @SerialName("difficulty_xp_bonus") val difficultyXpBonus: Double,
    @SerialName("open_stages") val openStages: List<Int>,
    @SerialName("level_growth") val levelGrowth: Double,
    val bonus: List<List<Double>>,
)

/** 팀 단련. */
@Serializable
data class TrainingRule(
    val cost: Double,
    val growth: Double,
    val power: Double,
)

/** 강화. 비용은 시간분. */
@Serializable
data class EnhanceRule(
    val cost: Double,
    val growth: Double,
    val caps: List<Int>,
    val power: Double,
)

/** 마을 시설. */
@Serializable
data class FacilityRule(
    @SerialName("open_stages") val openStages: List<Int>,
    val cost: List<Double>,
    @SerialName("stage_floor") val stageFloor: Int,
    @SerialName("work_bonus") val workBonus: Double,
)

/** 마을 사업. 비용은 시간분. */
@Serializable
data class ProjectRule(
    val cost: Double,
    val growth: Double,
    val kinds: Int,
    val big: Double,
    @SerialName("equipment_share") val equipmentShare: Double,
)

/** 일터. */
@Serializable
data class WorkRule(
    @SerialName("first_slots") val firstSlots: Int,
    @SerialName("max_slots") val maxSlots: Int,
    val rate: Double,
    val aptitude: Double,
)

/** 마물. */
@Serializable
data class MonsterRule(
    @SerialName("open_level") val openLevel: Int,
    @SerialName("xp_share") val xpShare: Double,
)

/** 대성공 확률과 그때 버는 시간. */
@Serializable
data class Jackpot(
    val chance: Double,
    val hours: Double,
)

/** 일 하나. `when`의 항목은 [상황, 배율]. */
@Serializable
data class Job(
    val name: String,
    val aptitude: String,
    val rate: Double,
    val jackpot: Jackpot? = null,
    @SerialName("when") val situations: List<List<JsonElement>>,
)

/** 시간대, 날씨, 마을 소식의 비중과 일 목록. */
@Serializable
data class WorkBoard(
    val weather: Map<String, Int>,
    val news: Map<String, Int>,
    val list: List<Job>,
)

/** 판매와 제작. */
@Serializable
data class TradeRule(
    @SerialName("sell_rate") val sellRate: Double,
    @SerialName("market_bonus") val marketBonus: Double,
    @SerialName("craft_discount") val craftDiscount: Double,
)

/** 합성 수수료(시간분). */
@Serializable
data class CombineRule(
    val count: Int,
    val fee: Double,
)

/** 상점 물건의 가격(시간분). */
@Serializable
data class ItemRule(
    val name: String,
    val price: Double? = null,
    val combine: CombineRule? = null,
)

/** 사냥 골드. */
@Serializable
data class GoldRule(
    val base: Double,
    val growth: Double,
)

/** `economy.json` 가운데 게임에 쓰는 수치. */
@Serializable
data class Economy(
    val starlight: StarlightRule,
    val tickets: TicketRule,
    val level: LevelRule,
    val stages: StageRule,
    val hero: HeroRule,
    val pet: PetRule,
    val gold: GoldRule,
    val split: Map<String, Double>,
    val training: TrainingRule,
    val enhance: EnhanceRule,
    val facility: FacilityRule,
    val project: ProjectRule,
    val work: WorkRule,
    val monster: MonsterRule,
    val jobs: WorkBoard,
    val trade: TradeRule,
    val items: List<ItemRule>,
)

/** 게임에 쓰는 콘텐츠 데이터. 직업은 키, 특성과 성격은 이름이 식별자. */
data class GameContent(
    val species: List<Species>,
    val jobs: List<String>,
    val traits: List<String>,
    val natures: List<String>,
    val economy: Economy,
    val beasts: List<BeastSpecies>,
    val traitBonus: Map<String, Map<String, Int>>,
    val natureBonus: Map<String, Map<String, Int>>,
    val midBosses: List<String>,
    val landBosses: List<String>,
)

@Serializable
private data class Named(
    val name: String,
    val bonus: Map<String, Int> = emptyMap(),
)

@Serializable
private data class Keyed(
    val key: String,
)

@Serializable
private data class KeepersFile(
    val jobs: List<Keyed>,
    val traits: List<Named>,
    val natures: List<Named>,
)

@Serializable
private data class BossesFile(
    val mid: List<Named>,
    val land: List<Named>,
)

private val lenient = Json { ignoreUnknownKeys = true }

/** `monsters.json`, `keepers.json`, `economy.json`, `beasts.json`, `bosses.json`의 내용을 읽은 값. */
fun parseGameContent(
    monstersJson: String,
    keepersJson: String,
    economyJson: String,
    beastsJson: String,
    bossesJson: String,
): GameContent {
    val bosses = lenient.decodeFromString<BossesFile>(bossesJson)
    val keepers = lenient.decodeFromString<KeepersFile>(keepersJson)
    return GameContent(
        species = lenient.decodeFromString<List<Species>>(monstersJson),
        jobs = keepers.jobs.map { it.key },
        traits = keepers.traits.map { it.name },
        natures = keepers.natures.map { it.name },
        economy = lenient.decodeFromString<Economy>(economyJson),
        beasts = lenient.decodeFromString<List<BeastSpecies>>(beastsJson),
        traitBonus = keepers.traits.associate { it.name to it.bonus },
        natureBonus = keepers.natures.associate { it.name to it.bonus },
        midBosses = bosses.mid.map { it.name },
        landBosses = bosses.land.map { it.name },
    )
}
