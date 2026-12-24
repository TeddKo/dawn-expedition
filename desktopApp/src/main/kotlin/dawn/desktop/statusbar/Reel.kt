package dawn.desktop.statusbar

import dawn.core.battle.ActionKind
import dawn.core.battle.BattleEvent
import dawn.core.battle.BattleUnit
import dawn.core.battle.EventKind
import dawn.core.battle.Role
import dawn.core.battle.Side
import dawn.core.battle.UnitKind
import dawn.core.battle.Vitals
import dawn.core.game.Front
import dawn.core.game.Replay
import dawn.core.world.Land

/** 동작 하나를 보이는 프레임 수. */
internal const val BEAT_FRAMES = 4
internal const val REEL_INTRO = 8
private const val MIN_OUTRO = 12
private const val MAX_BEATS = 40
private const val MAX_PARTY = 8
private const val FULL = 10_000f

/** [FRAME_CYCLE]의 약수라 프레임 번호가 처음으로 돌아가도 끊기지 않는 길이. */
private val lengths = listOf(48, 51, 64, 68, 96, 102, 128, 136, 192, 204, 272, 384)

private val healFx = SkillFx(FxShape.Heal, FxTone.Light)

/** 동작이 끝난 때 남아 있는 보호막과 지속 피해. */
internal enum class Mark { Shield, Burn, Poison, Bleed }

/** 기록에는 끝난 때가 없어 걸린 뒤 이 틱 동안 보임. */
private const val SHIELD_TICKS = 60
private const val HARM_TICKS = 30

private val harms =
    mapOf(ActionKind.Burn to Mark.Burn, ActionKind.Dot to Mark.Poison, ActionKind.Bleed to Mark.Bleed)

internal data class ReelHit(
    val target: Int,
    val amount: Long,
    val heal: Boolean,
)

/** 동작 하나. 번호는 [Reel.sprites]의 번호이고 `health`와 `energy`는 동작이 끝난 때의 0에서 1. */
internal data class ReelBeat(
    val actor: Int,
    val fx: SkillFx,
    val hits: List<ReelHit>,
    val health: List<Float>,
    val energy: List<Float>,
    val marks: List<Set<Mark>> = emptyList(),
)

/**
 * 마지막 전투를 장면의 빠르기로 줄인 것. 한 번 만들어 계속 되풀이함.
 *
 * [sprites]는 전투의 유닛 순서. [party]는 원정대장, 환수, 나머지 순서의 번호, [foes]는 적의 번호.
 * [front]와 [value]는 싸운 곳, [land]는 새 땅에서 싸웠을 때의 그 땅.
 */
class Reel internal constructor(
    internal val sprites: List<String>,
    internal val party: List<Int>,
    internal val foes: List<Int>,
    internal val start: ReelBeat,
    internal val beats: List<ReelBeat>,
    internal val won: Boolean,
    internal val length: Int,
    internal val boss: Boolean,
    internal val front: Front = Front.Stage,
    internal val value: Int = 1,
    internal val land: Land? = null,
)

private class Act(
    val tick: Int,
    val source: Int,
    var fx: SkillFx?,
    val hits: MutableList<ReelHit> = mutableListOf(),
    var kills: Boolean = false,
) {
    val marked get() = fx != null || kills
}

/** 전투 기록을 동작으로 묶음. 같은 틱에 같은 유닛이 한 일은 한 동작. */
private fun actsOf(
    events: List<BattleEvent>,
    units: List<BattleUnit>,
    sprites: List<String>,
): List<Act> {
    val acts = mutableListOf<Act>()
    val open = mutableMapOf<Int, Act>()

    fun actOf(
        tick: Int,
        source: Int,
    ) = open[source]?.takeIf { it.tick == tick } ?: Act(tick, source, null).also {
        open[source] = it
        acts += it
    }
    for (event in events) {
        when (event.kind) {
            EventKind.Skill -> {
                val name = units[event.source].skills.getOrNull(event.value.toInt())?.name
                val fx = name?.let(::skillFxNamed) ?: skillsOf(sprites[event.source]).skill
                Act(event.tick, event.source, fx).also {
                    open[event.source] = it
                    acts += it
                }
            }

            EventKind.Charge -> {
                actOf(event.tick, event.source).fx = bossWarning
            }

            EventKind.Damage, EventKind.Heal -> {
                actOf(event.tick, event.source).hits +=
                    ReelHit(event.target, event.value, event.kind == EventKind.Heal)
            }

            EventKind.Down -> {
                open[event.source]?.kills = true
            }

            else -> {}
        }
    }
    return acts.filter { it.hits.isNotEmpty() || it.fx != null }
}

