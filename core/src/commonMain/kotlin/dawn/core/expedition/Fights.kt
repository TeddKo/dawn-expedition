package dawn.core.expedition

import dawn.core.battle.BattleRules
import dawn.core.battle.BattleTuning
import dawn.core.battle.BattleUnit
import dawn.core.battle.Encounter
import dawn.core.battle.Role
import dawn.core.battle.Side
import dawn.core.battle.TOP_FLOOR
import dawn.core.battle.UnitKind
import dawn.core.battle.abyssEnemies
import dawn.core.battle.belmor
import dawn.core.battle.dungeonEnemies
import dawn.core.battle.labyrinth
import dawn.core.battle.landEnemies
import dawn.core.battle.rehearse
import dawn.core.battle.stageEnemies
import dawn.core.battle.teamPower
import dawn.core.battle.towerFloor
import dawn.core.game.AbyssCleared
import dawn.core.game.BossRematch
import dawn.core.game.Challenge
import dawn.core.game.Dungeon
import dawn.core.game.DungeonResult
import dawn.core.game.Facility
import dawn.core.game.Front
import dawn.core.game.GATES
import dawn.core.game.GameState
import dawn.core.game.LabyrinthFinished
import dawn.core.game.LandRematch
import dawn.core.game.LandStepCleared
import dawn.core.game.NoteKind
import dawn.core.game.Replay
import dawn.core.game.StageResult
import dawn.core.game.THRONES
import dawn.core.game.ThroneResult
import dawn.core.game.TowerCleared
import dawn.core.game.UpdateWorld
import dawn.core.game.beastRef
import dawn.core.game.dungeonsOpen
import dawn.core.game.facilityLevel
import dawn.core.game.labyrinthOpen
import dawn.core.game.potionsFor
import dawn.core.game.towerOpen
import dawn.core.world.MAX_SPECIES
import dawn.core.world.WorldProgress
import dawn.core.world.WorldRandom
import dawn.core.world.advanceWorld
import dawn.core.world.startWorld

private const val DAY_MILLIS = 24 * 60 * 60_000L
private const val MONDAY_SHIFT = 3L
private const val CLIMB_PER_HOUR = 10
private const val ABYSS_PER_HOUR = 5
private const val LAND_STEPS = 20

/** 편성 하나와 진 곳에 다시 도전할지 정하는 세기. */
internal class Team(
    val units: List<BattleUnit>,
) {
    val power = teamPower(units)
}

private val Run.difficulty: Int
    get() {
        val rule = content.game.economy.stages
        return ((game.stage - 1) / rule.perDifficulty).coerceIn(0, THRONES - 1)
    }

private fun Run.seedFor(key: String): Long = WorldRandom(game.seed, key).below(Int.MAX_VALUE).toLong()

private fun Run.worthTrying(
    front: Front,
    team: Team,
): Boolean = team.units.isNotEmpty() && march.lost[front]?.let { team.power > it } != false

private fun Run.settled(
    front: Front,
    team: Team,
    won: Boolean,
) {
    march = march.copy(lost = if (won) march.lost - front else march.lost + (front to team.power))
}

private fun Run.battle(
    front: Front,
    value: Int,
    encounter: Encounter,
    seed: Long,
): Boolean {
    val result = encounter.fight(seed)
    val won = result.winner == Side.Ally
    march = march.copy(replay = Replay(time, front, value, seed, encounter), defeat = result.reason)
    return won
}

private fun plain(
    allies: List<BattleUnit>,
    enemies: List<BattleUnit>,
) = Encounter(allies, enemies, BattleRules(), emptyList())

private fun Run.stageFoes(stage: Int): List<BattleUnit> {
    val week = (time / DAY_MILLIS + MONDAY_SHIFT) / 7
    return content.battle.stageEnemies(stage, game.seed, week.toInt())
}

/** 다음 스테이지 한 판. 지역 보스와 이미 깬 스테이지에서는 싸우지 않고 제자리. */
internal fun Run.hunt() {
    val stage = game.stage
    val region = content.game.economy.stages.region
    if (stage % region == 0 || stage in game.cleared) return
    val team = team()
    if (!worthTrying(Front.Stage, team)) return
    val mid = stage % region == region / 2
    val potions = if (mid) potionsFor(game, Challenge.MidBoss) else emptyList()
    val foes = stageFoes(stage)
    val won = battle(Front.Stage, stage, plain(team.units.drinking(potions), foes), seedFor("hunt$stage"))
    settled(Front.Stage, team, won)
    send(StageResult(stage, won, time, potions))
    if (won) note(if (mid) NoteKind.Boss else NoteKind.Stage, stage.toLong())
}

/** 지역 보스 자동 도전과 밤의 왕좌. */
internal fun Run.challenge() {
    if (game.autoBoss) landBoss(auto = true)
    throne()
}

/**
 * 지역 보스에게 직접 도전. 진 횟수마다 다른 시드이고 미리 싸워 보지 않음.
 *
 * [advance]한 상태에 부름. 보스 앞이 아니거나 도전권이나 싸울 캐릭터가 없으면 그대로.
 */
