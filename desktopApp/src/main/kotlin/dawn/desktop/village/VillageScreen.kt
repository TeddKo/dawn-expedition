package dawn.desktop.village

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dawn.core.game.GameCommand
import dawn.core.game.SpendStyle
import dawn.desktop.game.ActionRow
import dawn.desktop.game.GameView
import dawn.desktop.game.PickRow
import dawn.desktop.game.amountText
import dawn.desktop.game.rememberSprite
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppChoice
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppNavRow
import dawn.desktop.ui.AppPortrait
import dawn.desktop.ui.AppRows
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppValueRow
import dawn.desktop.ui.GroupStyle

private const val JOBS = 0
private const val BEASTS = 1
private const val FACILITIES = 2

/** 마을의 일터, 마물, 시설, 골드와 마물 하나의 자세한 화면. */
@Composable
fun VillageScreen(
    game: GameView,
    play: (GameCommand) -> Unit,
    nav: @Composable () -> Unit,
) {
    var opened by remember { mutableStateOf<Int?>(null) }
    var tab by remember { mutableIntStateOf(JOBS) }
    var deeper by remember { mutableStateOf<Deeper?>(null) }
    val text = LocalStrings.current
    val words = text.game
    val beastList = rememberLazyListState()
    val beasts = remember(game, text) { beastRows(game, text) }
    val beast = beasts.firstOrNull { it.id == opened }
    if (beast != null) {
        val actions = remember(game, text, beast.id) { beastActions(game, beast.id, text) }
        AppScreen(beast.title, onBack = { opened = null }) {
            AppPortrait(beast.title, rememberSprite(beast.picture))
            AppText(beast.caption, dim = true)
            actions.forEach { ActionRow(it, play) }
        }
        return
    }
    if (deeper != null) {
        val title = if (deeper == Deeper.Tools) text.quest.workTools else text.quest.customSplit
        AppScreen(title, onBack = { deeper = null }) {
            if (deeper == Deeper.Tools) WorkTools(game, play) else Shares(game, play)
        }
        return
    }
    val rows =
        if (tab == BEASTS) {
            AppRows(beasts.size, { beasts[it].id }) {
                val row = beasts[it]
                AppChoice(row.title, row.caption, rememberSprite(row.picture)) { opened = row.id }
            }
        } else {
            null
        }
    AppScreen(
        words.village,
        header = { AppSegmented(words.village, words.villageTabs, tab) { tab = it } },
        nav = nav,
        rows = rows,
        list = beastList,
    ) {
        when (tab) {
            JOBS -> Jobs(game, play) { deeper = Deeper.Tools }
            BEASTS -> AppText(if (beasts.isEmpty()) words.noBeasts else workLine(game, text), dim = true)
            FACILITIES -> Facilities(game, play)
            else -> Gold(game, play) { deeper = Deeper.Shares }
        }
    }
}

private enum class Deeper { Tools, Shares }

@Composable
private fun WorkTools(
    game: GameView,
    play: (GameCommand) -> Unit,
) {
    val text = LocalStrings.current
    val words = text.quest
    var job by remember { mutableIntStateOf(0) }
    val terms = game.assets.names(text.locale.language).terms
    val jobs = game.content.economy.jobs.list
    AppText(words.workToolsNote, dim = true)
    AppMenuPicker(words.job, job, jobs.indices.toList(), { terms[jobs[it].name] ?: jobs[it].name }) { job = it }
    val actions = remember(game, text, job) { toolActions(game, job, text) }
    AppGroup(style = GroupStyle.List) { actions.forEach { ActionRow(it, play) } }
}

@Composable
private fun Shares(
    game: GameView,
    play: (GameCommand) -> Unit,
) {
    val text = LocalStrings.current
    val words = text.quest
    val picks = remember(game, text) { sharePicks(game, text) }
    AppText(words.splitNote, dim = true)
    AppGroup(style = GroupStyle.List) { picks.forEach { PickRow(it, play) } }
    val used = picks.sumOf { it.options[it.selected].removeSuffix("%").toInt() }
    AppText(words.leftOver((100 - used).coerceAtLeast(0)), dim = true)
}

@Composable
private fun Jobs(
    game: GameView,
    play: (GameCommand) -> Unit,
    openTools: () -> Unit,
) {
    val text = LocalStrings.current
    AppText(remember(game, text) { situationText(game, text) })
    AppText(remember(game, text) { workLine(game, text) }, dim = true)
    val picks = remember(game, text) { jobPicks(game, text) }
    AppGroup(style = GroupStyle.List) { picks.forEach { PickRow(it, play) } }
    AppText(text.quest.autoPlacement, dim = true)
    val words = text.quest
    AppNavRow(words.workTools.take(1), words.workTools, words.workToolsNote, onClick = openTools)
}

@Composable
private fun Facilities(
    game: GameView,
    play: (GameCommand) -> Unit,
) {
    val text = LocalStrings.current
    val actions = remember(game, text) { facilityActions(game, text) }
    AppGroup(style = GroupStyle.List) { actions.forEach { ActionRow(it, play) } }
}

@Composable
private fun Gold(
    game: GameView,
    play: (GameCommand) -> Unit,
    openShares: () -> Unit,
) {
    val text = LocalStrings.current
    val words = text.game
    AppText(words.gold(amountText(game.state.gold, text.locale)))
    AppText(words.autoNote, dim = true)
    AppGroup(words.split) {
        AppSegmented(words.split, words.styles, splitSelected(game)) {
            if (it != splitSelected(game)) play(splitCommand(game, SpendStyle.entries[it]))
        }
        remember(game, text) { shareLines(game, text) }.forEach { (name, purse) -> AppValueRow(name, purse) }
        val reserve = remember(game, text) { reservePick(game, text) }
        PickRow(reserve, play)
        val custom = text.quest.customSplit
        AppNavRow(custom.take(1), custom, text.quest.splitNote, onClick = openShares)
    }
    val training = remember(game, text) { trainingAction(game, text) }
    val invest = remember(game, text) { investActions(game, text) }
    AppGroup(style = GroupStyle.List) {
        ActionRow(training, play)
        invest.forEach { ActionRow(it, play) }
    }
}
