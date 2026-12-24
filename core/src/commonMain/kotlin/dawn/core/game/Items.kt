package dawn.core.game

import kotlinx.serialization.Serializable

/** 원정대장의 장비 여덟 칸. */
enum class Slot { Weapon, Offhand, Helm, Armor, Gloves, Boots, Necklace, Ring }

/** 장비 등급. */
enum class Grade { Common, Rare, Epic, Legendary, Mythic }

/** 능력치에 더하는 퍼센트 항목. */
enum class Modifier { Attack, Health, Healing, Crit, Burn, Stagger, BossDamage, Mana, SkillPower }

/** 장비의 무작위 옵션. [value]는 퍼센트. */
@Serializable
data class Option(
    val modifier: Modifier,
    val value: Int,
)

/** 재련에서 새로 뽑아 고르기를 기다리는 옵션. */
@Serializable
data class Reforged(
    val index: Int,
    val option: Option,
)

/**
 * 장비 하나. 강화 단계는 장비가 아니라 캐릭터의 칸에 저장.
 *
 * [worth]는 얻을 때의 상점 가격(골드)이며 판매가의 기준. 팔 수 없는 장비는 0.
 */
@Serializable
data class Gear(
    val id: Int,
    val slot: Slot,
    val grade: Grade,
    val region: Int,
    val worth: Double,
    val options: List<Option> = emptyList(),
    val boss: String? = null,
    val locked: Boolean = false,
    val reforges: Int = 0,
    val reforged: Reforged? = null,
)

/** 되살 수 있는 방금 판 장비. */
@Serializable
data class Sold(
    val gear: Gear,
    val price: Double,
)

/** 제작 재료. */
enum class Material { Ore, Herb, Fish, Leather }

/** 소모품. */
enum class Consumable {
    WoodCharm,
    SilverCharm,
    GoldCharm,
    HealthPotion,
    ManaPotion,
    AttackPotion,
    DefensePotion,
    StaggerPotion,
    Antidote,
    ResistPotion,
    Elixir,
    BeastFeed,
}

/** 원정대장의 스킬을 바꾸는 룬의 종류. */
enum class RuneKind { MultiShot, HealShield }

/** 룬 하나. */
@Serializable
data class Rune(
    val kind: RuneKind,
    val level: Int = 1,
)

/** 마을 시설 여덟 곳. */
enum class Facility { Mine, Market, Forge, Herbs, Dock, Pen, Inn, Library }

/** 자동 골드 배분의 사용처. */
enum class Sink { Training, Equipment, Village, Supplies }

/** 골드 배분의 정해 둔 방식. */
enum class SpendStyle { Balanced, Battle, Village }

/**
 * 포획한 마물. [stars]는 자질 1~5, [tool]은 끼고 있는 작업 도구의 키.
 */
@Serializable
data class Beast(
    val id: Int,
    val species: String,
    val stars: Int,
    val xp: Double = 0.0,
    val locked: Boolean = false,
    val tool: String? = null,
    val accessory: String? = null,
)

/** 작업 도구의 키. [tier]는 1 나무, 2 강철, 3 별무늬. */
fun workToolKey(
    job: String,
    tier: Int,
): String = "$job/$tier"

/** 동료 자리에 넣는 마물의 이름표. */
fun beastRef(id: Int): String = "#$id"
