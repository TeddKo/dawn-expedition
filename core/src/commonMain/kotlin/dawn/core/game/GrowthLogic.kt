package dawn.core.game

import dawn.core.usage.Tool
import dawn.core.world.WorldRandom
import kotlin.math.pow

private val TRAIT_LEVELS = listOf(1, 15, 30)
private val STAGE_LEVELS = listOf(1, 10, 30)
private const val TRAIT_CHOICES = 3
internal const val REROLL_SHARDS = 30
private const val AUTO_MILLIS = 24 * 60 * 60_000L
private const val PATHS = 2

/** 직업 레벨에 따라 열리는 것. */
enum class JobUnlock(
    val level: Int,
) {
    Effect(1),
    Skill(5),
    Path(15),
    Passive(20),
    Awakening(30),
}

/** [level]까지 열린 직업의 효과와 기술. */
fun jobUnlocks(level: Int): List<JobUnlock> = JobUnlock.entries.filter { level >= it.level }

/** 환수의 성장 단계 1~3. */
fun petStage(level: Int): Int = STAGE_LEVELS.count { level >= it }

/** 누적 경험치의 레벨. 다음 레벨에 필요한 양은 `2 × 레벨^1.4`. */
fun levelOf(
    xp: Double,
    cap: Int,
    base: Double = 2.0,
    exponent: Double = 1.4,
): Int {
    var level = 1
    var left = xp
    while (level < cap) {
        val need = base * level.toDouble().pow(exponent)
        if (left < need) break
        left -= need
        level++
    }
    return level
}

internal fun difficultyOf(
    state: GameState,
    content: GameContent,
): Int = ((state.stage - 1) / content.economy.stages.perDifficulty).coerceIn(0, content.economy.level.caps.lastIndex)

private fun levelIn(
    xp: Double,
    state: GameState,
    content: GameContent,
): Int {
    val rule = content.economy.level
    return levelOf(xp, rule.caps[difficultyOf(state, content)], rule.xp[0], rule.xp[1])
}

/** [tool] 캐릭터의 레벨. 캐릭터가 없으면 0. */
fun heroLevel(
    state: GameState,
    tool: Tool,
    content: GameContent,
): Int = state.heroes[tool]?.let { levelIn(it.xp, state, content) } ?: 0

/** 환수의 레벨. */
fun petLevel(
    state: GameState,
    pet: Pet,
    content: GameContent,
): Int = levelIn(pet.xpTenths / 10.0, state, content)

/** 첫 실행에서 고를 특성 셋. */
fun firstTraitCandidates(
    seed: Long,
    content: GameContent,
): List<String> = draw(seed, "trait:first", content.traits)

/** [tool] 캐릭터의 [slot]번 특성 자리에 새로 뽑는 후보. */
fun traitCandidates(
    state: GameState,
    tool: Tool,
    slot: Int,
    content: GameContent,
): List<String> {
    val slots = state.heroes[tool]?.traits.orEmpty()
    val current = slots.getOrNull(slot)
    val rerolls = current?.let { it.rerolls + 1 } ?: 0
    val taken = slots.flatMap { it.chosen?.let(::listOf) ?: it.candidates } + current?.candidates.orEmpty()
    return draw(state.seed, "trait:$tool:$slot:$rerolls", content.traits - taken.toSet())
}

private fun draw(
    seed: Long,
    key: String,
    traits: List<String>,
): List<String> {
    val random = WorldRandom(seed, key)
    val left = traits.toMutableList()
    return List(minOf(TRAIT_CHOICES, left.size)) { left.removeAt(random.below(left.size)) }
}

internal fun autoTimes(hero: Hero): List<Long> =
    hero.traits.filter { it.chosen == null }.map { it.openedAt + AUTO_MILLIS } +
        hero.paths.values
            .filter { it.chosen == null }
            .map { it.openedAt + AUTO_MILLIS }

internal fun grow(
    state: GameState,
    now: Long,
    content: GameContent,
): GameState =
    state.heroes.keys.fold(state) { next, tool -> autoChoose(openSlots(next, tool, now, content), tool, now) }

private fun openSlots(
    state: GameState,
    tool: Tool,
    now: Long,
    content: GameContent,
): GameState {
    var next = state
    val level = heroLevel(state, tool, content)
    for (slot in next.heroes[tool]
        ?.traits
        .orEmpty()
        .size until TRAIT_LEVELS.count { level >= it }) {
        val opened = TraitSlot(now, traitCandidates(next, tool, slot, content))
        next = next.updateHero(tool) { it.copy(traits = it.traits + opened) }
    }
    if (level < JobUnlock.Path.level) return next
    return next.updateHero(tool) {
        if (it.job in it.paths) it else it.copy(paths = it.paths + (it.job to PathChoice(now)))
    }
}

private fun autoChoose(
    state: GameState,
    tool: Tool,
    now: Long,
): GameState =
    state.updateHero(tool) { hero ->
        val taken = hero.traits.mapNotNull { it.chosen }.toMutableSet()
        hero.copy(
            traits =
                hero.traits.map {
                    if (it.chosen == null && now - it.openedAt >= AUTO_MILLIS) {
                        it.copy(chosen = it.candidates.firstOrNull(taken::add))
                    } else {
                        it
                    }
                },
            paths =
                hero.paths.mapValues { (_, path) ->
                    if (path.chosen == null && now - path.openedAt >= AUTO_MILLIS) path.copy(chosen = 0) else path
                },
        )
    }

internal fun changeJob(
    state: GameState,
    command: ChangeJob,
    content: GameContent,
): GameState =
    state.updateHero(command.tool) {
        val used = it.jobChangedDay?.let { day -> command.day <= day } == true
        if (used || command.job == it.job || command.job !in content.jobs) {
            it
        } else {
            it.copy(job = command.job, jobChangedDay = command.day)
        }
    }

internal fun choosePath(
    state: GameState,
    command: ChoosePath,
): GameState =
    state.updateHero(command.tool) { hero ->
        val path = hero.paths[hero.job]
        if (path == null || command.path !in 0 until PATHS || command.path == path.chosen || path.changed) {
            hero
        } else {
            val picked = path.copy(chosen = command.path, changed = path.chosen != null)
            hero.copy(paths = hero.paths + (hero.job to picked))
        }
    }

internal fun chooseTrait(
    state: GameState,
    command: ChooseTrait,
): GameState =
    state.updateHero(command.tool) { hero ->
        val slot = hero.traits.getOrNull(command.slot)
        val taken = hero.traits.any { it.chosen == command.trait }
        if (slot == null || command.trait !in slot.candidates || taken || slot.changed) {
            hero
        } else {
            val picked = slot.copy(chosen = command.trait, changed = slot.chosen != null)
            hero.copy(traits = hero.traits.toMutableList().also { it[command.slot] = picked })
        }
    }

internal fun rerollTraits(
    state: GameState,
    command: RerollTraits,
    content: GameContent,
): GameState {
    val slot = state.heroes[command.tool]?.traits?.getOrNull(command.slot) ?: return state
    if (slot.chosen != null || state.shards < REROLL_SHARDS) return state
    val rolled =
        slot.copy(
            candidates = traitCandidates(state, command.tool, command.slot, content),
            rerolls = slot.rerolls + 1,
        )
    return state
        .copy(shards = state.shards - REROLL_SHARDS)
        .updateHero(command.tool) {
            it.copy(
                traits =
                    it.traits.toMutableList().also { list ->
                        list[command.slot] =
                            rolled
                    },
            )
        }
}
