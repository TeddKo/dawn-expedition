package dawn.core.battle

import dawn.core.world.WorldRandom

/** 진 스테이지에 다시 도전할지 정하는 팀 세기. */
fun teamPower(team: List<BattleUnit>): Long =
    team.sumOf {
        it.stats.hp * (100 + it.mods.hp) / 100 + 10 * it.stats.attack * (100 + it.mods.attack) / 100 + it.skills.size
    }

private fun seedFor(
    seed: Long,
    key: String,
): Long = WorldRandom(seed, key).below(Int.MAX_VALUE).toLong()

/** 서로 다른 시드 20번을 미리 싸워 이긴 수. */
fun rehearse(
    team: List<BattleUnit>,
    enemies: List<BattleUnit>,
    seed: Long,
): Int = (0 until BattleTuning.REHEARSALS).count { fight(team, enemies, seedFor(seed, "try$it")).winner == Side.Ally }

/** 지역 보스에 자동 도전할 만한지 여부. */
fun worthChallenging(
    team: List<BattleUnit>,
    enemies: List<BattleUnit>,
    seed: Long,
): Boolean = rehearse(team, enemies, seed) >= BattleTuning.WINS_TO_CHALLENGE
