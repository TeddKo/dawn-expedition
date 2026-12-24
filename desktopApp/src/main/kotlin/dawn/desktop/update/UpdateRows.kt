package dawn.desktop.update

import androidx.compose.runtime.Composable
import dawn.desktop.text.Strings
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppText

/** 설치 파일을 받는 중이거나 실패한 까닭. */
enum class InstallPhase { Ready, Downloading, Failed, Mismatch, Unmarked }

/** 화면에 알리는 새 버전. */
data class UpdateState(
    val version: String,
    val phase: InstallPhase = InstallPhase.Ready,
)

/** 새 버전의 이름, 설치 단추, 실패한 까닭. 새 버전이 없으면 아무것도 없음. */
@Composable
fun UpdateRows(
    update: UpdateState?,
    text: Strings,
    install: () -> Unit,
) {
    if (update == null) return
    AppText(text.newVersion(update.version))
    val downloading = update.phase == InstallPhase.Downloading
    AppButton(if (downloading) text.downloading else text.installUpdate, install, enabled = !downloading)
    when (update.phase) {
        InstallPhase.Failed -> AppText(text.updateFailed)
        InstallPhase.Mismatch -> AppText(text.updateMismatch)
        InstallPhase.Unmarked -> AppText(text.updateUnmarked)
        InstallPhase.Ready, InstallPhase.Downloading -> AppText(text.installHelp, dim = true)
    }
}
