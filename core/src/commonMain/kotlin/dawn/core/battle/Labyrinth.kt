package dawn.core.battle

import dawn.core.world.WorldRandom
import kotlinx.serialization.Serializable

private const val ROOMS = 12
private const val OFFERS = 3
private const val FULL = 10_000
private const val ENTRY_STAGE = 40
private val forks = setOf(3, 6, 9)

/** 미궁 칸의 종류. */
enum class RoomKind { Battle, Elite, Treasure, Shelter, Merchant, Boss }

/** 그 미궁 안에서만 유지되는 축복. */
enum class Blessing(
    internal val mods: Mods,
) {
    Might(Mods(attack = 15)),
    Vigor(Mods(hp = 15)),
    Mercy(Mods(heal = 25)),
    Ward(Mods(passives = listOf(Passive(PassiveKind.StartShield, 10)))),
    Venom(Mods(passives = listOf(Passive(PassiveKind.DotDamage, 25)))),
    Revival(Mods()),
    Spread(Mods(passives = listOf(Passive(PassiveKind.BurnSpread, 1)))),
    Burst(Mods(passives = listOf(Passive(PassiveKind.ShieldBurst, 100)))),
    Echo(Mods(passives = listOf(Passive(PassiveKind.FirstCastTwice, 1)))),
}

/** 지나온 칸 하나. [offer]는 갈림길의 축복 후보, [picked]는 고른 것, [vitals]는 칸을 나올 때의 상태. */
@Serializable
data class Room(
    val kind: RoomKind,
    val won: Boolean,
    val vitals: Map<String, Vitals>,
    val offer: List<Blessing> = emptyList(),
    val picked: Blessing? = null,
)

/** 다시 볼 미궁의 전투 하나. */
@Serializable
data class LabyrinthFight(
    val encounter: Encounter,
    val seed: Long,
)

/** 미궁 한 번의 결과. [last]는 마지막으로 치른 전투. */
@Serializable
data class LabyrinthRun(
    val rooms: List<Room>,
    val cleared: Boolean,
    val last: LabyrinthFight? = null,
)

private fun Map<String, Vitals>.rest(
    team: List<BattleUnit>,
    percent: Int,
    energy: Int,
): Map<String, Vitals> {
    val caps = team.associate { it.id to it.energyMax }
    return mapValues { (id, v) ->
        val filled = (v.energy + energy).coerceAtMost(caps.getValue(id))
        if (v.hp == 0) v else Vitals((v.hp + percent * 100).coerceAtMost(FULL), filled)
    }
}

/**
 * 12칸 미궁. 체력과 신성력은 칸 사이에 이어지고 쓰러진 아군은 돌아오지 않음.
 *
 * [picks]는 갈림길마다 고른 후보 번호이고 모자라면 첫째.
 */
fun BattleContent.labyrinth(
    team: List<BattleUnit>,
    difficulty: Int,
    seed: Long,
    picks: List<Int> = emptyList(),
): LabyrinthRun {
    val random = WorldRandom(seed, "labyrinth")
    val scale = enemyScale(difficulty * PER_DIFFICULTY + ENTRY_STAGE)
    val blessings = mutableListOf<Blessing>()
    val rooms = mutableListOf<Room>()
    var last: LabyrinthFight? = null
    var vitals =
        team.associate {
            it.id to
                Vitals(FULL, if (it.kind == UnitKind.Hero) BattleTuning.HERO_ENERGY_START else 0)
        }
    for (number in 1..ROOMS) {
        val kind = if (number == ROOMS) RoomKind.Boss else random.pick(RoomKind.entries - RoomKind.Boss)
        var won = true
        val enemies =
            when (kind) {
                RoomKind.Battle, RoomKind.Elite -> {
                    List(if (kind == RoomKind.Elite) OFFERS else 2) { i ->
                        val beast = random.pick(beasts.values.toList())
                        val rank = if (kind == RoomKind.Elite) BattleTuning.ELITE_RANK else 100L
                        enemy("${beast.key}-$i", beast.role, beast.element, scale, rank, beast.skills.asReversed())
                    }
                }

                RoomKind.Boss -> {
                    val kit = random.pick(dungeonBosses)
                    listOf(
                        enemy(
                            kit.name,
                            Role.Attack,
                            Element.Wind,
                            scale,
                            BattleTuning.MID_RANK,
                            kit.skills,
                            UnitKind.Boss,
                        ),
                    )
                }

                RoomKind.Shelter -> {
                    vitals = vitals.rest(team, BattleTuning.SHELTER_HEAL, BattleTuning.SHELTER_ENERGY)
                    emptyList()
                }

                RoomKind.Merchant -> {
                    vitals = vitals.rest(team, BattleTuning.POTION_HEAL, 0)
                    emptyList()
                }

                RoomKind.Treasure -> {
                    emptyList()
                }
            }
        if (enemies.isNotEmpty()) {
            val blessed = team.map { it.copy(mods = blessings.fold(it.mods) { sum, b -> sum + b.mods }) }
            val armed = blessed.map { it.copy(passives = it.passives + it.mods.passives) }
            val rules = BattleRules(petRevive = Blessing.Revival in blessings, start = vitals)
            val encounter = Encounter(armed, enemies, rules, emptyList())
            last = LabyrinthFight(encounter, seed + number)
            val result = encounter.fight(seed + number)
            won = result.winner == Side.Ally
            vitals = result.allies
        }
        var offer = emptyList<Blessing>()
        var picked: Blessing? = null
        if (won && number in forks) {
            val pool = (Blessing.entries - blessings.toSet()).toMutableList()
            offer = List(OFFERS) { pool.removeAt(random.below(pool.size)) }
            picked = offer[picks.getOrElse(blessings.size) { 0 }.coerceIn(0, OFFERS - 1)]
            blessings += picked
        }
        rooms += Room(kind, won, vitals, offer, picked)
        if (!won) break
    }
    return LabyrinthRun(rooms, rooms.size == ROOMS && rooms.last().won, last)
}
