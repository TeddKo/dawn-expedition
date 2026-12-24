package dawn.core.game

import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.min
import kotlin.math.pow

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_HOURS = 24L
private const val WEATHER_HOURS = 6L
private const val COLLECT_CAP_MILLIS = 12 * HOUR_MILLIS
private const val NIGHT_WATCH = "야간 경비"
private const val FOUND_PERCENT = 20
private val FOUND_ITEMS =
    listOf(Consumable.WoodCharm, Consumable.HealthPotion, Consumable.ManaPotion, Consumable.BeastFeed)
private const val HUNT_UNITS = HOUR_MILLIS * 100
private const val MEMBER_XP_SHARE = 0.5
private const val INN_XP_BONUS = 0.05
private const val BOOKS_PER_HOUR = 0.02
private const val MATERIAL_BONUS = 0.1
private const val TOOL_BONUS = 0.05
private const val STAR_WAGE = 0.05
private const val MIN_STAR_WAGE = 0.9
private const val APTITUDE_MISS = 0.8
private const val BEGGING = "구걸"
private val MATERIAL_JOBS =
    mapOf(
        "광산 채굴" to (Material.Ore to Facility.Mine),
        "약초 캐기" to (Material.Herb to Facility.Herbs),
        "낚시" to (Material.Fish to Facility.Dock),
    )

/** 일터의 지금 상황. */
data class Situation(
    val time: String,
    val weather: String,
    val news: String,
)

/** [now]의 시간대, 날씨, 마을 소식. 저장된 시드로 정해 다시 켜도 같음. */
fun situationAt(
    seed: Long,
    now: Long,
    zoneOffset: Long,
    content: GameContent,
): Situation {
    val hour = (now + zoneOffset).floorDiv(HOUR_MILLIS)
    val time =
        when (hour.mod(DAY_HOURS).toInt()) {
            in 4..6 -> "새벽"
            in 7..15 -> "낮"
            in 16..18 -> "저녁"
            else -> "밤"
        }
    return Situation(
        time = time,
        weather = weighted(seed, "weather:${hour.floorDiv(WEATHER_HOURS)}", content.economy.jobs.weather),
        news = weighted(seed, "news:${hour.floorDiv(DAY_HOURS)}", content.economy.jobs.news),
    )
}

private fun weighted(
    seed: Long,
    key: String,
    weights: Map<String, Int>,
): String {
    var roll = WorldRandom(seed, key).below(weights.values.sum())
    return weights.entries
        .first {
            roll -= it.value
            roll < 0
        }.key
}

/** 마물 한 마리가 그 일로 한 시간에 버는 골드. 대성공은 제외. */
fun wage(
    state: GameState,
    beast: Beast,
    job: Job,
    situation: Situation,
    content: GameContent,
): Double {
    val rule = content.economy.work
    val species = content.beasts.firstOrNull { it.key == beast.species } ?: return 0.0
    val now = mapOf("times" to situation.time, "weather" to situation.weather, "news" to situation.news)
    val aptitude = if (job.aptitude in species.aptitudes) rule.aptitude else APTITUDE_MISS
    val stars = if (job.name == BEGGING) 6 - beast.stars else beast.stars
    val luck =
        job.situations.fold(1.0) { total, (condition, factor) ->
            val met = condition.jsonObject.all { now[it.key] == it.value.jsonPrimitive.content }
            if (met) total * factor.jsonPrimitive.double else total
        }
    val facility = 1 + content.economy.facility.workBonus * facilityLevels(state) / Facility.entries.size
    val tier = (1..3).firstOrNull { beast.tool == workToolKey(job.name, it) } ?: 0
    return goldPerHour(state, content) * rule.rate * job.rate * aptitude * luck * facility *
        (MIN_STAR_WAGE + STAR_WAGE * (stars - 1)) * (1 + TOOL_BONUS * tier) *
        (1 + projectBonus(state, ProjectKind.Work))
}

/** 일자리 수. 원정대의 최고 레벨이 마물 레벨에 못 미치면 0. */
fun jobSlots(
    state: GameState,
    content: GameContent,
): Int {
    if (!beastsOpen(state, content)) return 0
    val rule = content.economy.work
    return min(rule.maxSlots, rule.firstSlots + facilityLevels(state) / Facility.entries.size)
}

