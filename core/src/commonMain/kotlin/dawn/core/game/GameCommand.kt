package dawn.core.game

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.core.world.WorldState
import kotlinx.serialization.Serializable

/** 상태를 바꾸는 명령. 시각은 epoch 밀리초, 날짜는 현지 날짜의 epoch day. */
sealed interface GameCommand

/** 첫 실행. `usedBefore`는 설치한 날에 이미 쓴 도구별 성장 토큰. */
data class FirstRun(
    val tool: Tool,
    val seed: Long,
    val name: String,
    val gender: Gender,
    val look: Int,
    val job: String,
    val trait: String,
    val egg: String,
    val now: Long,
    val day: Long,
    val usedBefore: Map<Tool, Long>,
) : GameCommand

/** 사용 기록이 읽힌 도구의 원정대원 만들기. */
data class CreateHero(
    val tool: Tool,
    val name: String,
    val gender: Gender,
    val look: Int,
    val job: String,
    val trait: String,
    val egg: String,
    val now: Long,
) : GameCommand

/**
 * 도구 하나에서 읽은 성장 토큰.
 *
 * [days]는 현지 날짜별 합계. [beforeInstall]은 그중 설치한 날의 설치 시각 전 합계이며
 * 읽을 때마다 필수. 빠뜨리면 설치 전 사용량이 성장에 들어감.
 */
data class ToolUsage(
    val days: Map<Long, Long>,
    val beforeInstall: Long,
)

/**
 * 도구와 날짜별 성장 토큰 합계의 정산. 같은 값을 다시 보내도 무해.
 *
 * [zoneOffset]은 날짜를 나눈 시간대. 바뀐 첫 정산은 날짜별이 아니라 합계의 증가분을 지급하므로
 * 새 시간대로 다시 나눈 남은 날을 모두 담아야 함.
 */
data class Settle(
    val tokens: Map<Tool, ToolUsage>,
    val now: Long,
    val zoneOffset: Long,
) : GameCommand

/** 원정 속도와 원정대장이 같은 구간. 속도 0은 원정 정지. */
@Serializable
data class HuntPeriod(
    val start: Long,
    val end: Long,
    val speedPercent: Int,
    val leader: Tool?,
    /** 이 구간에서 도달해 있는 스테이지. 0이면 그대로. 이기지 못한 지역 보스나 왕좌를 넘지 않음. */
    val stage: Int = 0,
)

/**
 * 마지막 수령 뒤의 사냥, 일터, 전리품, 포획. 12시간 상한은 [periods] 전체에 한 번.
 *
 * [zoneOffset]은 일터의 시간대를 정하는 현지 시차(밀리초).
 */
data class Collect(
    val periods: List<HuntPeriod>,
    val now: Long,
    val zoneOffset: Long,
) : GameCommand

/** 최근 10분의 도구별 토큰과 쉬는 도구. 원정대장을 정하는 입력. */
data class Activity(
    val now: Long,
    val recent: Map<Tool, Long>,
    val retired: Set<Tool>,
) : GameCommand

/** 원정대장 고정. null이면 자동. */
data class PinLeader(
    val tool: Tool?,
    val now: Long,
) : GameCommand

/** 캐릭터의 출전 설정. */
data class SetFightMode(
    val tool: Tool,
    val mode: FightMode,
) : GameCommand

/** 성별과 모습 바꾸기. */
data class SetAppearance(
    val tool: Tool,
    val gender: Gender,
    val look: Int,
) : GameCommand

/** 캐릭터 이름의 최대 글자 수. */
const val NAME_LIMIT = 16

/** 이름의 글자 수. 그림 글자처럼 둘로 나뉜 것은 하나로 셈. */
fun nameLength(name: String): Int = name.count { !it.isLowSurrogate() }

/** 캐릭터 이름 바꾸기. 만들 때처럼 빈 이름은 안 되고 [NAME_LIMIT]자까지. */
data class RenameHero(
    val tool: Tool,
    val name: String,
) : GameCommand

/** 하루 한 번의 무료 직업 변경. */
data class ChangeJob(
    val tool: Tool,
    val job: String,
    val day: Long,
    val now: Long,
) : GameCommand

