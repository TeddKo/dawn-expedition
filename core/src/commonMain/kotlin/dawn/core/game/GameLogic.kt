package dawn.core.game

import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val MINUTE_MILLIS = 60_000L
private const val BUNDLE_TOLERANCE_MILLIS = 5 * MINUTE_MILLIS
private const val BUNDLES_KEPT = 400
private const val DAYS_KEPT = 90
private const val SESSION_GOLD_HOURS = 2
private const val WEEKLY_GOLD_HOURS = 12
private const val WEEKLY_SHARDS = 100
private const val MONDAY_SHIFT = 3L
private const val LOOKS = 2
private const val GROWTH_BONUS = 1.05
private const val DAY_MILLIS = 24 * 60 * 60_000L

/** 달력의 주로 잡은 창이 이보다 가까운 주간 창과 같은 기간. */
internal const val OVERLAP_MILLIS = 7 * DAY_MILLIS - BUNDLE_TOLERANCE_MILLIS

/** 하루 성장 토큰의 별빛. */
fun starlightOf(
    tokens: Long,
    content: GameContent,
): Int {
    val rule = content.economy.starlight
    return (rule.perDay * sqrt(tokens.coerceAtLeast(0).toDouble() / rule.tokens)).roundToInt()
}

/** 명령을 적용한 새 상태. 조건에 맞지 않는 명령이면 그대로. */
fun reduce(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): GameState {
    if (command is FirstRun) return firstRun(state, command, content)
    if (state.heroes.isEmpty()) return state
    return apply(rewind(state, command), command, content)
}

private fun apply(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): GameState =
    when (command) {
        is FirstRun -> {
            state
        }

        is CreateHero -> {
            createHero(state, command, content)
        }

        is Settle -> {
            grow(offerEggs(settle(state, command, content), content), command.now, content)
        }

        is Collect -> {
            grow(collect(state, command, content), command.now, content)
        }

        is Activity -> {
            chooseLeader(state, command, content)
        }

        is PinLeader -> {
            pinLeader(state, command)
        }

        is SetFightMode -> {
            state.copy(modes = state.modes + (command.tool to command.mode))
        }

        is RenameHero -> {
            state.updateHero(command.tool) {
                if (command.name.isNotBlank() &&
                    nameLength(command.name) <= NAME_LIMIT
                ) {
                    it.copy(name = command.name)
                } else {
                    it
                }
            }
        }

        is SetAppearance -> {
            state.updateHero(command.tool) {
                if (command.look in 0 until LOOKS) it.copy(gender = command.gender, look = command.look) else it
            }
        }

        is ChangeJob -> {
            grow(changeJob(state, command, content), command.now, content)
        }

        is ChoosePath -> {
            choosePath(state, command)
        }

        is ChooseTrait -> {
            chooseTrait(state, command)
        }

        is RerollTraits -> {
            rerollTraits(state, command, content)
        }

        is ChooseNature -> {
            chooseNature(state, command)
        }

        is SetCompanion -> {
            setCompanion(state, command, content)
        }

        is WindowEnded -> {
            windowEnded(state, command, content)
        }

        is UnpinCompanion -> {
            state.copy(pinnedSlots = state.pinnedSlots - command.slot)
        }

        BuyTraining -> {
            buyTraining(state, content)
        }

        is UpgradeFacility -> {
            upgradeFacility(state, command.facility, content)
        }

        is InvestProject -> {
            investProject(state, command.gold, content)
        }

        OfferLighthouse -> {
            offerLighthouse(state, content)
        }

        is SetSpending -> {
            setSpending(state, command)
        }

        AutoSpend -> {
            autoSpend(state, content)
        }

        is Tidy -> {
            tidy(state, command, content)
        }

        is BuyGear -> {
            buyGear(state, command, content)
        }

        is BuyItem -> {
            buyItem(state, command, content)
        }

        is CraftItem -> {
            craftItem(state, command, content)
        }

        is GetWorkTool -> {
            getWorkTool(state, command, content)
        }

        is Sell -> {
            sell(state, command.id, content)
        }

        is BuyBack -> {
            buyBack(state, command)
        }

        is SellMaterial -> {
            sellMaterial(state, command, content)
        }

        is Melt -> {
            melt(state, command.id)
        }

        is Equip -> {
            equip(state, command)
        }

        is LockGear -> {
            val gear = state.bag[command.id]
            if (gear == null) state else state.copy(bag = state.bag + (gear.id to gear.copy(locked = command.locked)))
        }

        is Enhance -> {
            enhance(state, command, content)
        }

        is Reforge -> {
            reforge(state, command, content)
        }

        is ChooseReforge -> {
            chooseReforge(state, command)
        }

        is Combine -> {
            combine(state, command, content)
        }

        Summon -> {
            summon(state, content)
        }

        is StageResult -> {
            stageResult(state, command, content)
        }

        is BossRematch -> {
            bossRematch(state, command)
        }

        is ThroneResult -> {
            throneResult(state, command, content)
        }

        is TowerCleared -> {
            towerCleared(state, command)
        }

        is DungeonResult -> {
            dungeonResult(state, command, content)
        }

        is SetFavoriteDungeon -> {
            state.copy(favorite = command.dungeon)
        }

        is LabyrinthFinished -> {
            labyrinthFinished(state, command)
        }

        is BuyAccessory -> {
            buyAccessory(state, command, content)
        }

        is EquipAccessory -> {
            equipAccessory(state, command, content)
        }

        ClaimRecords -> {
            claimRecords(state)
        }

        is LandStepCleared -> {
            landStepCleared(state, command, content)
        }

        is LandRematch -> {
            landRematch(state, command)
        }

        is AbyssCleared -> {
            abyssCleared(state, command, content)
        }

        is UpdateWorld -> {
            val lands =
                command.world.lands
                    .map { it.id }
                    .toSet()
            state.copy(world = command.world, rematches = state.rematches.filterKeys { it in lands })
        }

        is SetAutoBoss -> {
            state.copy(autoBoss = command.on)
        }

        is CraftFromTokens -> {
            craftFromTokens(state, command, content)
        }

        is RefineStones -> {
            refineStones(state, command)
        }

        is CombineRunes -> {
            combineRunes(state, command, content)
        }

        is SocketRunes -> {
            socketRunes(state, command)
        }

        is TrainSkill -> {
            trainSkill(state, command.tool, content)
        }

        is Release -> {
            release(state, command)
        }

        is LockBeast -> {
            val beast = state.beasts[command.id]
            val locked = beast?.copy(locked = command.locked)
            if (locked == null) state else state.copy(beasts = state.beasts + (locked.id to locked))
        }

        is TrainBeast -> {
            trainBeast(state, command, content)
        }

        is FeedBeast -> {
            feedBeast(state, command, content)
        }

        is AssignJob -> {
            assignJob(state, command, content)
        }

        is EquipWorkTool -> {
            equipWorkTool(state, command)
        }
    }

