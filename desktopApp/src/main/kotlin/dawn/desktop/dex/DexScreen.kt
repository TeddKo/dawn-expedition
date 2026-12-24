package dawn.desktop.dex

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dawn.desktop.game.GameView
import dawn.desktop.game.rememberSprite
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppCell
import dawn.desktop.ui.AppCellSpace
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppPortrait
import dawn.desktop.ui.AppRow
import dawn.desktop.ui.AppRows
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppSegmented
import dawn.desktop.ui.AppText

private const val COLUMNS = 4
private const val PAGE = 6
private val CELL_WIDTH = 78.dp

/** 환수, 마물, 보스, 영웅의 그림 도감과 하나의 자세한 화면. */
@Composable
fun DexScreen(
    game: GameView,
    onBack: () -> Unit,
) {
    var kind by remember { mutableStateOf(DexKind.Pets) }
    var opened by remember { mutableStateOf<String?>(null) }
    val text = LocalStrings.current
    val words = text.game
    val list = key(kind) { rememberLazyListState() }
    val detail = opened?.let { remember(game, text, kind, it) { dexDetail(game, kind, it, text) } }
    if (detail != null) {
        AppScreen(detail.title, onBack = { opened = null }) {
            // 영웅의 전직과 보스는 그림이 적고 환수는 세 단계.
            AppRow {
                detail.forms.forEach { AppPortrait(it.name, rememberSprite(it.picture), it.known) }
            }
            if (detail.facts.isNotEmpty()) AppText(detail.facts, dim = true)
            if (detail.story.isNotEmpty()) AppText(detail.story)
            if (detail.skills.isNotEmpty()) {
                AppGroup(words.skillsTitle) { detail.skills.forEach { AppText(it) } }
            }
        }
        return
    }
    val cells = remember(game, text, kind) { dexCells(game, kind, text) }
    val rows =
        AppRows((cells.size + COLUMNS - 1) / COLUMNS, { "$kind/$it" }, PAGE) { row ->
            AppRow {
                repeat(COLUMNS) { column ->
                    val cell = cells.getOrNull(row * COLUMNS + column)
                    if (cell == null) {
                        AppCellSpace(Modifier.width(CELL_WIDTH))
                    } else {
                        val spoken = if (cell.known) "" else words.unknown
                        AppCell(
                            cell.name,
                            rememberSprite(cell.picture),
                            cell.known,
                            spoken,
                            Modifier.width(CELL_WIDTH),
                        ) {
                            if (cell.known) opened = cell.key
                        }
                    }
                }
            }
        }
    AppScreen(
        words.dex,
        onBack = onBack,
        header = { AppSegmented(words.dex, words.dexTabs, kind.ordinal) { kind = DexKind.entries[it] } },
        rows = rows,
        list = list,
    ) {
        AppText(words.collected(cells.count { it.known }, cells.size), dim = true)
    }
}