/** 일마다 보낼 마물. 고정한 마물이 먼저이고 나머지는 가장 잘 버는 짝부터. */
fun placeWorkers(
    state: GameState,
    situation: Situation,
    content: GameContent,
): Map<String, Int> {
    val slots = jobSlots(state, content)
    val team = state.companions.toSet()
    val free = state.beasts.values.filter { beastRef(it.id) !in team }
    val placed =
        state.pinnedJobs.entries
            .filter { pin -> free.any { it.id == pin.value } }
            .take(slots)
            .associate { it.key to it.value }
            .toMutableMap()
    val pairs =
        content.economy.jobs.list
            .flatMap { job -> free.map { Triple(job.name, it.id, wage(state, it, job, situation, content)) } }
            .sortedByDescending { it.third }
    for ((job, id) in pairs) {
        if (placed.size >= slots) break
        if (job !in placed && id !in placed.values) placed[job] = id
    }
    return placed
}

internal fun collect(
    state: GameState,
    command: Collect,
    content: GameContent,
): GameState {
    if (command.now <= state.collectedAt) return state.copy(collectedAt = command.now)
    val limit = min(command.now, state.collectedAt + COLLECT_CAP_MILLIS)
    val periods = command.periods.sortedBy { it.start }
    val offset = command.zoneOffset
    val cuts = periods.flatMap { listOf(it.start, it.end) }.filter { it > state.collectedAt && it < limit }
    var next = state
    var cursor = state.collectedAt
    while (cursor < limit) {
        val hourEnd = ((cursor + offset).floorDiv(HOUR_MILLIS) + 1) * HOUR_MILLIS - offset
        val period = periods.firstOrNull { it.start <= cursor && it.end > cursor }
        next = grow(reach(next, period?.stage ?: 0, content), cursor, content)
        val boundary = minOf(hourEnd, limit, cuts.filter { it > cursor }.minOrNull() ?: limit)
        val end = minOf(boundary, nextEvent(next, period, cursor, content))
        val before = next
        val working = placeWorkers(before, situationAt(before.seed, cursor, offset, content), content).values.toSet()
        next = work(next, cursor, end, offset, content)
        val hour = (cursor + offset).floorDiv(HOUR_MILLIS).mod(DAY_HOURS).toInt()
        if (period != null) next = hunt(next, period, end - cursor, hour, content)
        next = grow(trainBeasts(before, next, period?.leader, working, content), end, content)
        cursor = end
    }
    next = periods.filter { it.start < command.now }.fold(next) { all, it -> reach(all, it.stage, content) }
    next = addKeys(next, idleUnits(periods, limit, command.now), content)
    next = recharge(next, command.now)
    val situation = situationAt(next.seed, command.now, offset, content)
    return next.copy(collectedAt = command.now, jobs = placeWorkers(next, situation, content))
}

private fun reach(
    state: GameState,
    stage: Int,
    content: GameContent,
): GameState {
    val next = min(stage, gateStage(state, content))
    return if (next > state.stage) state.copy(stage = next) else state
}

private fun gateStage(
    state: GameState,
    content: GameContent,
): Int {
    val rule = content.economy.stages
    return (rule.region..rule.total step rule.region).firstOrNull {
        it !in state.cleared || (it % rule.perDifficulty == 0 && it / rule.perDifficulty > state.thrones)
    } ?: rule.total
}

private fun xpPerHour(
    state: GameState,
    content: GameContent,
): Double {
    val rule = content.economy.hero
    return rule.xpPerHour * rule.xpGrowth.pow(min(state.stage, rule.xpStageCap))
}

private fun nextEvent(
    state: GameState,
    period: HuntPeriod?,
    cursor: Long,
    content: GameContent,
): Long {
    var event =
        state.heroes.values
            .flatMap(::autoTimes)
            .filter { it > cursor }
            .minOrNull() ?: Long.MAX_VALUE
    val speed = period?.speedPercent?.coerceIn(0, 100) ?: 0
    if (period == null || speed == 0) return event
    event = minOf(event, cursor + (HUNT_UNITS - state.huntUnits + speed - 1) / speed)
    val rule = content.economy.level
    val levels = listOf(content.economy.monster.openLevel, JobUnlock.Path.level, JobUnlock.Awakening.level)
    for ((tool, hero) in state.heroes) {
        val share = if (tool == period.leader) 1.0 else MEMBER_XP_SHARE
        val rate = xpPerHour(state, content) * share * speed / 100 / HOUR_MILLIS
        val need =
            levels
                .map { level -> (1 until level).sumOf { rule.xp[0] * it.toDouble().pow(rule.xp[1]) } - hero.xp }
                .filter { it > 0 }
                .minOrNull() ?: continue
        event = minOf(event, cursor + (need / rate).toLong() + 1)
    }
    return event
}

