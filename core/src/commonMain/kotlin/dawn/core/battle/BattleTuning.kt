package dawn.core.battle

/** 전투 수치를 모은 한곳. 시간은 틱, 비율은 백분율. */
object BattleTuning {
    const val TICKS_PER_SECOND = 10
    const val NORMAL_LIMIT = 600
    const val BOSS_LIMIT = 900
    const val ENRAGE_TICK = 600
    const val ENRAGE_ATTACK = 50

    const val INTERVAL = 20
    const val MEMBER_PERCENT = 50L

    /** 원정에서 팀 능력치에 곱하는 값. 성장 속도를 맞추는 곳. */
    const val TEAM_PERCENT = 100

    const val HERO_ENERGY_START = 50
    const val HERO_ENERGY_PER_SECOND = 5
    const val ENERGY_PER_ACTION = 25
    const val BASIC_COST = 40
    const val PATH_COST = 60
    const val PET_COST = 100

    const val GUARD_TAKEN = -20
    const val BACK_ATTACK = 20
    const val STRONG = 125
    const val WEAK = 80
    const val TEAM_ELEMENT = 10
    const val CRIT_CHANCE = 5
    const val CRIT_PERCENT = 150
    const val VARIANCE = 5
    const val HEALER_PERCENT = 70

    const val BURN_BP = 1500
    const val BLEED_BP = 1200
    const val DOT_TICKS = 40
    const val SLOW_BP = 3000
    const val PUSH_TICKS = 10

    const val BOSS_SKILL_FIRST = 40
    const val BOSS_SKILL_STEP = 30
    const val BOSS_SKILL_COOLDOWN = 100
    const val BIG_FIRST = 120
    const val BIG_COOLDOWN = 180
    const val BIG_CHARGE = 30
    const val STAGGER_GAUGE = 60
    const val BIG_STAGGER = 60
    const val STAGGER_RESTORE = 20
    const val STAGGER_PER_SECOND = 20
    const val SLOW_STAGGER = 10
    const val BOSS_CONTROL = 40
    const val DOWN_TICKS = 50
    const val DOWN_TAKEN = 150
    const val RISE_PERCENT = 30
    const val PHASE_BELOW = 50

    /** 원정에서 직업마다 캐릭터 능력치에 더 곱하는 값. 직업 사이의 성장 차이를 맞추는 곳. */
    val jobPercent =
        mapOf(
            "swordsman" to 121,
            "priest" to 155,
            "alchemist" to 153,
            "bard" to 111,
            "lancer" to 108,
            "archer" to 81,
            "rogue" to 76,
            "fighter" to 81,
            "warlock" to 88,
            "mage" to 97,
            "summoner" to 96,
            "berserker" to 97,
        )

    /** 1스테이지 일반 마물 한 마리. */
    const val ENEMY_HP = 1600L
    const val ENEMY_ATTACK = 100L
    const val ELITE_RANK = 105L
    const val MID_RANK = 115L
    const val BOSS_RANK = 135L
    const val HELL_BOSS_RANK = 111L
    const val HELL_TRAIT_COOLDOWN = 20
    const val BELMOR_RANK = 160L
    const val BOSS_HP = 3L
    const val BOSS_ATTACK_PERCENT = 110L

    /** 난이도별 스테이지당 상승률(1/1000). */
    val growth = listOf(1040L, 1023L, 1014L, 1013L)

    const val GIANT_RANK = 250L
    const val SHORT_LIMIT = 300
    const val SHELTER_HEAL = 35
    const val SHELTER_ENERGY = 50
    const val POTION_HEAL = 20

    const val WINS_TO_CHALLENGE = 12
    const val REHEARSALS = 20
}
