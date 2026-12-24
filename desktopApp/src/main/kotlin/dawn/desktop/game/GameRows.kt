package dawn.desktop.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dawn.core.game.BuyGear
import dawn.core.game.ChangeJob
import dawn.core.game.ChoosePath
import dawn.core.game.ChooseTrait
import dawn.core.game.Combine
import dawn.core.game.GameCommand
import dawn.core.game.Melt
import dawn.core.game.Release
import dawn.core.game.SellMaterial
import dawn.core.game.Tidy
import dawn.desktop.statusbar.spriteOf
import dawn.desktop.team.PickUi
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppAction
import dawn.desktop.ui.AppIcon
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppTabs

private const val DAY_MILLIS = 24 * 60 * 60_000L

/** 화면이 만든 명령에 누른 때의 시각과 현지 날짜를 넣은 것. */
fun GameCommand.stamped(
    now: Long,
    zoneOffset: Long,
): GameCommand =
    when (this) {
        is ChangeJob -> copy(day = (now + zoneOffset).floorDiv(DAY_MILLIS), now = now)
        is SellMaterial -> copy(now = now)
        is Tidy -> copy(now = now)
        is BuyGear -> copy(now = now)
        else -> this
    }

/**
 * 명령 하나의 줄. 명령마다 따로인 단추라, 같은 자리의 명령이 바뀌면 새 단추로 봄.
 *
 * 분해, 놓아주기, 합성, 알아서 정리는 되돌릴 수 없고 특성과 전직은 바꿀 기회가 한 번뿐이라 한 번 더 눌러야 실행.
 */
@Composable
fun ActionRow(
    action: ActionUi,
    play: (GameCommand) -> Unit,
) = key(action.command.stamped(0, 0)) {
    var armed by remember { mutableStateOf(false) }
    val words = LocalStrings.current.quest
    val warning =
        when (action.command) {
            is Melt, is Release, is Combine, is Tidy -> words.irreversible
            is ChooseTrait, is ChoosePath -> words.confirmChoice
            else -> null
        }
    AppAction(
        action.title,
        if (armed) listOfNotNull(action.detail.ifEmpty { null }, warning).joinToString(" · ") else action.detail,
        if (armed) words.again else action.button,
        action.enabled,
    ) {
        armed = warning != null && !armed
        if (!armed) play(action.command)
    }
}

@Composable
fun PickRow(
    pick: PickUi,
    play: (GameCommand) -> Unit,
) {
    val ids = pick.ids
    key(ids) {
        AppMenuPicker(
            pick.label,
            ids.getOrElse(pick.selected) { "" },
            ids,
            { pick.options.getOrElse(ids.indexOf(it)) { "" } },
            pick.note,
        ) { pick.chosen(it)?.let(play) }
    }
}

/** 처음 그릴 때 읽는 동작 그림. */
@Composable
fun rememberSprite(name: String) = remember(name) { spriteOf(name) }

/** 사용량과 게임 화면을 오가는 아래 줄. 모험과 도감은 원정 화면 안에 둠. */
@Composable
fun GameNav(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val text = LocalStrings.current.game
    AppTabs(
        text.screens,
        listOf(text.usage, LocalStrings.current.quest.expedition, text.team, text.bag, text.village),
        listOf(AppIcon.Usage, AppIcon.Quest, AppIcon.Team, AppIcon.Bag, AppIcon.Village),
        selected,
        onSelect,
    )
}
