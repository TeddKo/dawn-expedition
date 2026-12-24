package dawn.desktop.bag

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dawn.core.game.BuyBack
import dawn.core.game.Combine
import dawn.core.game.GameCommand
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.Tidy
import dawn.desktop.game.ActionRow
import dawn.desktop.game.ActionUi
import dawn.desktop.game.GameView
import dawn.desktop.game.action
import dawn.desktop.game.amountText
import dawn.desktop.quest.IconArt
import dawn.desktop.statusbar.iconOf
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppChoice
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppNavRow
import dawn.desktop.ui.AppRows
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppText
import dawn.desktop.ui.GroupStyle

/** 가방의 장비 목록, 물품 목록, 장비 하나의 자세한 화면. */
@Composable
fun BagScreen(
    game: GameView,
    play: (GameCommand) -> Unit,
    nav: @Composable () -> Unit,
) {
    var opened by remember { mutableStateOf<Int?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    val text = LocalStrings.current
    val words = text.game
    val gear = opened?.let { game.state.bag[it] }
    val gearList = rememberLazyListState()
    val itemList = rememberLazyListState()
    var shopping by remember { mutableStateOf(false) }
    var picking by remember(opened) { mutableStateOf(false) }
    if (shopping) {
        Shop(game, play) { shopping = false }
        return
    }
    val sold = opened?.let { id -> game.state.sold.firstOrNull { it.gear.id == id } }
    if (gear == null && sold != null) {
        // 팔고 나면 바로 되살 수 있게 그 자리에 머묾.
        AppScreen(text.quest.soldTitle, onBack = { opened = null }) {
            AppText(gearTitle(sold.gear, text))
            AppText(text.quest.buyBackNote, dim = true)
            val back = soldActions(game, text).first { (it.command as BuyBack).id == sold.gear.id }
            ActionRow(back, play)
        }
        return
    }
    if (gear != null && picking) {
        CombinePick(game, gear, play) { picking = false }
        return
    }
    if (gear != null) {
        val actions = remember(game, text, gear.id) { gearActions(game, gear.id, text, game.state.collectedAt) }
        AppScreen(gearTitle(gear, text), onBack = { opened = null }) {
            val caption = remember(game, text, gear.id) { gearCaption(game, gear, text) }
            if (caption.isNotEmpty()) AppText(caption, dim = true)
            actions.forEach { ActionRow(it, play) }
            val choosable = combineCandidates(game, gear).size >= combineCount(game)
            if (choosable && actions.any { it.command is Combine }) {
                val words = text.game
                AppNavRow(words.pickCombine.take(1), words.pickCombine, words.pickCombineNote) { picking = true }
            }
        }
        return
    }
    val open = remember { { id: Int -> opened = id } }
    val rows: AppRows
    if (tab == 0) {
        val list = remember(game, text) { gearRows(game, text) }
        val sold = remember(game, text) { soldActions(game, text) }
        rows =
            AppRows(list.size + sold.size, { if (it < list.size) list[it].id else "sold/${it - list.size}" }) {
                if (it < list.size) {
                    val row = list[it]
                    GearLine(row, open)
                } else {
                    ActionRow(sold[it - list.size], play)
                }
            }
    } else {
        val entries = remember(game, text) { itemEntries(game, text) }
        rows =
            AppRows(entries.size, { it }) {
                when (val entry = entries[it]) {
                    is ActionUi -> ActionRow(entry, play)
                    else -> AppText(entry.toString())
                }
            }
    }
    AppScreen(
        words.bag,
        header = { AppSegmented(words.bag, words.bagTabs, tab) { tab = it } },
        nav = nav,
        rows = rows,
        list = if (tab == 0) gearList else itemList,
    ) {
        val gold = words.gold(amountText(game.state.gold, text.locale))
        AppText("$gold · ${words.stonesHeld(game.state.stones)} · ${words.shards(game.state.shards)}", dim = true)
        if (tab == 0) {
            val tidy = remember(game, text) { game.action(words.tidy, words.tidy, Tidy(0), words, words.tidyHint) }
            ActionRow(tidy, play)
            val shop = remember { iconOf(IconArt("item:shop")) }
            AppNavRow("", text.quest.shop, text.quest.shopNote, shop) { shopping = true }
            val spare =
                game.state.bag.size -
                    game.state.heroes.values
                        .sumOf { it.gear.size }
            AppText(if (game.state.bag.isEmpty()) words.emptyBag else words.bagCount(spare), dim = true)
        }
    }
}

/** [gear]와 합칠 장비를 직접 고르는 화면. */
@Composable
private fun CombinePick(
    game: GameView,
    gear: Gear,
    play: (GameCommand) -> Unit,
    onBack: () -> Unit,
) {
    val text = LocalStrings.current
    var picked by remember(gear.id) { mutableStateOf(listOf<Int>()) }
    val candidates = remember(game, gear.id) { combineCandidates(game, gear) }
    val chosen = picked.filter { id -> candidates.any { it.id == id } }
    val need = combineCount(game) - 1
    AppScreen(text.game.pickCombine, onBack = onBack) {
        AppText(numberedTitle(gear, text))
        if (chosen.size < need) {
            AppText(text.game.pickMore(need - chosen.size), dim = true)
        } else {
            ActionRow(combineAction(game, listOf(gear.id) + chosen, text), play)
        }
        candidates.forEach { other ->
            key(other.id) {
                AppChoice(numberedTitle(other, text), selected = other.id in chosen) {
                    picked =
                        if (other.id in chosen) {
                            chosen - other.id
                        } else if (chosen.size < need) {
                            chosen + other.id
                        } else {
                            chosen
                        }
                }
            }
        }
    }
}

/** 바뀌지 않은 장비의 줄은 다시 실행하지 않도록 따로 둔 함수. */
@Composable
private fun GearLine(
    row: GearRow,
    open: (Int) -> Unit,
) = AppNavRow("", row.title, row.caption, remember(row.icon) { iconOf(row.icon) }) { open(row.id) }

/** 물품 화면의 제목(글)과 줄(명령). */
private fun itemEntries(
    game: GameView,
    text: dawn.desktop.text.Strings,
): List<Any> {
    val words = text.game
    return buildList {
        add(words.consumablesTitle)
        addAll(consumableActions(game, text))
        add(words.materialsTitle)
        addAll(materialActions(game, text))
        add("${words.skillBooks} · ${words.owned(game.state.books.toInt())}")
        add(words.accessoriesTitle)
        addAll(accessoryActions(game, text))
    }
}

private val tokenGrades = listOf(Grade.Epic, Grade.Legendary)

/** 가끔 쓰는 사고 만드는 일. 소환, 상점, 증표, 정제. */
@Composable
private fun Shop(
    game: GameView,
    play: (GameCommand) -> Unit,
    onBack: () -> Unit,
) {
    val text = LocalStrings.current
    val words = text.quest
    AppScreen(words.shop, onBack = onBack) {
        val gold = text.game.gold(amountText(game.state.gold, text.locale))
        AppText(
            "$gold · ${text.game.stonesHeld(game.state.stones)} · ${text.game.shards(game.state.shards)}",
            dim = true,
        )
        AppGroup(style = GroupStyle.List) {
            ActionRow(remember(game, text) { summonAction(game, text) }, play)
        }
        val offers = remember(game, text) { shopActions(game, text, game.state.collectedAt) }
        AppText(words.shopNote, dim = true)
        AppGroup(style = GroupStyle.List) {
            if (offers.isEmpty()) AppText(words.noOffers, dim = true)
            offers.forEach { ActionRow(it, play) }
        }
        Tokens(game, play)
        val refine = remember(game, text) { refineActions(game, text) }
        AppGroup(words.refine, style = GroupStyle.List) {
            AppText(words.refineNote, dim = true)
            refine.forEach { ActionRow(it, play) }
        }
    }
}

@Composable
private fun Tokens(
    game: GameView,
    play: (GameCommand) -> Unit,
) {
    val text = LocalStrings.current
    val words = text.quest
    var chosen by remember { mutableStateOf("") }
    var grade by remember { mutableIntStateOf(0) }
    val bosses = remember(game, text) { tokenBosses(game, text) }
    AppGroup(words.tokenCraft) {
        val boss = bosses.firstOrNull { it.first == chosen } ?: bosses.firstOrNull()
        if (boss == null) {
            AppText(words.noTokens, dim = true)
        } else {
            val ids = bosses.map { it.first }
            key(ids) {
                AppMenuPicker(
                    words.boss,
                    boss.first,
                    ids,
                    { id -> bosses.firstOrNull { it.first == id }?.second.orEmpty() },
                ) { chosen = it }
            }
            AppSegmented(words.quality, tokenGrades.map { text.game.grade(it) }, grade) { grade = it }
            tokenActions(game, boss.first, tokenGrades[grade], text).forEach { ActionRow(it, play) }
        }
    }
}