/** 지금 직업의 전직 갈래 고르기. 고른 뒤 한 번만 변경 가능. */
data class ChoosePath(
    val tool: Tool,
    val path: Int,
) : GameCommand

/** 특성 자리의 후보 고르기. 고른 뒤 한 번만 변경 가능. */
data class ChooseTrait(
    val tool: Tool,
    val slot: Int,
    val trait: String,
) : GameCommand

/** 별조각으로 특성 후보 다시 뽑기. */
data class RerollTraits(
    val tool: Tool,
    val slot: Int,
) : GameCommand

/** 중복으로 제안된 성격을 받거나 버리기. */
data class ChooseNature(
    val species: String,
    val takeNew: Boolean,
) : GameCommand

/** 동료 자리 0 또는 1 고정. 환수의 계열이나 [beastRef]. null이면 빈 채로 고정. */
data class SetCompanion(
    val slot: Int,
    val species: String?,
) : GameCommand

/** 사용한 한도 창의 끝. `day`는 리셋한 현지 날짜, `estimated`는 한도 정보 없이 잡은 창. */
data class WindowEnded(
    val tool: Tool,
    val window: LimitWindow,
    val resetsAt: Long,
    val day: Long,
    val now: Long,
    val estimated: Boolean = false,
) : GameCommand

/** 동료 자리를 자동 편성으로 되돌리기. */
data class UnpinCompanion(
    val slot: Int,
) : GameCommand

/** 팀 단련 한 번. */
data object BuyTraining : GameCommand

/** 시설 한 단계 올리기. */
data class UpgradeFacility(
    val facility: Facility,
) : GameCommand

/** 마을 사업에 골드 대기. */
data class InvestProject(
    val gold: Double,
) : GameCommand

/** 등대에 골드 바치기. */
data object OfferLighthouse : GameCommand

/** 자동 배분 비율(합 1 이하)과 남겨 둘 골드. [split]이 비면 균형. */
data class SetSpending(
    val split: Map<Sink, Double>,
    val reserve: Double,
) : GameCommand

/** 배분한 몫으로 자동 소비. */
data object AutoSpend : GameCommand

/** 장비 자동 착용과 정리, 재료 자동 판매, 동료 자동 편성. */
data class Tidy(
    val now: Long,
) : GameCommand

/** 상점이나 떠돌이 상인의 장비 사기. [offer]는 [shopOffers]의 식별자. */
data class BuyGear(
    val offer: String,
    val now: Long,
) : GameCommand

/** 소모품 사기. */
data class BuyItem(
    val item: Consumable,
    val count: Int = 1,
) : GameCommand

/** 소모품 제작. */
data class CraftItem(
    val item: Consumable,
    val count: Int = 1,
) : GameCommand

/** 작업 도구 사기 또는 제작. */
data class GetWorkTool(
    val job: String,
    val tier: Int,
    val craft: Boolean,
) : GameCommand

/** 가방의 장비 팔기. */
data class Sell(
    val id: Int,
) : GameCommand

/** 방금 판 장비를 받은 값에 되사기. */
data class BuyBack(
    val id: Int,
) : GameCommand

/** 재료를 지금 시세에 팔기. */
data class SellMaterial(
    val material: Material,
    val count: Int,
    val now: Long,
) : GameCommand

/** 장비를 강화석으로 분해. */
data class Melt(
    val id: Int,
) : GameCommand

/** 가방의 장비 착용. */
data class Equip(
    val tool: Tool,
    val id: Int,
) : GameCommand

/** 장비 잠금. */
data class LockGear(
    val id: Int,
    val locked: Boolean,
) : GameCommand

/** 캐릭터의 칸 강화. */
data class Enhance(
    val tool: Tool,
    val slot: Slot,
) : GameCommand

/** [index]번 옵션 다시 뽑기. */
data class Reforge(
    val id: Int,
    val index: Int,
) : GameCommand

/** 재련 결과 고르기. */
data class ChooseReforge(
    val id: Int,
    val takeNew: Boolean,
) : GameCommand

/** 같은 등급 셋 합성. */
data class Combine(
    val ids: List<Int>,
) : GameCommand

/** 별조각 100개 소환. */
data object Summon : GameCommand

/** 증표로 영웅이나 전설 장비 만들기. */
data class CraftFromTokens(
    val boss: String,
    val slot: Slot,
    val grade: Grade,
) : GameCommand

