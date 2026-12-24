package dawn.desktop.quest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope
import dawn.core.battle.Blessing
import dawn.core.game.Dungeon
import dawn.core.game.GameCommand
import dawn.core.game.MAX_KEYS
import dawn.core.game.MAX_LABYRINTHS
import dawn.core.game.SetAutoBoss
import dawn.core.game.SetFavoriteDungeon
import dawn.core.statusbar.Activity
import dawn.desktop.AppState
import dawn.desktop.game.ActionRow
import dawn.desktop.game.GameView
import dawn.desktop.statusbar.bannerOf
import dawn.desktop.statusbar.drawPopupScene
import dawn.desktop.statusbar.iconOf
import dawn.desktop.statusbar.pictureOf
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppAction
import dawn.desktop.ui.AppBanner
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppMap
import dawn.desktop.ui.AppNavRow
import dawn.desktop.ui.AppScene
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppSwitch
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppValueRow
import dawn.desktop.ui.GroupStyle
import java.time.Instant
import java.time.ZoneId

/** 원정 탭의 조작. [challenge]의 null은 앞을 막은 지역 보스. */
class QuestActions(
    val play: (GameCommand) -> Unit,
    val challenge: (String?) -> Unit,
    val openDex: () -> Unit,
)

private const val EXPEDITION = 0

/** 원정과 모험, 그 아래의 화면. [section]은 도감을 다녀와도 남음. */
@Composable
fun QuestScreen(
    state: AppState,
    game: GameView,
    now: () -> Long,
    actions: QuestActions,
    section: MutableIntState,
    nav: @Composable () -> Unit,
) {
    var page by remember { mutableStateOf<QuestPage?>(null) }
    val text = LocalStrings.current
    val words = text.quest
    val open: (QuestPage) -> Unit = { if (it == QuestPage.Dex) actions.openDex() else page = it }
    val current = page
    if (current != null) {
        val title =
            remember(game, text, current) {
                when (current) {
                    QuestPage.Rematches -> words.rematches
                    QuestPage.LastFight -> words.lastFight
                    else -> adventureRows(game, text).first { it.page == current }.title
                }
            }
        AppScreen(title, onBack = { page = null }) {
            val art = remember(game, current) { pageBanner(current, game) }
            if (art != null) Banner(game, title, art)
            when (current) {
                QuestPage.Rematches -> Rematches(game, actions)
                QuestPage.LastFight -> LastFight(state, game, now)
                QuestPage.Tower -> Tower(game)
                QuestPage.Dungeons -> Dungeons(game, actions)
                QuestPage.Labyrinth -> Labyrinth(game)
                QuestPage.Throne -> Throne(game)
                QuestPage.Abyss -> Abyss(game)
                QuestPage.Lands -> Lands(game)
                QuestPage.Records -> Records(game)
                QuestPage.Dex -> Unit
            }
        }
        return
    }
    val sections = remember(text) { listOf(words.expedition, words.adventure) }
    AppScreen(
        header = {
            AppSegmented(words.sections, sections, section.intValue) { section.intValue = it }
        },
        nav = nav,
    ) {
        if (section.intValue == EXPEDITION) {
            Expedition(game, actions, open)
        } else {
            val rows = remember(game, text) { adventureRows(game, text) }
            AppGroup(style = GroupStyle.List) {
                rows.forEach {
                    AppNavRow("", it.title, it.caption, remember(it.icon) { iconOf(it.icon) }) { open(it.page) }
                }
            }
        }
    }
}

@Composable
private fun Banner(
    game: GameView,
    place: String,
    art: BannerArt,
) {
    val text = LocalStrings.current
    val label = remember(game, art, place, text) { bannerLabel(game, place, art, text) }
    AppBanner(label, remember(art) { bannerOf(art) })
}

@Composable
private fun Expedition(
    game: GameView,
    actions: QuestActions,
    open: (QuestPage) -> Unit,
) {
    val text = LocalStrings.current
    val words = text.quest
    val map = remember(game) { questMap(game) }
    val difficulty = words.difficulties[map.difficulty]
    val land = words.lands[map.land]
    val beaten = map.cleared.count { it }
    Banner(game, land, remember(game) { expeditionBanner(game) })
    val pictures = remember(game) { mapIcons(game).map(::iconOf) }
    AppMap(words.mapSpoken(difficulty, land, beaten), words.lands, map.cleared, map.land, pictures)
    AppText("$difficulty · ${words.stageOf(land, map.step)}")
    val tickets = words.ticketsOf(game.state.tickets, game.content.economy.tickets.max)
    AppText("${words.stars(beaten)} · $tickets", dim = true)
    val blocker = remember(game) { blockerOf(game) }
    if (blocker != null) AppText(words.blocker(blocker, game.state.march.declined))
    if (showChallenge(game)) {
        AppAction(words.challenge, words.ticketSource, words.challengeNow, canChallenge(game)) {
            actions.challenge(null)
        }
    }
    AppSwitch(words.autoBoss, game.state.autoBoss, words.autoBossNote) { actions.play(SetAutoBoss(it)) }
    val fight = remember(game, text) { lastFight(game, text) }
    AppGroup(style = GroupStyle.List) {
        val rematch = remember(game) { iconOf(rematchIcon(game)) }
        AppNavRow("", words.rematches, words.bosses(game.state.slain.size), rematch) { open(QuestPage.Rematches) }
        val last = remember(game) { iconOf(fightIcon(game)) }
        AppNavRow("", words.lastFight, fight ?: words.noFight, last) { open(QuestPage.LastFight) }
    }
}