private fun idleUnits(
    periods: List<HuntPeriod>,
    from: Long,
    to: Long,
): Long {
    var cursor = from
    var units = 0L
    for (period in periods) {
        val start = maxOf(period.start, cursor)
        val end = minOf(period.end, to)
        if (end <= start) continue
        units += (end - start) * period.speedPercent.coerceIn(0, 100)
        cursor = end
    }
    return units
}

private fun hunt(
    state: GameState,
    period: HuntPeriod,
    millis: Long,
    hour: Int,
    content: GameContent,
): GameState {
    val speed = period.speedPercent.coerceIn(0, 100)
    val hunted = millis.toDouble() / HOUR_MILLIS * speed / 100
    val xp = xpPerHour(state, content) * hunted
    val heroes =
        state.heroes.mapValues { (tool, hero) ->
            hero.copy(xp = hero.xp + if (tool == period.leader) xp else xp * MEMBER_XP_SHARE)
        }
    var next =
        state.copy(
            heroes = heroes,
            gold = state.gold + goldPerHour(state, content) * hunted * huntBonus(state, period.leader, hour),
            huntUnits = state.huntUnits + millis * speed,
        )
    next = addKeys(next, millis * speed, content)
    while (next.huntUnits >= HUNT_UNITS) {
        val boxed = next.copy(huntUnits = next.huntUnits - HUNT_UNITS, hunts = next.hunts + 1)
        next = encounter(openBox(boxed, content, "box:${next.hunts}"), content)
    }
    return next
}

private fun work(
    state: GameState,
    from: Long,
    to: Long,
    offset: Long,
    content: GameContent,
): GameState {
    val hours = (to - from).toDouble() / HOUR_MILLIS
    val situation = situationAt(state.seed, from, offset, content)
    val block = (from + offset).floorDiv(HOUR_MILLIS)
    var gold = 0.0
    var watched = 0L
    val materials = state.materials.toMutableMap()
    for ((name, id) in placeWorkers(state, situation, content)) {
        val job =
            content.economy.jobs.list
                .firstOrNull { it.name == name } ?: continue
        val beast = state.beasts[id] ?: continue
        val pay = wage(state, beast, job, situation, content)
        val jackpot = job.jackpot
        val lucky =
            jackpot != null &&
                WorldRandom(state.seed, "jackpot:$block").below(100) < (jackpot.chance * 100).toInt()
        gold += pay * hours * if (lucky) 1 + jackpot.hours else 1.0
        if (name == NIGHT_WATCH) watched = to - from
        MATERIAL_JOBS[name]?.let { (material, facility) ->
            val gain = hours * (1 + MATERIAL_BONUS * facilityLevel(state, facility))
            val project = 1 + projectBonus(state, ProjectKind.Material)
            materials[material] = (materials[material] ?: 0.0) + gain * project
        }
    }
    val books = state.books + hours * BOOKS_PER_HOUR * facilityLevel(state, Facility.Library)
    return search(state.copy(gold = state.gold + gold, materials = materials, books = books), watched)
}

private fun search(
    state: GameState,
    millis: Long,
): GameState {
    val watched = state.watched + millis
    var items = state.items
    for (hour in state.watched / HOUR_MILLIS until watched / HOUR_MILLIS) {
        val random = WorldRandom(state.seed, "lost:$hour")
        if (random.below(100) >= FOUND_PERCENT) continue
        val found = random.pick(FOUND_ITEMS)
        items = items + (found to (items[found] ?: 0) + 1)
    }
    return state.copy(watched = watched, items = items)
}

private fun trainBeasts(
    before: GameState,
    after: GameState,
    leader: Tool?,
    working: Set<Int>,
    content: GameContent,
): GameState {
    val gained = (after.heroes[leader]?.xp ?: 0.0) - (before.heroes[leader]?.xp ?: 0.0)
    if (gained <= 0 || after.beasts.isEmpty()) return after
    val inn = 1 + INN_XP_BONUS * facilityLevel(after, Facility.Inn)
    val beasts =
        after.beasts.mapValues { (id, beast) ->
            val share =
                when {
                    beastRef(id) in after.companions -> content.economy.monster.xpShare
                    id in working -> content.economy.monster.xpShare / 2 * inn
                    else -> 0.0
                }
            beast.copy(xp = beast.xp + gained * share)
        }
    return after.copy(beasts = beasts)
}