/** 광석을 강화석으로 정제. */
data class RefineStones(
    val count: Int,
) : GameCommand

/** 같은 룬 셋을 한 단계 높은 룬으로 합성. */
data class CombineRunes(
    val rune: Rune,
) : GameCommand

/** 캐릭터에 낄 룬 전체. */
data class SocketRunes(
    val tool: Tool,
    val runes: List<Rune>,
) : GameCommand

/** 지금 직업의 스킬 수련 한 단계. */
data class TrainSkill(
    val tool: Tool,
) : GameCommand

/** 같은 종 다섯을 놓아주고 [keep]의 자질 올리기. */
data class Release(
    val keep: Int,
    val others: List<Int>,
) : GameCommand

/** 마물 잠금. */
data class LockBeast(
    val id: Int,
    val locked: Boolean,
) : GameCommand

/** 마물을 원정대 최고 레벨보다 5레벨 낮은 곳까지 훈련. */
data class TrainBeast(
    val id: Int,
) : GameCommand

/** 마물에게 먹이 하나 주기. */
data class FeedBeast(
    val id: Int,
) : GameCommand

/** 일 고정. [job]이 null이면 자동 배치로 되돌리기. */
data class AssignJob(
    val id: Int,
    val job: String?,
) : GameCommand

/** 작업 도구 끼우기. null이면 빼기. */
data class EquipWorkTool(
    val id: Int,
    val tool: String?,
) : GameCommand

/** [stage]번 스테이지의 승패. 중간보스와 지역 보스의 첫 승리는 한 번만 보상. */
data class StageResult(
    val stage: Int,
    val won: Boolean,
    val now: Long,
    val used: List<Consumable> = emptyList(),
) : GameCommand

/** 이긴 보스와 다시 싸운 결과. 도전권 1장 소모. */
data class BossRematch(
    val boss: String,
    val won: Boolean,
    val used: List<Consumable> = emptyList(),
) : GameCommand

/** 밤의 왕좌 관문 1~3의 결과. 셋째 관문을 이기면 다음 난이도 개방. */
data class ThroneResult(
    val gate: Int,
    val won: Boolean,
    val used: List<Consumable> = emptyList(),
) : GameCommand

/** 별의 탑 [floor]층 통과. */
data class TowerCleared(
    val floor: Int,
    val used: List<Consumable> = emptyList(),
    val hidden: Boolean = false,
) : GameCommand

/** 업적과 도감 보상 받기. */
data object ClaimRecords : GameCommand

/** 지금 새 땅의 [step]번 통과. */
data class LandStepCleared(
    val land: String,
    val step: Int,
) : GameCommand

/** 끝낸 새 땅 보스를 다시 잡은 결과. 도전권 1장 소모. */
data class LandRematch(
    val land: String,
    val won: Boolean,
) : GameCommand

/** 심연의 [depth]층 통과. */
data class AbyssCleared(
    val depth: Int,
) : GameCommand

/** 새 땅과 소문의 새 상태. */
data class UpdateWorld(
    val world: WorldState,
) : GameCommand

/** 지역 보스 자동 도전 켜고 끄기. */
data class SetAutoBoss(
    val on: Boolean,
) : GameCommand

/** 던전 결과. 이긴 때만 열쇠 소모. 한 번 이긴 던전은 전투 없이 승리로 보냄. */
data class DungeonResult(
    val dungeon: Dungeon,
    val won: Boolean,
    val used: List<Consumable> = emptyList(),
) : GameCommand

/** 열쇠가 가득 찼을 때 자동으로 도는 던전. */
data class SetFavoriteDungeon(
    val dungeon: Dungeon,
) : GameCommand

/** 심연의 미궁 결과. 끝까지 통과한 때만 입장 1회분 소모. */
data class LabyrinthFinished(
    val won: Boolean,
    val now: Long,
    val used: List<Consumable> = emptyList(),
) : GameCommand

/** 동료 장신구 사기. [key]는 [accessoryKey]. */
data class BuyAccessory(
    val key: String,
) : GameCommand

/** 환수의 계열이나 [beastRef]에 장신구 끼우기. null이면 빼기. */
data class EquipAccessory(
    val ref: String,
    val key: String?,
) : GameCommand
