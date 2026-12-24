package dawn.core.game

import dawn.core.usage.Tool

internal const val DAWN_TRAIT = "새벽잠 없는 자"
internal const val NIGHT_TRAIT = "야행자"
internal const val MARCH_TRAIT = "느긋한 행군"
internal const val THRIFT_TRAIT = "장인의 눈"
internal const val APPRAISER_TRAIT = "전리품 감별사"
internal const val KIND_TRAIT = "자애"
internal const val GUIDE_TRAIT = "길잡이의 별"
internal const val CURIOUS_TRAIT = "탐구심"
internal const val COLLECTOR_TRAIT = "수집가"
internal const val BLESSED_TRAIT = "별의 가호"
internal const val RETRY_TRAIT = "재도전"
internal const val HEARTY_NATURE = "왕성함"
internal const val LUCKY_NATURE = "행운"

private const val TIME_BONUS = 0.12
private const val MARCH_BONUS = 0.02
private const val DEX_STEP = 10
private const val DEX_MAX = 12
private const val DEX_BONUS = 0.01
private const val LUCK_BONUS = 0.03
private const val GUIDE_PERCENT = 92
private val DAWN_HOURS = 5..8
private val NIGHT_HOURS = 0..4

/** 육성과 경제, 능력치로 core가 처리하는 특성. */
val GROWTH_TRAITS: Set<String> =
    setOf(
        DAWN_TRAIT,
        NIGHT_TRAIT,
        MARCH_TRAIT,
        THRIFT_TRAIT,
        APPRAISER_TRAIT,
        KIND_TRAIT,
        GUIDE_TRAIT,
        CURIOUS_TRAIT,
        COLLECTOR_TRAIT,
        BLESSED_TRAIT,
        RETRY_TRAIT,
        "성스러운 손길",
        "수호의 맹세",
        "사냥꾼의 감",
        "공명",
        "숲의 벗",
        "수정의 벗",
        "번개의 벗",
        "바람의 벗",
        "불꽃의 벗",
        "굳은 인연",
    )

/** 육성과 경제, 능력치로 core가 처리하는 성격. 느림보는 체력만 처리. */
val GROWTH_NATURES: Set<String> =
    setOf("용맹", "강건", "민첩", "침착", "온화", HEARTY_NATURE, LUCKY_NATURE, "예리", "느림보")

/** 전투 엔진이 처리하는 조건부 특성. */
val BATTLE_TRAITS: Set<String> = setOf("담대함", "신중함", "불굴")

/** 전투 엔진이 처리하는 조건부 성격. 느림보는 첫 행동 지연만 해당. */
val BATTLE_NATURES: Set<String> =
    setOf("조심성", "격정", "완고", "변덕", "은밀", "선봉", "대기만성", "의리", "고고함", "의연", "경계심", "느림보")

internal fun Hero.has(trait: String): Boolean = traits.any { it.chosen == trait }

/** 캐릭터의 다음 알에 필요한 누적 별빛. */
fun eggCost(hero: Hero): Long {
    val base = nextEggAt(hero.eggs)
    return if (hero.has(GUIDE_TRAIT)) (base * GUIDE_PERCENT + 99) / 100 else base
}

internal fun huntBonus(
    state: GameState,
    leader: Tool?,
    hour: Int,
): Double {
    val hero = state.heroes[leader]
    var bonus = 1.0
    if (hero != null) {
        if (hero.has(DAWN_TRAIT) && hour in DAWN_HOURS) bonus += TIME_BONUS
        if (hero.has(NIGHT_TRAIT) && hour in NIGHT_HOURS) bonus += TIME_BONUS
        if (hero.has(MARCH_TRAIT)) bonus += MARCH_BONUS
        if (hero.has(COLLECTOR_TRAIT)) {
            val dex = state.pets.keys + state.dex + state.beasts.values.map { it.species }
            bonus += DEX_BONUS * minOf(DEX_MAX, dex.size / DEX_STEP)
        }
    }
    val team = state.companions.filterNotNull() + listOfNotNull(hero?.mainPet)
    return bonus + LUCK_BONUS * team.distinct().count { state.pets[it]?.nature == LUCKY_NATURE }
}
