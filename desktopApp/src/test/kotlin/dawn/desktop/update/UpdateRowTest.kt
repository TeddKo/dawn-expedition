package dawn.desktop.update

import androidx.compose.ui.unit.IntSize
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoStrings
import dawn.desktop.text.Strings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UpdateRowTest {
    private fun shows(
        update: UpdateState?,
        text: Strings,
        block: ControlScene.() -> Unit,
    ) = ControlScene(IntSize(360, 400)) { AppTheme(false) { UpdateRows(update, text) {} } }.use(block)

    @Test
    fun `세 언어로 새 버전과 설치 단추를 보여준다`() {
        listOf(KoStrings, EnStrings, JaStrings).forEach { text ->
            shows(UpdateState("1.2.0"), text) {
                assertNotNull(find(text.newVersion("1.2.0")))
                assertNotNull(find(text.installUpdate))
            }
            shows(UpdateState("1.2.0", InstallPhase.Mismatch), text) { assertNotNull(find(text.updateMismatch)) }
            shows(UpdateState("1.2.0", InstallPhase.Failed), text) { assertNotNull(find(text.updateFailed)) }
            shows(null, text) { assertNull(find(text.installUpdate)) }
        }
    }
}