fun challengeBoss(
    state: GameState,
    usage: Usage,
    now: Long,
    content: ExpeditionContent,
): GameState = present(state, usage, now, content) { landBoss(auto = false) }

/** 이긴 보스 [boss]와 다시 싸움. 이기면 도전권 1장으로 증표 하나. 이긴 적이 없거나 도전권이 없으면 그대로. */
fun rematchBoss(
    state: GameState,
    usage: Usage,
    boss: String,
    now: Long,
    content: ExpeditionContent,
): GameState = present(state, usage, now, content) { rematch(boss) }

private fun present(
    state: GameState,
    usage: Usage,
    now: Long,
    content: ExpeditionContent,
    act: Run.() -> Unit,
): GameState {
    if (state.heroes.isEmpty()) return state
    val run = Run(state, usage, now, content)
    run.look(now)
    run.act()
    return run.game.copy(march = run.march)
}

private fun Run.rematch(boss: String) {
    if (boss !in game.slain || game.tickets < 1) return
    val stage = game.cleared.filter { bossAt(it) == boss }.maxOrNull() ?: return
    val team = team()
    if (team.units.isEmpty()) return
    val potions =
        potionsFor(
            game,
            if (bossAt(stage) in
                content.game.landBosses
            ) {
                Challenge.LandBoss
            } else {
                Challenge.MidBoss
            },
        )
    val seed = seedFor("rematch$boss:${game.bossTokens[boss]}:${game.losses}")
    val won = battle(Front.Boss, stage, plain(team.units.drinking(potions), stageFoes(stage)), seed)
    send(BossRematch(boss, won, potions))
    note(if (won) NoteKind.Boss else NoteKind.Defeat, stage.toLong())
}

private fun Run.bossAt(stage: Int): String? {
    val region = content.game.economy.stages.region
    val names =
        when ((stage - 1) % region + 1) {
            region -> content.game.landBosses
            region / 2 -> content.game.midBosses
            else -> return null
        }
    return names[(stage - 1) / region % names.size]
}

private fun Run.landBoss(auto: Boolean) {
    val stage = game.stage
    val waiting = stage % content.game.economy.stages.region == 0 && stage !in game.cleared
    if (!waiting || game.tickets < 1) return
    val team = team()
    if (team.units.isEmpty() || (auto && !worthTrying(Front.Boss, team))) return
    val potions = potionsFor(game, Challenge.LandBoss)
    val allies = team.units.drinking(potions)
    val foes = stageFoes(stage)
    val seed = seedFor(if (auto) "boss$stage" else "boss$stage:${game.losses}")
    val wins = if (auto) rehearse(allies, foes, seed) else BattleTuning.REHEARSALS
    if (wins < BattleTuning.WINS_TO_CHALLENGE) {
        settled(Front.Boss, team, won = false)
        march = march.copy(declined = wins * 100 / BattleTuning.REHEARSALS)
        return
    }
    val won = battle(Front.Boss, stage, plain(allies, foes), seed)
    settled(Front.Boss, team, won)
    march = march.copy(declined = null)
    send(StageResult(stage, won, time, potions))
    note(if (won) NoteKind.Boss else NoteKind.Defeat, stage.toLong())
}

private fun Run.throne() {
    val per = content.game.economy.stages.perDifficulty
    val open = game.stage % per == 0 && game.stage in game.cleared && game.stage / per > game.thrones
    if (!open) return
    val team = team()
    if (!worthTrying(Front.Throne, team)) return
    val gate = game.gates + 1
    val level = game.stage / per - 1
    val potions = potionsFor(game, Challenge.Throne)
    val foes = content.battle.belmor(level, gate - 1, game.seed)
    val encounter = plain(team.units.drinking(potions), foes)
    val won = battle(Front.Throne, gate, encounter, seedFor("throne$level:$gate"))
    settled(Front.Throne, team, won)
    send(ThroneResult(gate, won, potions))
    if (won && gate == GATES) note(NoteKind.Difficulty, game.thrones.toLong())
}

/** 아직 못 이긴 던전 하나. 한 번 이긴 던전의 열쇠는 가득 차면 저절로 씀. */
internal fun Run.dungeons() {
    if (!dungeonsOpen(game) || game.keys < 1) return
    val dungeon = Dungeon.entries.firstOrNull { it !in game.dungeons } ?: return
    val team = team()
    if (!worthTrying(Front.Dungeon, team)) return
    val foes = content.battle.dungeonEnemies(dungeon.ordinal, difficulty)
    val won = battle(Front.Dungeon, dungeon.ordinal, plain(team.units, foes), seedFor("dungeon${dungeon.ordinal}"))
    settled(Front.Dungeon, team, won)
    send(DungeonResult(dungeon, won))
}

