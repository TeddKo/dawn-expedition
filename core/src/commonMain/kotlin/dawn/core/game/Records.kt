package dawn.core.game

import dawn.core.battle.TOP_FLOOR
import kotlin.math.min

private const val ACHIEVEMENT_SHARDS = 100
private const val DEX_STEP_SHARDS = 200
private const val DEX_FULL_SHARDS = 400
private const val DEX_STEP = 10
private const val DEX_STEPS = 8
private const val DEX_FULL = 88
private const val COSMETICS = 8
private const val PROJECT_CAP = 0.2
private const val PROJECT_HALF = 10.0

/** 업적. 이름이 칭호의 식별자이고 화면 문구는 앱의 몫. */
enum class Achievement(
    internal val earned: (GameState) -> Boolean,
) {
    FirstMidBoss({ 10 in it.cleared }),
    FirstLandBoss({ 20 in it.cleared }),
    Easy({ it.thrones >= 1 }),
    Normal({ it.thrones >= 2 }),
    Hard({ it.thrones >= 3 }),
    Hell({ it.thrones >= 4 }),
    Tower30({ it.tower >= 30 }),
    Tower100({ it.tower >= TOP_FLOOR }),
    Pets10({ it.pets.size >= 10 }),
    Pets40({ it.pets.size >= 40 }),
    FirstCapture({ it.beasts.isNotEmpty() || it.dex.isNotEmpty() }),
    Beasts12({ caughtSpecies(it).size >= 12 }),
    Beasts48({ caughtSpecies(it).size >= 48 }),
    Village({ facilityLevels(it) >= Facility.entries.size * 10 }),
    FirstLegendary({ state -> state.bag.values.any { it.grade >= Grade.Legendary } }),
    Labyrinth10({ it.labyrinthRuns >= 10 }),
    Abyss10({ it.abyss >= 10 }),
    NewLand({ it.clearedLands.isNotEmpty() }),
    Veteran({ state -> state.heroes.values.any { it.xp >= VETERAN_XP } }),
}

private const val VETERAN_XP = 100_000.0

/** 도감 보상의 단계 이름. */
private fun dexKey(count: Int) = "Dex$count"

private fun caughtSpecies(state: GameState): Set<String> = state.dex + state.beasts.values.map { it.species }

/** 도감에 오른 환수 계열과 마물 종의 수. */
fun dexCount(state: GameState): Int = state.pets.size + caughtSpecies(state).size

/** 새로 채운 업적과 도감 단계의 한 번짜리 별조각 지급. */
internal fun claimRecords(state: GameState): GameState {
    val earned = Achievement.entries.filter { it.name !in state.claimed && it.earned(state) }.map { it.name }
    val count = dexCount(state)
    val steps =
        (1..DEX_STEPS)
            .map { it * DEX_STEP }
            .filter { count >= it && dexKey(it) !in state.claimed }
            .map(::dexKey)
    val full = listOfNotNull(dexKey(DEX_FULL).takeIf { count >= DEX_FULL && it !in state.claimed })
    if (earned.isEmpty() && steps.isEmpty() && full.isEmpty()) return state
    val shards =
        earned.size * ACHIEVEMENT_SHARDS + steps.size * DEX_STEP_SHARDS + full.size * DEX_FULL_SHARDS
    return state.copy(shards = state.shards + shards, claimed = state.claimed + earned + steps + full)
}

/** 달 수 있는 칭호의 식별자. 업적, 끝낸 새 땅, 숨겨진 방, 심연 열 층마다 하나. */
fun titles(state: GameState): List<String> =
    state.claimed.filter { key -> Achievement.entries.any { it.name == key } } +
        state.clearedLands.map { "Land:$it" } +
        state.hiddenRooms.map { "Room:$it" } +
        (1..state.abyss / DEX_STEP).map { "Abyss:${it * DEX_STEP}" }

/** 벨모어의 기억 조각 수. 탑 수호자마다 하나. */
fun memoryPieces(state: GameState): Int = state.relics

/** 미궁에서 얻은 겉모습의 수. 통과마다 하나. */
fun cosmetics(state: GameState): Int = min(COSMETICS, state.labyrinthRuns)

/** 마을 사업이 올리는 것. 네 번째 사업마다 풍경만 바뀜. */
enum class ProjectKind { Work, Sale, Material }

/** 완성한 사업이 더한 비율. 더할수록 조금씩 올라 20%를 넘지 않음. */
fun projectBonus(
    state: GameState,
    kind: ProjectKind,
): Double {
    val cycle = ProjectKind.entries.size + 1
    val done = (state.projects + cycle - 1 - kind.ordinal) / cycle
    return PROJECT_CAP * done / (done + PROJECT_HALF)
}
