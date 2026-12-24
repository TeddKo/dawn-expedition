package dawn.desktop.game

import dawn.core.game.GameState
import dawn.core.game.Note
import dawn.core.game.NoteKind
import dawn.desktop.text.Strings
import kotlinx.serialization.Serializable
import java.text.NumberFormat

/** 팝업을 본 때의 숫자. */
@Serializable
data class Mark(
    val at: Long,
    val stage: Int,
    val earned: Double,
    val eggs: Int,
    val beast: Int,
    val jobs: Int,
    val bosses: Int,
)

/** 지난번에 본 뒤로 늘어난 것과 알릴 만한 일 하나. */
data class Report(
    val gold: Long = 0,
    val stages: Int = 0,
    val eggs: Int = 0,
    val captures: Int = 0,
    val jobs: Int = 0,
    val bosses: Int = 0,
    val note: Note? = null,
)

fun markOf(
    state: GameState,
    now: Long,
) = Mark(
    now,
    state.stage,
    state.march.earned,
    state.heroes.values.sumOf { it.eggs },
    state.beasts.keys.maxOrNull() ?: 0,
    state.heroes.values.sumOf { hero -> hero.paths.values.count { it.chosen != null } },
    state.cleared.size,
)

/** 드문 일이 앞. 스테이지는 숫자에 이미 있음. */
private val told =
    listOf(
        NoteKind.Difficulty,
        NoteKind.Land,
        NoteKind.Boss,
        NoteKind.Tower,
        NoteKind.Abyss,
        NoteKind.Labyrinth,
    )

/** [before]부터 [after]까지. 늘어난 것도 알릴 일도 없으면 null. */
fun reportOf(
    before: Mark,
    after: Mark,
    notes: List<Note>,
    captures: Int = 0,
): Report? {
    val report =
        Report(
            gold = (after.earned - before.earned).toLong().coerceAtLeast(0),
            stages = (after.stage - before.stage).coerceAtLeast(0),
            eggs = (after.eggs - before.eggs).coerceAtLeast(0),
            captures = captures,
            jobs = (after.jobs - before.jobs).coerceAtLeast(0),
            bosses = (after.bosses - before.bosses).coerceAtLeast(0),
            note = told.firstNotNullOfOrNull { kind -> notes.lastOrNull { it.kind == kind } },
        )
    return report.takeIf { it != Report() }
}

/** 0이 아닌 것만 이은 한 줄. */
fun Strings.reportLine(report: Report): String {
    val number = NumberFormat.getIntegerInstance(locale)
    val parts =
        listOfNotNull(
            report.gold.takeIf { it > 0 }?.let { reportGold(number.format(it)) },
            report.stages.takeIf { it > 0 }?.let(::reportStages),
            report.eggs.takeIf { it > 0 }?.let(::reportEggs),
            report.captures.takeIf { it > 0 }?.let(::reportCaptures),
            report.jobs.takeIf { it > 0 }?.let(::reportJobs),
            report.bosses.takeIf { it > 0 }?.let(::reportBosses),
        )
    return (listOf(sinceLast) + parts).joinToString(" · ")
}
