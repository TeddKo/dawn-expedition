package dawn.desktop.popup

import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.FakeSystemServices
import dawn.desktop.decode
import dawn.desktop.renderPng
import dawn.desktop.settings.AppSettings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PopupContentTest {
    private val empty =
        AppState(
            AppSettings(),
            usage = null,
            hero = ActorStatus(null, halo = false),
            pet = ActorStatus(null, halo = false),
            activity = ActivityState(Activity.Resting, 0),
        )

    private fun popup(
        start: PopupScreen = PopupScreen.Usage,
        block: ControlScene.() -> Unit,
    ) = ControlScene(IntSize(360, 900)) {
        AppTheme(dark = false) {
            val actions = UsageActions({}, {}, {}, { true }, { UnlinkResult.Done })
            PopupContent(empty, { 0 }, actions, FakeSystemServices(), start)
        }
    }.use(block)

    @Test
    fun `사용량에서 Customize와 계정으로 갔다가 돌아오고 다시 열면 사용량이다`() =
        repeat(2) {
            popup {
                assertNotNull(find("먼저 볼 것"))
                click("전체")
                click("Customize")
                assertNotNull(find("메인 AI 도구"))
                click("완료")
                assertNotNull(find("Customize"), "전체로 돌아옴")
                click("더 보기")
                choose("계정")
                click("Codex")
                assertNotNull(find("Codex 사용"))
                click("뒤로")
                assertNotNull(find("Claude"))
                click("뒤로")
                assertNotNull(find("먼저 볼 것"))
            }
        }

    @Test
    fun `톱니바퀴 메뉴와 시작 화면으로 설정을 연다`() {
        popup {
            click("더 보기")
            choose("설정")
            assertNotNull(find("처음 열 탭"))
            click("뒤로")
            assertNotNull(find("먼저 볼 것"))
        }
        popup(PopupScreen.Settings) { assertNotNull(find("처음 열 탭")) }
    }

    @Test
    fun `두 스타일과 밝기에서 글자와 배경이 구분된다`() {
        listOf(UiStyle.Windows).forEach { style ->
            listOf(false, true).forEach { dark ->
                val png =
                    renderPng(
                        IntSize(360, 600),
                    ) {
                        AppTheme(dark) {
                            PopupContent(
                                empty,
                                { 0 },
                                UsageActions({}, {}, {}, { true }, { UnlinkResult.Done }),
                                FakeSystemServices(),
                            )
                        }
                    }
                val file = File("build/popup/$style-${if (dark) "dark" else "light"}.png")
                file.parentFile.mkdirs()
                file.writeBytes(png)
                val image = decode(png)
                val background = image.getRGB(2, 2)
                val labelRow = (0 until 360).flatMap { x -> (0 until 600).map { y -> image.getRGB(x, y) } }
                assertTrue(labelRow.any { contrast(it, background) > 0.6f }, "$style dark=$dark")
            }
        }
    }

    private fun contrast(
        a: Int,
        b: Int,
    ): Float = kotlin.math.abs(luma(a) - luma(b))

    private fun luma(rgb: Int): Float =
        listOf(16 to 0.299f, 8 to 0.587f, 0 to 0.114f).fold(0f) { sum, (shift, weight) ->
            sum + (rgb ushr shift and 0xFF) / 255f * weight
        }
}
