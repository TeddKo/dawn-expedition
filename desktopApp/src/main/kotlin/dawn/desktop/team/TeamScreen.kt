package dawn.desktop.team

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dawn.core.game.GameCommand
import dawn.core.game.Gender
import dawn.core.game.NAME_LIMIT
import dawn.core.game.RenameHero
import dawn.core.game.SetAppearance
import dawn.core.game.nameLength
import dawn.core.usage.Tool
import dawn.desktop.AppState
import dawn.desktop.game.ActionRow
import dawn.desktop.game.GameView
import dawn.desktop.game.PickRow
import dawn.desktop.game.amountText
import dawn.desktop.game.rememberSprite
import dawn.desktop.game.spritesOf
import dawn.desktop.guide.cutName
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.LeaderControls
import dawn.desktop.text.LocalStrings
import dawn.desktop.text.text
import dawn.desktop.ui.AppAction
import dawn.desktop.ui.AppChoice
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppNavRow
import dawn.desktop.ui.AppPortrait
import dawn.desktop.ui.AppRow
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppTextField
import dawn.desktop.ui.AppValueRow
import dawn.desktop.ui.GroupStyle
import dawn.desktop.usage.toolName

/** 원정대의 캐릭터 목록과 캐릭터 하나의 자세한 화면. */
@Composable
fun TeamScreen(
    state: AppState,
    game: GameView,
    play: (GameCommand) -> Unit,
    update: ((AppSettings) -> AppSettings) -> Unit,
    nav: @Composable () -> Unit,
) {
    var opened by remember { mutableStateOf<Tool?>(null) }
    var renaming by remember { mutableStateOf(false) }
    val now = state.refreshedAt ?: game.state.collectedAt
    val rows = remember(state, game, now) { memberRows(state, game, now) }
    val row = rows.firstOrNull { it.tool == opened }
    val text = state.settings.text
    if (row == null) {
        AppScreen(text.game.team, nav = nav) {
            val gold = text.game.gold(amountText(game.state.gold, text.locale))
            AppText("${text.game.stage(game.state.stage)} · $gold", dim = true)
            rows.forEach {
                key(it.tool) {
                    AppChoice(it.title, it.caption, rememberSprite(it.picture)) { opened = it.tool }
                }
            }
            val picks = remember(game, text) { companionPicks(game, text) }
            AppGroup(text.game.companions) { picks.forEach { PickRow(it, play) } }
            val tools =
                remember(state.detected, state.settings.disabledTools) {
                    state.tools - state.settings.disabledTools
                }
            AppGroup(text.characterGroup, style = GroupStyle.List) { LeaderControls(state.settings, tools, update) }
        }
    } else if (renaming) {
        AppScreen(text.quest.rename, onBack = { renaming = false }) {
            Rename(row.title) {
                play(RenameHero(row.tool, it))
                renaming = false
            }
        }
    } else {
        AppScreen(row.title, onBack = { opened = null }) {
            HeroDetail(state, game, row, play)
            AppNavRow(text.quest.rename.take(1), text.quest.rename, row.title) { renaming = true }
        }
    }
}

/** 만들 때와 같은 길이까지만 받는 새 이름. */
@Composable
private fun Rename(
    current: String,
    apply: (String) -> Unit,
) {
    val words = LocalStrings.current.quest
    val field = rememberTextFieldState(current)
    AppTextField(field, words.newName)
    val name = cutName(field.text.toString())
    AppText(words.nameCount(nameLength(field.text.toString().trim()), NAME_LIMIT), dim = true)
    AppAction(words.apply, name, words.apply, name.isNotEmpty() && name != current) { apply(name) }
}

@Composable
private fun HeroDetail(
    state: AppState,
    game: GameView,
    row: MemberRow,
    play: (GameCommand) -> Unit,
) {
    val tool = row.tool
    val text = state.settings.text
    val words = text.game
    val hero = game.state.heroes.getValue(tool)
    val pet = remember(game, text) { mainPetOf(game, tool, text) }
    AppRow {
        AppPortrait(row.title, rememberSprite(row.picture))
        pet?.let { AppPortrait(it.name, rememberSprite(it.picture)) }
    }
    AppText("${toolName(tool, state.settings)} · ${row.caption}", dim = true)
    pet?.let { AppText("${words.mainPet}: ${it.name} · ${it.caption}") }
    AppText(remember(game, text) { eggLine(game, tool, text) }, dim = true)

    val nature = remember(game, text) { natureActions(game, tool, text) }
    if (nature.isNotEmpty()) AppGroup(words.nature) { nature.forEach { ActionRow(it, play) } }

    AppGroup(words.look) {
        AppSegmented(words.gender, text.genders, hero.gender.ordinal) {
            if (it != hero.gender.ordinal) play(SetAppearance(tool, Gender.entries[it], hero.look))
        }
        AppSegmented(words.look, listOf(text.lookName(1), text.lookName(2)), hero.look) {
            if (it != hero.look) play(SetAppearance(tool, hero.gender, it))
        }
    }

    val job = remember(game, text) { jobPick(game, tool, text) }
    val paths = remember(game, text) { pathActions(game, tool, text) }
    val chosen = remember(game, text) { chosenPath(game, tool, text) }
    AppGroup(words.job) {
        PickRow(job, play)
        chosen?.let { AppText("${words.path}: $it") }
        if (paths.isNotEmpty()) AppText("${words.path} · ${text.quest.onceNote}", dim = true)
        paths.forEach { ActionRow(it, play) }
    }

    val traits = remember(game, text) { traitSlots(game, tool, text) }
    AppGroup(words.trait, style = GroupStyle.List) {
        AppText(text.quest.onceNote, dim = true)
        traits.forEach { slot ->
            if (slot.chosen.isNotEmpty()) AppValueRow(slot.title, slot.chosen)
            if (slot.chosen.isNotEmpty()) AppText(slot.detail, dim = true)
            if (slot.chosen.isEmpty()) AppText(slot.title, dim = true)
            slot.actions.forEach { ActionRow(it, play) }
        }
    }

    val slots = remember(game, text) { slotRows(game, tool, text) }
    AppGroup(words.gear, style = GroupStyle.List) {
        if (slots.all { it.enhance == null }) AppText(words.noGear, dim = true)
        slots.forEach { slot -> slot.enhance?.let { ActionRow(it, play) } }
    }

    val runes = remember(game, text) { runeActions(game, tool, text) }
    AppGroup(words.runesTitle) {
        if (runes.isEmpty()) AppText(words.noRunes, dim = true)
        runes.forEach { ActionRow(it, play) }
    }

    val skills = remember(game, text) { skillLines(game, tool, text) }
    val training = remember(game, text) { skillAction(game, tool, text) }
    AppGroup(words.skills) {
        skills.forEach { AppText(it) }
        ActionRow(training, play)
    }
}
