package dawn.desktop.usage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dawn.desktop.text.LocalStrings
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppGroup
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppValueRow

/**
 * Claude 한도 연결의 상태와 연결, 해제.
 *
 * 연결하기 전에는 바꾸는 내용을 알리고 동의를 받음. 해제하지 못하면 이유와 직접 고치는 방법을 표시.
 */
@Composable
internal fun ClaudeLinkGroup(
    link: LinkStatus,
    actions: UsageActions,
    age: String? = null,
) {
    var asking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var unlinked by remember { mutableStateOf(UnlinkResult.Done) }
    val connect = { failed = !actions.connectClaude() }
    val disconnect = { unlinked = actions.disconnectClaude() }
    val text = LocalStrings.current
    AppGroup(text.claudeLimit) {
        AppValueRow(text.statusLine, text.link(link))
        age?.let { AppValueRow(text.lastLimit, it) }
        if (link == LinkStatus.Connected) AppText(text.claudeRefreshHelp, dim = true)
        when (link) {
            LinkStatus.Connected -> {
                AppButton(text.disconnectClaude, disconnect)
            }

            LinkStatus.Unreadable -> {
                AppText(text.claudeUnreadable, dim = true)
            }

            LinkStatus.Broken -> {
                AppText(text.brokenScript, dim = true)
                AppButton(text.reconnect, connect)
                AppButton(text.removeLink, disconnect)
            }

            LinkStatus.NotConnected -> {
                if (!asking) {
                    AppButton(text.connectClaude, { asking = true })
                } else {
                    text.consent.forEach { AppText(it) }
                    AppButton(text.agree, connect)
                    AppButton(text.cancel, {
                        asking = false
                        failed = false
                    })
                }
            }
        }
        if (failed) AppText(text.connectFailed)
        text.unlink(unlinked)?.let { (reason, fix) ->
            AppText(reason)
            AppText(fix, dim = true)
        }
    }
}