/** 기술과 마지막 일격은 남기고 평타를 고르게 덜어 [MAX_BEATS]개까지. */
private fun picked(acts: List<Act>): List<Act> {
    if (acts.size <= MAX_BEATS) return acts

    fun <T> even(
        list: List<T>,
        count: Int,
    ) = if (list.size <= count) list else List(count) { list[it * list.size / count] }
    val marked = even(acts.dropLast(1).filter { it.marked }, MAX_BEATS - 1)
    val plain = even(acts.dropLast(1).filterNot { it.marked }, MAX_BEATS - 1 - marked.size)
    val kept = (marked + plain).toSet()
    return acts.filter { it in kept } + acts.last()
}

/** [tick]에 유닛마다 남아 있는 보호막과 지속 피해. 쓰러지거나 되살아나면 사라짐. */
private fun marksAt(
    events: List<BattleEvent>,
    tick: Int,
    units: Int,
): List<Set<Mark>> {
    val since = List(units) { mutableMapOf<Mark, Int>() }
    val shield = LongArray(units)
    for (event in events) {
        if (event.tick > tick) break
        when (event.kind) {
            EventKind.Shield -> {
                shield[event.target] += event.value
                since[event.target][Mark.Shield] = event.tick
            }

            EventKind.Damage -> {
                shield[event.target] = (shield[event.target] - event.value).coerceAtLeast(0)
                if (shield[event.target] == 0L) since[event.target].remove(Mark.Shield)
            }

            EventKind.Status -> {
                harms[ActionKind.entries.getOrNull(event.value.toInt())]?.let { since[event.target][it] = event.tick }
            }

            EventKind.Down, EventKind.Revive -> {
                shield[event.target] = 0
                since[event.target].clear()
            }

            else -> {}
        }
    }
    return since.map { marks ->
        marks.filter { (mark, at) -> tick - at < if (mark == Mark.Shield) SHIELD_TICKS else HARM_TICKS }.keys
    }
}

/** [replay]를 다시 싸워 만든 장면 기록. [spriteOf]는 유닛의 그림 이름. */
internal fun reelOf(
    replay: Replay,
    land: Land? = null,
    spriteOf: (BattleUnit) -> String,
): Reel {
    val units = replay.encounter.allies + replay.encounter.enemies
    val allies = replay.encounter.allies.size
    val sprites = units.map(spriteOf)
    val ticks = mutableListOf<List<Vitals>>()
    val result = replay.fight { _, now -> ticks += now }

    fun beat(
        tick: Int,
        actor: Int,
        fx: SkillFx,
        hits: List<ReelHit>,
    ): ReelBeat {
        val now = ticks[tick.coerceIn(0, ticks.lastIndex)]
        return ReelBeat(
            actor,
            fx,
            hits,
            now.map { it.hp / FULL },
            now.mapIndexed { i, unit -> unit.energy.toFloat() / units[i].energyMax.coerceAtLeast(1) },
            marksAt(result.events, tick, units.size),
        )
    }
    val beats =
        picked(actsOf(result.events, units, sprites)).map { act ->
            val healing = act.hits.isNotEmpty() && act.hits.all { it.heal }
            val basic =
                if (healing && units[act.source].role == Role.Healer) healFx else skillsOf(sprites[act.source]).basic
            beat(act.tick, act.source, act.fx ?: basic, act.hits.toList())
        }
    // 첫째는 원정대장, 둘째는 메인 환수.
    val ids = (0 until allies).toList()
    val leader = ids.firstOrNull { units[it].kind == UnitKind.Hero }
    val pet = ids.firstOrNull { units[it].kind != UnitKind.Hero }
    val party = (listOfNotNull(leader, pet) + ids.filter { it != leader && it != pet }).take(MAX_PARTY)
    val needed = REEL_INTRO + beats.size * BEAT_FRAMES + MIN_OUTRO
    return Reel(
        sprites,
        party,
        (allies until units.size).toList(),
        beat(0, 0, healFx, emptyList()),
        beats,
        result.winner == Side.Ally,
        lengths.first { it >= needed },
        units.drop(allies).any { it.kind == UnitKind.Boss },
        replay.front,
        replay.value,
        land,
    )
}
