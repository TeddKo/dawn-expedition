package dawn.desktop.game

import dawn.core.game.CreateHero
import dawn.core.game.FightMode
import dawn.core.game.FirstRun
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.game.eggCandidates
import dawn.core.game.fighters
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.game.heroLevel
import dawn.core.game.petLevel
import dawn.core.game.petStage
import dawn.core.game.traitCandidates
import dawn.core.usage.Tool
import dawn.core.usage.retirementOf
import dawn.desktop.usage.UsageSnapshot
import kotlin.math.roundToInt

private const val FULL_SPEED = 100
private const val CLASS_LEVEL = 15
private const val AWAKEN_LEVEL = 30
private const val DAY_MILLIS = 24 * 60 * 60_000L

/** 만들 수 있는 캐릭터 자리 하나와 고를 것. [first]면 원정대장. */
data class Hire(
    val tool: Tool,
    val first: Boolean,
    val jobs: List<Choice>,
    val traits: List<Choice>,
    val eggs: List<Choice>,
)

/** 첫 실행 안내에서 고른 값. [look]은 0이면 첫째 모습. */
data class NewHero(
    val tool: Tool,
    val name: String,
    val gender: Gender,
    val look: Int,
    val job: String,
    val trait: String,
    val egg: String,
)

/** 직업 그림 이름. [form]은 1이 기본, `2a`처럼 뒤는 전직 단계와 갈래. */
fun jobSprite(
    job: String,
    look: Int,
    form: String = "1",
): String = "$job-${if (look == 0) "f" else "m"}$form"

/** 도구마다 원정대장 그림과 메인 환수 그림의 이름. */
fun spritesOf(
    state: GameState,
    assets: GameAssets,
): Map<Tool, Pair<String, String>> =
    state.heroes
        .mapNotNull { (tool, hero) ->
            val pet = state.pets[hero.mainPet] ?: return@mapNotNull null
            val level = heroLevel(state, tool, assets.content)
            val path = hero.paths[hero.job]?.chosen?.let { "ab"[it.coerceIn(0, 1)] }
            val form =
                when {
                    path == null || level < CLASS_LEVEL -> "1"
                    level < AWAKEN_LEVEL -> "2$path"
                    else -> "3$path"
                }
            val stage = petStage(petLevel(state, pet, assets.content))
            tool to (jobSprite(hero.job, hero.look, form) to "${pet.species}-$stage")
        }.toMap()

/**
 * 게임의 규칙으로 만든 원정대. 싸울 캐릭터가 하나도 없는 설정이면 null.
 *
 * 최근 10분에 토큰을 쓴 도구가 모두 싸우고, 고정한 원정대장은 리타이어만 아니면 출전.
 */
fun gameParty(
    state: GameState,
    usage: UsageSnapshot?,
    disabled: Set<Tool>,
    now: Long,
): Party? {
    val members =
        Tool.entries
            .filter { it in state.heroes && it !in disabled }
            .map {
                Member(
                    it,
                    retirementOf(it, usage?.limits.orEmpty(), usage?.stops?.get(it), usage?.lastUsedAt?.get(it), now),
                )
            }
    if (members.isEmpty()) return null
    val retired = members.filter { it.retirement != null }.map { it.tool }.toSet()
    val fighting = fighters(state, usage?.recentByTool.orEmpty(), retired)
    // 대장이 막 리타이어해 아무도 고르지 못한 때는 쉬지 않는 첫 캐릭터가 이어받음.
    val leader =
        fighting.firstOrNull { it.leader }?.tool
            ?: members.map { it.tool }.firstOrNull { it !in retired && state.modes[it] != FightMode.Rest }
    val counted = members.filter { state.modes[it.tool] != FightMode.Rest || it.tool == state.pinned }
    val speed =
        if (counted.isEmpty()) {
            0
        } else {
            (FULL_SPEED.toDouble() * counted.count { it.retirement == null } / counted.size).roundToInt()
        }
    val soonest = members.minByOrNull { it.retirement?.until ?: Long.MAX_VALUE }?.tool
    return Party(
        main = state.pinned ?: leader ?: soonest ?: members.first().tool,
        leader = leader,
        members = members,
        speedPercent = speed,
        shown = listOfNotNull(leader) + fighting.map { it.tool }.filter { it != leader },
        leaderSince = state.leaderSince,
    )
}

/** 지금 만들 수 있는 캐릭터 자리. 원정대장이 없으면 켜 둔 도구마다 하나씩, 최근에 쓴 순서. */
fun hiresOf(
    state: GameState,
    assets: GameAssets,
    usage: UsageSnapshot?,
    disabled: Set<Tool>,
    language: String,
): List<Hire> {
    usage ?: return emptyList()
    val content = assets.content
    val names = assets.names(language)
    val jobs = content.jobs.map { names.jobs.getValue(it) }

    fun hire(
        tool: Tool,
        first: Boolean,
        traits: List<String>,
        eggs: List<String>,
    ) = Hire(tool, first, jobs, traits.map { names.traits.getValue(it) }, eggs.map { names.species.getValue(it) })
    if (state.heroes.isEmpty()) {
        val traits = firstTraitCandidates(state.seed, content)
        return Tool.entries
            .filter { it !in disabled }
            .sortedByDescending { usage.lastUsedAt[it] ?: 0 }
            .map { hire(it, first = true, traits, firstEggCandidates(state.seed, it, content)) }
    }
    return Tool.entries
        .filter { it in state.seen && it !in state.heroes && it !in disabled }
        .map {
            hire(it, first = false, traitCandidates(state, it, 0, content), eggCandidates(state, it, content))
        }
}

/** [hero]를 만드는 명령. 원정대가 없으면 첫 실행. 만들었으면 true. */
fun GameScope.hire(
    hero: NewHero,
    feed: Feed,
    now: Long,
    zoneOffset: Long,
): Boolean {
    if (hero.tool in state.heroes) return false
    if (state.heroes.isEmpty()) {
        send(
            FirstRun(
                hero.tool,
                state.seed,
                hero.name.trim(),
                hero.gender,
                hero.look,
                hero.job,
                hero.trait,
                hero.egg,
                now,
                (now + zoneOffset).floorDiv(DAY_MILLIS),
                usedBefore(feed, now, zoneOffset),
            ),
        )
    } else {
        send(CreateHero(hero.tool, hero.name.trim(), hero.gender, hero.look, hero.job, hero.trait, hero.egg, now))
    }
    return hero.tool in state.heroes
}
