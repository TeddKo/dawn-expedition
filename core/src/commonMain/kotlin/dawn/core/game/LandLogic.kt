package dawn.core.game

private const val LAND_STEPS = 20
private const val MID_HOURS = 6
private const val BOSS_HOURS = 12
private const val ABYSS_BOX = 5

/** 새 땅의 [step]번 통과. 차례로만 깨고 별조각 없이 골드와 장비. */
internal fun landStepCleared(
    state: GameState,
    command: LandStepCleared,
    content: GameContent,
): GameState {
    val step = command.step
    if (command.land in state.clearedLands || step != state.landStep + 1) return state
    val boss = step == LAND_STEPS
    val moved =
        state.copy(
            landStep = if (boss) 0 else step,
            clearedLands = if (boss) state.clearedLands + command.land else state.clearedLands,
        )
    if (!boss && step != LAND_STEPS / 2) return moved
    val gold = goldPerHour(moved, content) * if (boss) BOSS_HOURS else MID_HOURS
    val grade = if (boss) Grade.Epic else Grade.Rare
    return rewardGear(moved.copy(gold = moved.gold + gold), grade, "land:${command.land}:$step", content)
}

/** 끝낸 새 땅 보스를 도전권 1장으로 다시 잡기. 소문의 조건. */
internal fun landRematch(
    state: GameState,
    command: LandRematch,
): GameState {
    if (command.land !in state.clearedLands || state.tickets < 1) return state
    val used = state.copy(tickets = state.tickets - 1)
    if (!command.won) return used
    val count = (used.rematches[command.land] ?: 0) + 1
    return used.copy(rematches = used.rematches + (command.land to count))
}

/** 심연의 [depth]층 통과. 지옥을 끝낸 뒤 한 층씩이고 다섯 층마다 장비. */
internal fun abyssCleared(
    state: GameState,
    command: AbyssCleared,
    content: GameContent,
): GameState {
    if (state.thrones < THRONES || command.depth != state.abyss + 1) return state
    val next = state.copy(abyss = command.depth)
    if (command.depth % ABYSS_BOX != 0) return next
    return openBox(next, content, "abyss:${command.depth}")
}