internal fun Run.labyrinth() {
    if (!labyrinthOpen(game) || game.labyrinths < 1) return
    val team = team()
    if (!worthTrying(Front.Labyrinth, team)) return
    val potions = potionsFor(game, Challenge.Labyrinth)
    val seed = seedFor("maze${game.labyrinthRuns}")
    val run = content.battle.labyrinth(team.units.drinking(potions), difficulty, seed)
    run.last?.let { battle(Front.Labyrinth, game.labyrinthRuns + 1, it.encounter, it.seed) }
    val won = run.cleared
    settled(Front.Labyrinth, team, won)
    send(LabyrinthFinished(won, time, potions))
    if (won) note(NoteKind.Labyrinth, game.labyrinthRuns.toLong())
}

/** 이길 수 있는 층까지. */
internal fun Run.tower() {
    if (!towerOpen(game)) return
    repeat(CLIMB_PER_HOUR) {
        val floor = game.tower + 1
        if (floor > TOP_FLOOR) return
        val team = team()
        if (!worthTrying(Front.Tower, team)) return
        val potions = potionsFor(game, Challenge.Tower)
        val encounter = content.battle.towerFloor(floor, team.units.drinking(potions), game.seed)
        val won = battle(Front.Tower, floor, encounter, seedFor("tower$floor"))
        settled(Front.Tower, team, won)
        if (!won) return
        send(TowerCleared(floor, potions, hiddenRoom(floor, team.units)))
        note(NoteKind.Tower, floor.toLong())
    }
}

/** 숨겨진 방 12개의 층과 그 층을 깬 편성의 조건. */
private val hiddenRooms: Map<Int, (List<BattleUnit>) -> Boolean> =
    mapOf(
        8 to { team -> team.count { it.kind == UnitKind.Hero } == 1 },
        17 to { team -> others(team).none { it.role == Role.Healer } },
        23 to { team -> others(team).groupingBy { it.element }.eachCount().any { it.value >= 2 } },
        31 to { team -> others(team).map { it.element }.distinct().size >= 3 },
        38 to { team -> team.count { it.kind == UnitKind.Hero } >= 2 },
        44 to { team -> others(team).size == 1 },
        52 to { team -> team.none { it.role == Role.Guard } },
        59 to { team -> others(team).any { it.kind == UnitKind.Monster } },
        66 to { team -> others(team).none { it.kind == UnitKind.Monster } },
        73 to { team -> team.any { it.role == Role.Healer } && team.any { it.role == Role.Guard } },
        85 to { team -> others(team).all { it.role == Role.Attack } },
        97 to { team -> team.map { it.role }.distinct().size == Role.entries.size },
    )

private fun others(team: List<BattleUnit>) = team.filter { it.kind != UnitKind.Hero }

internal fun hiddenRoom(
    floor: Int,
    team: List<BattleUnit>,
): Boolean = hiddenRooms[floor]?.invoke(team) == true

internal fun Run.abyss() {
    if (game.thrones < THRONES) return
    repeat(ABYSS_PER_HOUR) {
        val depth = game.abyss + 1
        val team = team()
        if (!worthTrying(Front.Abyss, team)) return
        val foes = content.battle.abyssEnemies(depth, game.seed)
        val won = battle(Front.Abyss, depth, plain(team.units, foes), seedFor("abyss$depth"))
        settled(Front.Abyss, team, won)
        if (!won) return
        send(AbyssCleared(depth))
        note(NoteKind.Abyss, depth.toLong())
    }
}

private fun Run.progress(): WorldProgress {
    val species = (game.dex + game.beasts.values.map { it.species }).size
    return WorldProgress(
        clearedLands = game.clearedLands,
        species = minOf(MAX_SPECIES, species),
        facilityLevels = Facility.entries.sumOf { facilityLevel(game, it) },
        towerFloors = game.tower,
        rematches = game.rematches,
        days = (time / DAY_MILLIS - game.installDay).toInt().coerceAtLeast(0),
    )
}

/** 쉬움을 끝낸 뒤의 새 땅. 한 시간에 한 칸이고 본 원정을 막지 않음. */
internal fun Run.lands() {
    if (game.thrones < 1) return
    val progress = progress()
    val before = game.world ?: startWorld(game.seed, content.world, progress)
    val world = advanceWorld(before, progress, content.world, game.stage)
    if (world != game.world) send(UpdateWorld(world))
    val land = world.lands.firstOrNull { it.id !in game.clearedLands }
    val team = team()
    if (land != null) {
        if (!worthTrying(Front.Land, team)) return
        val step = game.landStep + 1
        val foes = content.battle.landEnemies(land, step, game.seed)
        val won = battle(Front.Land, step, plain(team.units, foes), seedFor("land${land.id}$step"))
        settled(Front.Land, team, won)
        if (!won) return
        send(LandStepCleared(land.id, step))
        if (step == LAND_STEPS) note(NoteKind.Land, game.clearedLands.size.toLong())
        return
    }
    val again = world.lands.lastOrNull() ?: return
    if (game.tickets < content.game.economy.tickets.max || team.units.isEmpty()) return
    val foes = content.battle.landEnemies(again, LAND_STEPS, game.seed)
    val seed = seedFor("rematch${again.id}:${game.rematches[again.id] ?: 0}")
    send(LandRematch(again.id, plain(team.units, foes).fight(seed).winner == Side.Ally))
}