/** 앞서갔다 돌아온 시계의 기록을 명령의 지금 시각으로 당긴 상태. */
internal fun rewind(
    state: GameState,
    command: GameCommand,
): GameState =
    when (command) {
        is Settle -> {
            pullBack(state, command.now)
        }

        is Collect -> {
            pullBack(state, command.now)
        }

        is Activity -> {
            pullBack(state, command.now)
        }

        is PinLeader -> {
            pullBack(state, command.now)
        }

        is CreateHero -> {
            pullBack(state, command.now)
        }

        is StageResult -> {
            pullBack(state, command.now)
        }

        is LabyrinthFinished -> {
            pullBack(state, command.now)
        }

        is ChangeJob -> {
            pullBack(state, command.now).updateHero(command.tool) {
                it.copy(jobChangedDay = it.jobChangedDay?.coerceAtMost(command.day))
            }
        }

        else -> {
            state
        }
    }

private fun aheadOf(
    state: GameState,
    now: Long,
): Boolean =
    state.leaderSince > now ||
        (state.labyrinthAt ?: now) > now ||
        state.heroes.values.any { hero ->
            hero.traits.any { it.openedAt > now } || hero.paths.values.any { it.openedAt > now }
        }

/** 앞선 기록이 없으면 같은 객체. 1분마다의 편성 캐시가 이에 의존. */
private fun pullBack(
    state: GameState,
    now: Long,
): GameState {
    if (!aheadOf(state, now)) return state
    return state.copy(
        leaderSince = minOf(state.leaderSince, now),
        labyrinthAt = state.labyrinthAt?.coerceAtMost(now),
        heroes =
            state.heroes.mapValues { (_, hero) ->
                hero.copy(
                    traits = hero.traits.map { it.copy(openedAt = minOf(it.openedAt, now)) },
                    paths = hero.paths.mapValues { it.value.copy(openedAt = minOf(it.value.openedAt, now)) },
                )
            },
    )
}

internal fun GameState.updateHero(
    tool: Tool,
    change: (Hero) -> Hero,
): GameState {
    val hero = heroes[tool] ?: return this
    return copy(heroes = heroes + (tool to change(hero)))
}

internal fun goldPerHour(
    state: GameState,
    content: GameContent,
): Double =
    content.economy.gold.base *
        content.economy.gold.growth
            .pow(state.stage)

