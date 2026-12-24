package dawn.core.expedition

import dawn.core.game.Facility
import dawn.core.game.GameState
import dawn.core.game.facilityLevel
import dawn.core.game.heroLevel
import dawn.core.usage.Tool
import java.io.File
import kotlin.test.Test

private const val DAY = 24 * 60 * MINUTE

/**
 * 하루 16시간 켜 두고 꺼 둔 8시간은 다음 실행에서 모두 받는 사람의 값.
 *
 * 설계서 5장의 성장 속도를 실제 엔진으로 재는 계산. `./gradlew :core:growthSim`, 결과는 `core/build/growth.txt`.
 *
 * `-Pdays`, `-Pseeds`, `-Pjobs`로 기간, 시드 수, 직업 비교를 바꿈.
 */
class GrowthSimulator {
    private val days = System.getProperty("days")?.toInt() ?: 730
    private val seeds = System.getProperty("seeds")?.toLong() ?: 3L

    private class Run(
        val clear: List<Int?>,
        val village: Int?,
        val state: GameState,
        val marks: String,
    )

    private fun day(
        day: Int,
        daily: Long,
        tools: List<Tool>,
    ): List<Spent> {
        if (daily == 0L || day.mod(7) >= 5) return emptyList()
        return tools.flatMap { tool ->
            val start = NOW + day * DAY + 9 * 60 * MINUTE
            List(16) { Spent(tool, start + it * 30 * MINUTE, daily / 16 / tools.size) }
        }
    }

    private fun simulate(
        seed: Long,
        daily: Long,
        tools: List<Tool>,
        until: Int = days,
    ): Run {
        var state = install(seed, tools)
        val clear = MutableList<Int?>(4) { null }
        var village: Int? = null
        val marks = StringBuilder()
        var last = emptyList<Spent>()
        for (day in 0 until until) {
            val today = day(day, daily, tools)
            for (hour in listOf(8, 16, 24)) {
                state = advance(state, Usage(last + today), NOW + day * DAY + hour * 60 * MINUTE, expedition)
            }
            last = today
            for (i in 0 until state.thrones) if (clear[i] == null) clear[i] = day + 1
            if (village == null && Facility.entries.all { facilityLevel(state, it) >= 10 }) village = day + 1
            if (day + 1 in listOf(3, 7, 14, 30, 60, 120, 200, 300, 500)) {
                val level = tools.maxOf { heroLevel(state, it, expedition.game) }
                marks.append(" d${day + 1}:s${state.stage}/L$level/T${state.tower}/P${state.pets.size}")
            }
            if (village != null && state.thrones == 4) break
        }
        return Run(clear, village, state, marks.toString())
    }

    private fun median(values: List<Int?>): String {
        val sorted = values.map { it ?: Int.MAX_VALUE }.sorted()
        return sorted[sorted.size / 2].takeIf { it != Int.MAX_VALUE }?.toString() ?: "-"
    }

    @Test
    fun `성장 속도`() {
        val out = StringBuilder()
        val levels = listOf(0L, 200_000L, 2_000_000L, 10_000_000L, 50_000_000L, 200_000_000L)
        val parties = System.getProperty("tools")?.toInt() ?: Tool.entries.size
        val cases = (1..parties).map { Tool.entries.take(it) }.flatMap { t -> levels.map { t to it } }
        val results =
            cases
                .flatMap { case -> (1..seeds).map { case to it } }
                .parallelStream()
                .map { (case, seed) -> case to simulate(seed, case.second, case.first) }
                .toList()
                .groupBy({ it.first }, { it.second })
        for (case in cases) {
            val runs = results.getValue(case)
            val clear = (0 until 4).joinToString(" ") { i -> median(runs.map { it.clear[i] }) }
            val first = runs.first()
            out.appendLine(
                "도구 ${case.first.size} 토큰 ${case.second}: $clear 마을 ${median(runs.map { it.village })}" +
                    " | stage ${first.state.stage} beasts ${first.state.beasts.size}${first.marks}",
            )
        }
        if (System.getProperty("jobs") != null) jobs(out)
        File("build/growth.txt").writeText(out.toString())
        println(out)
    }

    private fun jobs(out: StringBuilder) {
        val count = expedition.game.jobs.size
        val results =
            (0 until count * 8)
                .toList()
                .parallelStream()
                .map { seed ->
                    val run = simulate(seed.toLong(), 2_000_000, listOf(Tool.Claude), until = 200)
                    Triple(expedition.game.jobs[seed % count], run.clear[0] ?: 200, run.state.stage)
                }.toList()
        val clearMean = results.map { it.second }.average()
        val stageMean = results.map { it.third }.average()
        for ((job, group) in results.groupBy { it.first }) {
            val clear = (group.map { it.second }.average() / clearMean - 1) * 100
            val stage = (group.map { it.third }.average() / stageMean - 1) * 100
            out.appendLine("$job: 쉬움 완료일 ${clear.toInt()}%, 200일 스테이지 ${stage.toInt()}%")
        }
        out.appendLine("평균 쉬움 완료일 $clearMean, 200일 스테이지 $stageMean")
    }
}
