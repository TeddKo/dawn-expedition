package dawn.core.game

import dawn.core.usage.Tool

private const val LEADER_HOLD_MILLIS = 10 * 60_000L
private const val LEADER_POWER = 100
private const val MEMBER_POWER = 50

/** 전투에 나가는 캐릭터. */
data class Fighter(
    val tool: Tool,
    val leader: Boolean,
    val powerPercent: Int,
)

/**
 * 지금 싸우는 캐릭터. 원정대장이 맨 앞. 출전을 정하는 유일한 곳.
 *
 * 쓰는 도구도 늘 출전도 없으면 원정대장 혼자 사냥.
 * [recent]는 최근 10분의 도구별 토큰, [retired]는 한도 때문에 쉬는 도구.
 * 고정한 원정대장은 쉬게 하기와 사용량에 상관없이 출전. 리타이어만 예외.
 * 원정대장이 싸우지 않으면 최근 토큰이 가장 많은 캐릭터가 대신.
 * 최근 10분에 토큰을 쓴 캐릭터가 없으면 지금 원정대장의 팀이 계속 사냥.
 */
fun fighters(
    state: GameState,
    recent: Map<Tool, Long>,
    retired: Set<Tool>,
): List<Fighter> {
    val able = Tool.entries.filter { it in state.heroes && it !in retired }
    val ready = able.filter { state.modes[it] != FightMode.Rest }
    val idle = state.pinned !in able && ready.none { (recent[it] ?: 0) > 0 }
    val standIn = if (idle) state.leader?.takeIf { it in ready } ?: ready.firstOrNull() else null
    val active =
        able.filter {
            val mode = state.modes[it] ?: FightMode.Auto
            val chosen =
                mode == FightMode.Always ||
                    (mode == FightMode.Auto && ((recent[it] ?: 0) > 0 || it == standIn))
            it == state.pinned || chosen
        }
    val leader =
        state.pinned?.takeIf { it in active }
            ?: state.leader?.takeIf { it in active }
            ?: active.maxByOrNull { recent[it] ?: 0 }
    return active
        .sortedBy { it != leader }
        .map { Fighter(it, it == leader, if (it == leader) LEADER_POWER else MEMBER_POWER) }
}

/** 상태바에 보일 원정대장의 메인 환수. */
fun leaderPet(state: GameState): Pet? = state.heroes[state.leader]?.let { state.pets[it.mainPet] }

/** 동료 자리의 환수. 원정대장의 메인 환수는 제외. */
fun companionsOf(state: GameState): List<Pet> =
    state.companions
        .filterNotNull()
        .mapNotNull { state.pets[it] }
        .filter { it.species != leaderPet(state)?.species }

internal fun chooseLeader(
    state: GameState,
    command: Activity,
    content: GameContent,
): GameState {
    val able =
        Tool.entries.filter {
            it in state.heroes && it !in command.retired && (it == state.pinned || state.modes[it] != FightMode.Rest)
        }
    if (able.isEmpty()) return state
    val current = state.leader?.takeIf { it in able }
    val busiest = able.filter { (command.recent[it] ?: 0) > 0 }.maxByOrNull { command.recent[it] ?: 0 }
    val highest = able.maxByOrNull { heroLevel(state, it, content) }
    val next =
        when {
            state.pinned in able -> state.pinned
            state.pinned != null -> highest
            current != null && (command.now - state.leaderSince < LEADER_HOLD_MILLIS || busiest == null) -> current
            else -> busiest ?: highest
        }
    return if (next == state.leader) state else state.copy(leader = next, leaderSince = command.now)
}

internal fun pinLeader(
    state: GameState,
    command: PinLeader,
): GameState {
    val tool = command.tool ?: return state.copy(pinned = null)
    if (tool !in state.heroes) return state
    return state.copy(pinned = tool, leader = tool, leaderSince = command.now)
}

internal fun slotOpen(
    state: GameState,
    slot: Int,
    content: GameContent,
): Boolean {
    val open =
        content.economy.pet.openStages
            .getOrNull(slot + 1) ?: return false
    return slot >= 0 && state.stage >= open
}

internal fun setCompanion(
    state: GameState,
    command: SetCompanion,
    content: GameContent,
): GameState {
    if (!slotOpen(state, command.slot, content)) return state
    val key = command.species
    val owned = key == null || key in state.pets || state.beasts.keys.any { beastRef(it) == key }
    val taken = key != null && (key == leaderPet(state)?.species || key in state.companions)
    if (!owned || taken) return state
    return state.copy(
        companions = state.companions.toMutableList().also { it[command.slot] = key },
        pinnedSlots = state.pinnedSlots + command.slot,
        pinnedJobs = state.pinnedJobs.filterValues { beastRef(it) != key },
    )
}

/** 동료 자리의 마물. */
fun beastsOf(state: GameState): List<Beast> = state.beasts.values.filter { beastRef(it.id) in state.companions }