private fun firstRun(
    state: GameState,
    command: FirstRun,
    content: GameContent,
): GameState {
    val valid =
        state.heroes.isEmpty() &&
            command.name.isNotBlank() &&
            command.look in 0 until LOOKS &&
            command.job in content.jobs &&
            command.trait in firstTraitCandidates(command.seed, content) &&
            command.egg in firstEggCandidates(command.seed, command.tool, content)
    if (!valid) return state
    val hero =
        Hero(
            name = command.name,
            gender = command.gender,
            look = command.look,
            job = command.job,
            mainPet = command.egg,
            traits = listOf(TraitSlot(command.now, firstTraitCandidates(command.seed, content), command.trait)),
        )
    val started =
        GameState(
            seed = command.seed,
            installedAt = command.now,
            installDay = command.day,
            heroes = mapOf(command.tool to hero),
            leader = command.tool,
            leaderSince = command.now,
            seen =
                (command.usedBefore.keys + command.tool).associateWith {
                    mapOf(command.day to (command.usedBefore[it] ?: 0))
                },
            collectedAt = command.now,
        )
    return hatchChosen(started, command.tool, command.egg, content)
}

private fun createHero(
    state: GameState,
    command: CreateHero,
    content: GameContent,
): GameState {
    val valid =
        command.tool !in state.heroes &&
            command.tool in state.seen &&
            command.name.isNotBlank() &&
            command.look in 0 until LOOKS &&
            command.job in content.jobs &&
            command.trait in traitCandidates(state, command.tool, 0, content) &&
            command.egg in eggCandidates(state, command.tool, content)
    if (!valid) return state
    val hero =
        Hero(
            name = command.name,
            gender = command.gender,
            look = command.look,
            job = command.job,
            mainPet = command.egg,
            traits =
                listOf(TraitSlot(command.now, traitCandidates(state, command.tool, 0, content), command.trait)),
        )
    val joined = state.copy(heroes = state.heroes + (command.tool to hero), eggOffers = state.eggOffers - command.tool)
    return hatchChosen(joined, command.tool, command.egg, content)
}

private fun settle(
    state: GameState,
    command: Settle,
    content: GameContent,
): GameState {
    val seen = state.seen.toMutableMap()
    val zones = state.zones.toMutableMap()
    val heroes = state.heroes.toMutableMap()
    val changed = mutableMapOf<Tool, Set<Long>>()
    val moved = command.tokens.keys.any { zones[it].let { zone -> zone != null && zone != command.zoneOffset } }
    val localInstall = (state.installedAt + command.zoneOffset).floorDiv(DAY_MILLIS)
    val installDay = if (moved) minOf(state.installDay, localInstall) else state.installDay
    for (tool in Tool.entries) {
        val usage = command.tokens[tool] ?: continue
        val known = seen[tool].orEmpty().toMutableMap()
        val owner = if (tool in heroes) tool else state.leader ?: continue
        val rezoned = zones[tool].let { it != null && it != command.zoneOffset }
        zones[tool] = command.zoneOffset
        if (!rezoned && installDay > state.dayCut) {
            known[installDay] = maxOf(known[installDay] ?: 0, usage.beforeInstall)
        }
        val gains =
            if (rezoned) {
                regroup(known, usage, maxOf(installDay, state.dayCut + 2))
            } else {
                advance(known, usage, maxOf(installDay, state.dayCut + 1))
            }
        for ((day, delta) in gains) {
            val hero = heroes[owner] ?: continue
            heroes[owner] = hero.copy(tokens = hero.tokens + (day to (hero.tokens[day] ?: 0) + delta))
            changed[owner] = changed[owner].orEmpty() + day
        }
        seen[tool] = known
    }
    val installZone = state.installZone ?: state.zones.values.firstOrNull() ?: command.zoneOffset
    var next =
        state.copy(seen = seen, zones = zones, heroes = heroes, installDay = installDay, installZone = installZone)
    for (tool in Tool.entries) {
        val days = changed[tool] ?: continue
        next = pay(next, tool, days, content)
    }
    return forgetDays(next)
}

/** 기록이 있는 날 가운데 최근 [DAYS_KEPT]일만 남김. 시계가 아니라 기록한 날의 수로 정함. */
private fun forgetDays(state: GameState): GameState {
    val days =
        state.seen.values
            .flatMap { it.keys }
            .distinct()
            .sorted()
    val cut = days.dropLast(DAYS_KEPT).lastOrNull() ?: return state
    return state.copy(
        dayCut = cut,
        seen = state.seen.mapValues { (_, known) -> known.filterKeys { it > cut } },
        heroes =
            state.heroes.mapValues { (_, hero) ->
                hero.copy(tokens = hero.tokens.filterKeys { it > cut }, paid = hero.paid.filterKeys { it > cut })
            },
    )
}

private fun advance(
    known: MutableMap<Long, Long>,
    usage: ToolUsage,
    installDay: Long,
): Map<Long, Long> {
    val gains = mutableMapOf<Long, Long>()
    for ((day, total) in usage.days) {
        val delta = total - (known[day] ?: 0)
        if (day < installDay || delta <= 0) continue
        known[day] = total
        gains[day] = delta
    }
    return gains
}

