package dawn.core.battle

import dawn.core.world.WorldRandom
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertTrue

/** 조정에 쓰지 않은 편성의 시작 번호. 난이도 규칙을 확인하는 표본. */
private const val HELD_OUT = 20_000

/** 상위 편성 48개 중 규칙을 켜도 남아도 되는 수. 넷 중 하나는 바뀌어야 함. */
private const val MOST_KEPT = 36

/** 무작위 편성 1만 개의 밸런스 계산. 결과는 `core/build/balance.txt`. */
class BalanceSimulator {
    private class Party(
        val label: String,
        val team: List<BattleUnit>,
    )

    private val paths = content.jobs.flatMap { (key, kit) -> kit.paths.indices.map { key to it + 1 } }
    private val refs = listOf(60, 180, 300, 420)
    private val encounters = ConcurrentHashMap<Int, List<BattleUnit>>()

    private fun enemies(stage: Int) = encounters.getOrPut(stage) { content.stageEnemies(stage, 11, 0) }

    private fun party(index: Int): Party {
        val random = WorldRandom(index.toLong(), "party")
        val (job, path) = paths[index % paths.size]
        val pets = content.pets.keys.toList()
        val beasts = content.beasts.keys.toList()
        val team = mutableListOf(content.heroUnit(job, path, "hero"))
        team += content.petUnit(random.pick(pets), 3, "main")
        repeat(2) { i ->
            team +=
                if (random.below(2) == 0) {
                    content.petUnit(random.pick(pets), 3, "p$i")
                } else {
                    content.beastUnit(random.pick(beasts), "b$i").scaled(85)
                }
        }
        return Party("${content.jobs.getValue(job).paths[path - 1].name}", team)
    }

    private fun grownParty(index: Int): Party {
        val random = WorldRandom(index.toLong(), "grown")
        val (job, path) = paths[index % paths.size]
        val pets = content.pets.keys.toList()
        val beasts = content.beasts.keys.toList()
        val team = mutableListOf(content.heroUnit(job, path, "hero"))
        repeat(3) { i ->
            team +=
                if (i == 0 || random.below(2) == 0) {
                    content.petUnit(random.pick(pets), 1 + random.below(3), "p$i", random.below(6))
                } else {
                    content.beastUnit(random.pick(beasts), "b$i").scaled(85)
                }
        }
        repeat(random.below(4)) { i ->
            val (other, branch) = random.pick(paths)
            team += content.heroUnit(other, branch, "m$i").asMember()
        }
        val traits = List(3) { random.pick(content.traits.values.toList()) }
        val natures = team.associate { it.id to random.pick(content.natures.values.toList()) }
        val geared =
            team.map {
                val gear = Mods(attack = random.below(11), hp = random.below(11), crit = random.below(6))
                it.copy(mods = it.mods + gear)
            }
        return Party(
            content.jobs
                .getValue(job)
                .paths[path - 1]
                .name,
            geared.withTraits(traits, natures.filterKeys { it.startsWith("p") }),
        )
    }

    private fun scaledFor(
        team: List<BattleUnit>,
        ref: Int,
        percent: Int = 100,
    ) = team.map { it.scaled(enemyScale(ref) * percent / 1_000_000) }

    private fun wins(
        team: List<BattleUnit>,
        stage: Int,
    ) = fight(team, enemies(stage), stage.toLong()).winner == Side.Ally

