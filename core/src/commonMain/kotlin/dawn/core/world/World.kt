package dawn.core.world

import kotlinx.serialization.Serializable

/** 소문을 채우는 조건의 종류. */
enum class TriggerKind { LandCleared, SpeciesCaught, FacilityLevels, TowerFloors, BossRematches, DaysTogether }

/** 소문의 조건. */
@Serializable
data class Trigger(
    val kind: TriggerKind,
    val count: Int = 1,
)

/** 게임에서 누적한 값. `rematches`는 땅 id별 보스 다시 잡기 횟수. */
@Serializable
data class WorldProgress(
    val clearedLands: Set<String> = emptySet(),
    val species: Int = 0,
    val facilityLevels: Int = 0,
    val towerFloors: Int = 0,
    val rematches: Map<String, Int> = emptyMap(),
    val days: Int = 0,
)

/**
 * 새 땅의 실마리. `baseline`은 생긴 순간의 누적 값.
 *
 * `id` 끝 번호는 직접 쓴 소문 목록의 순서라 그 목록은 뒤에 덧붙이기만 가능. 가리키는 땅은 저장하지 않음.
 */
@Serializable
data class Rumor(
    val id: String,
    val from: String?,
    val hint: String,
    val trigger: Trigger,
    val baseline: Int = 0,
)

/** 열린 땅. `closed`는 끝낸 뒤 다음 소문까지 만든 상태, `event`는 만든 땅의 사건. */
@Serializable
data class Land(
    val id: String,
    val parent: String?,
    val depth: Int,
    val name: String,
    val biome: String,
    val scene: String,
    val faction: String,
    val midBoss: String,
    val boss: String,
    val story: List<String>,
    val stage: Int,
    val event: String? = null,
    val closed: Boolean = false,
    val note: LandNote? = null,
)

/** 넓어지는 세계의 저장 상태. [dropped]는 오래돼 기록에서 뺀 땅의 수, [lines]는 만든 소문과 전설의 설명. */
@Serializable
data class WorldState(
    val seed: Long,
    val lands: List<Land> = emptyList(),
    val rumors: List<Rumor> = emptyList(),
    val ready: List<String> = emptyList(),
    val legends: List<String> = emptyList(),
    val dropped: Int = 0,
    val lines: Map<String, Line> = emptyMap(),
)