private fun regroup(
    known: MutableMap<Long, Long>,
    usage: ToolUsage,
    installDay: Long,
): Map<Long, Long> {
    val reported = usage.days.filterKeys { it >= installDay }
    val first = usage.days.keys.minOrNull() ?: return emptyMap()
    val window = reported.keys + known.keys.filter { it >= maxOf(first - 1, installDay) }
    val delta = reported.values.sum() - window.sumOf { known[it] ?: 0 }
    window.forEach { known[it] = reported[it] ?: 0 }
    val last = reported.keys.maxOrNull()
    return if (last == null || delta <= 0) emptyMap() else mapOf(last to delta)
}

private fun pay(
    state: GameState,
    tool: Tool,
    days: Set<Long>,
    content: GameContent,
): GameState {
    val hero = state.heroes[tool] ?: return state
    val paid = hero.paid.toMutableMap()
    var gain = 0L
    for (day in days.sorted()) {
        val owed = starlightOf(hero.tokens[day] ?: 0, content) - (paid[day] ?: 0)
        if (owed <= 0) continue
        paid[day] = (paid[day] ?: 0) + owed
        gain += owed
    }
    if (gain == 0L) return state
    val lit = state.updateHero(tool) { it.copy(paid = paid, starlight = it.starlight + gain) }
    return hatchDue(addTickets(feedPets(lit, hero, gain, content), gain, content), tool, content)
}

private fun feedPets(
    state: GameState,
    hero: Hero,
    starlight: Long,
    content: GameContent,
): GameState {
    val rule = content.economy.pet
    val bonus = 1 + rule.difficultyXpBonus * difficultyOf(state, content)
    val companions =
        state.companions.withIndex().mapNotNull { (slot, key) ->
            key?.let { it to rule.xpShare[slot + 1] }
        }
    val shares = companions.filter { it.first != hero.mainPet } + (hero.mainPet to rule.xpShare[0])
    val kind = if (hero.has(KIND_TRAIT)) GROWTH_BONUS else 1.0
    val pets = state.pets.toMutableMap()
    for ((key, share) in shares) {
        val pet = pets[key] ?: continue
        val hearty = if (pet.nature == HEARTY_NATURE) GROWTH_BONUS else 1.0
        val gain = (starlight * 10 * share * bonus * kind * hearty).roundToInt()
        pets[key] = pet.copy(xpTenths = pet.xpTenths + gain)
    }
    return state.copy(pets = pets)
}

private fun addTickets(
    state: GameState,
    starlight: Long,
    content: GameContent,
): GameState {
    val rule = content.economy.tickets
    val progress = state.ticketProgress + starlight
    return state.copy(
        tickets = min(rule.max.toLong(), state.tickets + progress / rule.starlight).toInt(),
        ticketProgress = (progress % rule.starlight).toInt(),
    )
}

private fun windowEnded(
    state: GameState,
    command: WindowEnded,
    content: GameContent,
): GameState {
    val apart = if (command.estimated) OVERLAP_MILLIS else BUNDLE_TOLERANCE_MILLIS
    val claimed =
        state.bundles.any {
            it.tool == command.tool &&
                it.window == command.window &&
                abs(it.resetsAt - command.resetsAt) <= apart
        }
    val old = command.resetsAt < state.installedAt || command.resetsAt <= state.bundleCut
    if (claimed || old || command.resetsAt > command.now) return state
    val next = remember(state, Bundle(command.tool, command.window, command.resetsAt))
    if (command.window == LimitWindow.Session) {
        return next.copy(gold = next.gold + goldPerHour(next, content) * SESSION_GOLD_HOURS)
    }
    val week = (command.day + MONDAY_SHIFT).floorDiv(7)
    val rule = content.economy.tickets
    return next.copy(
        gold = next.gold + goldPerHour(next, content) * WEEKLY_GOLD_HOURS,
        tickets = min(rule.max, next.tickets + rule.weekly),
        shards = next.shards + if (week in next.shardWeeks) 0 else WEEKLY_SHARDS,
        shardWeeks = next.shardWeeks + week,
    )
}

/** 꾸러미 기록을 더함. 넘치면 가장 오래된 것을 버리고 [GameState.bundleCut]을 올림. */
private fun remember(
    state: GameState,
    bundle: Bundle,
): GameState {
    val all = (state.bundles + bundle).sortedBy { it.resetsAt }
    val dropped = all.dropLast(BUNDLES_KEPT)
    val cut = dropped.lastOrNull()?.let { it.resetsAt + BUNDLE_TOLERANCE_MILLIS } ?: state.bundleCut
    return state.copy(bundles = all.takeLast(BUNDLES_KEPT), bundleCut = cut)
}