    private fun reached(team: List<BattleUnit>): Int {
        var low = 0
        var high = LAST_STAGE
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (wins(team, mid)) low = mid else high = mid - 1
        }
        return low
    }

    private fun format(value: Double) = String.format(Locale.ROOT, "%.1f", value)

    @Test
    fun `밸런스`() {
        val out = StringBuilder()
        val results =
            (0 until 10_000)
                .toList()
                .parallelStream()
                .map { i ->
                    val party = grownParty(i)
                    val ref = refs[(i / paths.size) % refs.size]
                    Triple(party.label, ref, reached(scaledFor(party.team, ref)))
                }.toList()
        for (ref in refs) {
            val here = results.filter { it.second == ref }
            val mean = here.map { it.third }.average()
            out.appendLine("기준 $ref: 평균 ${format(mean)}, 최소 ${here.minOf { it.third }}, 최대 ${here.maxOf { it.third }}")
        }
        val means = refs.associateWith { ref -> results.filter { it.second == ref }.map { it.third }.average() }
        out.appendLine("전체 평균 ${format(results.map { it.third }.average())}")
        val gaps =
            results.groupBy { it.first }.mapValues { (_, group) ->
                (group.map { it.third / means.getValue(it.second) }.average() - 1) * 100
            }
        for ((label, gap) in gaps) out.appendLine("$label: ${format(gap)}%")
        val failures = mutableListOf<String>()
        rules(out, failures)
        overview(out)
        File("build/balance.txt").writeText(out.toString())
        for ((label, gap) in gaps) assertTrue(gap in -10.0..10.0, "$label $gap")
        assertTrue(failures.isEmpty(), "$failures")
    }

    private class Rule(
        val name: String,
        val stages: List<Int>,
        val strip: (BattleUnit) -> BattleUnit,
    )

    private fun rules(
        out: StringBuilder,
        failures: MutableList<String>,
    ) {
        val elite = content.eliteTraits.toSet()
        val cases =
            listOf(
                Rule("보통 중간보스 국면", (130..230 step 20).toList()) { u ->
                    u.copy(skills = u.skills.filter { it.below == 0 })
                },
                Rule("어려움 정예 특징", (245..345 step 20).toList()) { u ->
                    u.copy(skills = u.skills.filter { it !in elite })
                },
                Rule("지옥 보스 추가 특징", (380..480 step 20).toList()) { u -> u.copy(skills = u.skills.dropLast(1)) },
            )
        val parties = (HELD_OUT until HELD_OUT + 480).map(::party)
        for (rule in cases) {
            val scores =
                parties
                    .parallelStream()
                    .map { party ->
                        var before = 0
                        var after = 0
                        for (stage in rule.stages) {
                            val foes = enemies(stage)
                            val plain = foes.map(rule.strip)
                            for (percent in listOf(80, 100, 125)) {
                                val team = scaledFor(party.team, stage, percent)
                                for (seed in 1L..3L) {
                                    if (fight(team, plain, seed).winner == Side.Ally) before++
                                    if (fight(team, foes, seed).winner == Side.Ally) after++
                                }
                            }
                        }
                        Triple(party, before, after)
                    }.toList()
            val total = scores.size * rule.stages.size * 9 / 100.0
            out.appendLine(
                "${rule.name}: 승률 규칙 없음 ${format(scores.sumOf { it.second } / total)}% " +
                    "-> 있음 ${format(scores.sumOf { it.third } / total)}%",
            )
            val before = scores.sortedByDescending { it.second }.take(48)
            val after = scores.sortedByDescending { it.third }.take(48)
            val kept = (before.map { it.first }.toSet() intersect after.map { it.first }.toSet()).size
            out.appendLine("  상위 10% 편성 48개 중 그대로 남은 수 $kept")
            if (kept > MOST_KEPT) failures += "${rule.name} 상위 편성 유지 $kept"
            for (stage in rule.stages) {
                val foes = enemies(stage)
                val rate = { group: List<Party> ->
                    group
                        .parallelStream()
                        .mapToInt { p ->
                            val team = scaledFor(p.team, stage)
                            (1L..20L).count { fight(team, foes, it).winner == Side.Ally }
                        }.sum() * 100.0 / (group.size * 20)
                }
                val best = rate(after.map { it.first })
                out.appendLine("  ${foes.first().id}($stage): 전체 ${format(rate(parties))}%, 상위 10% ${format(best)}%")
                if (best < 25) failures += "${rule.name} $stage 상위 승률 $best"
            }
        }
    }

    private fun floorWon(
        team: List<BattleUnit>,
        floor: Int,
    ) = content.towerFloor(floor, team, 7).fight(floor.toLong()).winner == Side.Ally

    private fun overview(out: StringBuilder) {
        val bosses =
            (20..LAST_STAGE step 20).map { stage ->
                val won = (0 until 200).count { wins(scaledFor(party(it).team, stage), stage) }
                "$stage:${won / 2}%"
            }
        out.appendLine("지역 보스 승률(같은 기준 전력) $bosses")
        val normal =
            (1..LAST_STAGE step 7).map { stage ->
                (0 until 50).count { wins(scaledFor(party(it).team, stage), stage) } * 2
            }
        out.appendLine("7스테이지 간격 승률 $normal")
        for (stage in 370..LAST_STAGE step 20) {
            val best =
                (0 until 480)
                    .toList()
                    .parallelStream()
                    .map { i ->
                        (1L..20L).count {
                            fight(scaledFor(party(i).team, stage), enemies(stage), it).winner ==
                                Side.Ally
                        }
                    }.toList()
                    .sortedDescending()
                    .take(48)
                    .sum() / 9.6
            out.appendLine("지옥 중간보스 ${enemies(stage).first().id}($stage): 상위 10% ${format(best)}%")
            assertTrue(best >= 25, "$stage $best")
        }
        for (percent in listOf(100, 150, 200)) {
            val teams = (0 until 48).map { scaledFor(party(it).team, LAST_STAGE, percent) }
            val tower = teams.count { team -> (1..TOP_FLOOR).all { floorWon(team, it) } }
            val gates =
                (0..2).map { gate ->
                    teams.count { fight(it, content.belmor(3, gate, 7), 7).winner == Side.Ally }
                }
            out.appendLine("기준 480의 $percent% 편성 48개: 탑 100층 완주 $tower, 지옥 관문 통과 $gates")
        }
        val pair = listOf(content.heroUnit("swordsman", 0, "h"), content.petUnit("moru", 1, "p"))
        out.appendLine("Lv.1 대장과 환수의 1스테이지 승률 ${(1L..100L).count { fight(pair, enemies(1), it).winner == Side.Ally }}%")
    }
}