@Composable
private fun Rematches(
    game: GameView,
    actions: QuestActions,
) {
    val text = LocalStrings.current
    val words = text.quest
    val rows = remember(game, text) { rematchRows(game, text) }
    AppText(words.rematchNote, dim = true)
    AppText(words.ticketsOf(game.state.tickets, game.content.economy.tickets.max))
    if (rows.isEmpty()) AppText(words.noRematches, dim = true)
    if (rows.isNotEmpty()) {
        AppGroup(style = GroupStyle.List) {
            rows.forEach {
                val picture = remember(it.icon) { iconOf(it.icon) }
                AppAction(it.name, it.detail, words.rematch, it.enabled, picture) { actions.challenge(it.boss) }
            }
        }
    }
}

@Composable
private fun LastFight(
    state: AppState,
    game: GameView,
    now: () -> Long,
) {
    val text = LocalStrings.current
    val words = text.quest
    val fight = remember(game, text) { lastFight(game, text) }
    val reel = game.reel
    if (fight == null) {
        AppText(words.noFight, dim = true)
        return
    }
    if (reel != null) {
        val at = now()
        val activity = if (reel.boss) Activity.BossFight else Activity.Hunting
        val picture =
            pictureOf(state, 0, dark = false, stage = game.stage, now = at).copy(activity = activity, reel = reel)
        val hour = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).hour
        val draw: DrawScope.(Int) -> Unit = remember(picture, hour) { { drawPopupScene(picture, it, hour) } }
        AppScene(fight, !state.settings.stillPicture, draw = draw)
    }
    AppText(fight)
}

@Composable
private fun Tower(game: GameView) {
    val words = LocalStrings.current.quest
    if (towerLocked(game)) {
        AppText(words.towerLocked, dim = true)
        return
    }
    val strip = remember(game) { towerStrip(game) }
    AppMap(
        words.towerStrip(game.state.tower, strip.nextRelic),
        remember(strip) { strip.floors.map { "$it" } },
        strip.cleared,
        strip.current,
        remember(strip) { strip.icons.map { it?.let(::iconOf) } },
    )
    AppText(words.floor(game.state.tower))
    AppText(words.relics(game.state.relics), dim = true)
    AppText(words.towerNote, dim = true)
}

@Composable
private fun Dungeons(
    game: GameView,
    actions: QuestActions,
) {
    val text = LocalStrings.current
    val words = text.quest
    if (dungeonsLocked(game)) {
        AppText(words.dungeonLocked, dim = true)
        return
    }
    AppText(words.keysOf(game.state.keys, MAX_KEYS))
    AppText(words.favourite, dim = true)
    AppSegmented(words.favourite, words.dungeonNames, game.state.favorite.ordinal) {
        if (it != game.state.favorite.ordinal) actions.play(SetFavoriteDungeon(Dungeon.entries[it]))
    }
    val rows = remember(game, text) { dungeonRows(game, text) }
    AppGroup(style = GroupStyle.List) {
        rows.forEach {
            val clear = it.clear
            if (clear == null) AppValueRow(it.title, words.notCleared) else ActionRow(clear, actions.play)
        }
    }
    AppText(words.dungeonNote, dim = true)
}

@Composable
private fun Labyrinth(game: GameView) {
    val words = LocalStrings.current.quest
    if (labyrinthLocked(game)) {
        AppText(words.labyrinthLocked, dim = true)
        return
    }
    AppText(words.chargesOf(game.state.labyrinths, MAX_LABYRINTHS))
    AppText(words.passes(game.state.labyrinthRuns), dim = true)
    AppText(words.labyrinthNote, dim = true)
    AppGroup(words.blessings) { Blessing.entries.forEach { AppText(words.blessing(it)) } }
}

@Composable
private fun Throne(game: GameView) {
    val words = LocalStrings.current.quest
    val stars = questMap(game).cleared.count { it }
    AppText(words.stars(stars))
    AppText(words.gates(game.state.gates), dim = true)
    AppText(words.throneLocked, dim = true)
    AppText(words.throneNote, dim = true)
}

@Composable
private fun Abyss(game: GameView) {
    val words = LocalStrings.current.quest
    AppText(words.depth(game.state.abyss))
    if (game.state.thrones < ABYSS_THRONES) AppText(words.abyssLocked, dim = true)
    AppText(words.abyssNote, dim = true)
}

@Composable
private fun Lands(game: GameView) {
    val text = LocalStrings.current
    val words = text.quest
    val open = remember(game, text) { openLand(game, text) }
    val freed = remember(game, text) { freedLands(game, text) }
    val rumors = remember(game, text) { rumorLines(game, text) }
    val legends = remember(game, text) { legendLines(game, text) }
    if (open != null) {
        AppText(open.name)
        AppText(words.landStep(open.step, game.content.economy.stages.region), dim = true)
        open.story.forEach { AppText(it) }
    }
    AppText(if (game.state.world == null) words.landsLocked else words.landsNote, dim = true)
    if (freed.isNotEmpty()) {
        AppGroup(words.titles) { freed.forEach { AppText(words.landTitle(it)) } }
    }
    if (rumors.isNotEmpty()) {
        AppGroup(words.rumors) { rumors.forEach { AppText(it) } }
    }
    if (legends.isNotEmpty()) {
        AppGroup(words.legends) { legends.forEach { AppText(it) } }
    }
}

@Composable
private fun Records(game: GameView) {
    val text = LocalStrings.current
    val words = text.quest
    val rows = remember(game, text) { achievementRows(game, text) }
    val titles = remember(game, text) { titleRows(game, text) }
    AppGroup(words.titles) {
        if (titles.isEmpty()) AppText(words.noTitles, dim = true) else AppText(titles.joinToString(" · "))
    }
    AppGroup(words.achievements) {
        rows.forEach { AppValueRow(it.name, if (it.done) "✓ ${words.achieved}" else it.goal) }
    }
}
