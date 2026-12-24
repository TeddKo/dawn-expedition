package dawn.core.world

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 지형. */
@Serializable
data class Biome(
    val name: String,
    val places: List<String>,
    val scene: String,
)

/** 만든 땅의 첫 대목과 끝 대목. */
@Serializable
data class StoryEvent(
    val key: String,
    val begin: String,
    val end: String,
)

/** 만든 땅의 조합 재료. */
@Serializable
data class Parts(
    val biomes: List<Biome>,
    val adjectives: List<String>,
    val factions: List<String>,
    val titles: List<String>,
    val names: List<String>,
    val events: List<StoryEvent>,
    val echoes: List<String>,
    val hints: Map<TriggerKind, List<String>>,
)

/** 직접 쓴 소문. */
@Serializable
data class WrittenRumor(
    val hint: String,
    val trigger: Trigger,
    val land: String? = null,
)

/** 직접 쓴 땅. */
@Serializable
data class WrittenLand(
    val id: String,
    val name: String,
    val biome: String,
    val faction: String,
    val mid: String,
    val boss: String,
    val story: List<String>,
    val rumors: List<WrittenRumor>,
)

@Serializable
private data class LandsFile(
    val start: List<WrittenRumor>,
    val lands: List<WrittenLand>,
)

/** 직접 쓴 땅과 조합 재료. */
data class WorldContent(
    val start: List<WrittenRumor>,
    val lands: Map<String, WrittenLand>,
    val parts: Parts,
)

/** `lands.json`과 `parts.json`의 내용을 읽은 값. */
fun parseWorldContent(
    landsJson: String,
    partsJson: String,
): WorldContent {
    val file = Json.decodeFromString<LandsFile>(landsJson)
    return WorldContent(file.start, file.lands.associateBy { it.id }, Json.decodeFromString<Parts>(partsJson))
}
