package dawn.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dawn.desktop.decode
import dawn.desktop.renderPng
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppComponentsTest {
    private val size = IntSize(240, 48)

    @Test
    fun `스위치를 누르면 반대 값을 알린다`() {
        listOf(UiStyle.Windows).forEach { style ->
            listOf(false, true).forEach { checked ->
                val received = mutableListOf<Boolean>()
                click(Offset(size.width - 20f, 12f)) {
                    AppTheme(dark = false) { AppSwitch("움직임", checked, onCheckedChange = received::add) }
                }
                assertEquals(listOf(!checked), received, "$style")
            }
        }
    }

    @Test
    fun `밝기에 따라 다르게 그린다`() {
        val pictures =
            listOf(UiStyle.Windows).flatMap { style ->
                listOf(false, true).map { dark ->
                    renderPng(size) { AppTheme(dark) { AppSwitch("움직임", true) {} } }.toList()
                }
            }
        assertEquals(2, pictures.toSet().size)
    }

    @Test
    fun `켜짐과 꺼짐을 다르게 그린다`() {
        listOf(UiStyle.Windows).forEach { style ->
            val (on, off) =
                listOf(true, false).map { checked ->
                    renderPng(size) { AppTheme(dark = false) { AppSwitch("움직임", checked) {} } }
                }
            assertFalse(on.contentEquals(off), "$style")
        }
    }

    private fun click(
        at: Offset,
        content: @Composable () -> Unit,
    ) {
        val scene = ImageComposeScene(size.width, size.height, content = content)
        try {
            var time = 0L
            val step = { scene.render(time * 1_000_000).also { time += 50 } }
            step()
            scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = time)
            step()
            scene.sendPointerEvent(PointerEventType.Press, at, timeMillis = time)
            step()
            scene.sendPointerEvent(PointerEventType.Release, at, timeMillis = time)
            repeat(10) { step() }
        } finally {
            scene.close()
        }
    }

    @Test
    fun `버튼은 이름을 갖고 누름과 키보드에 반응한다`() =
        eachStyle { style ->
            var texts = 0
            var icons = 0
            scene(style, {
                AppButton("한도 연결", { texts++ })
                AppIconButton(AppIcon.Settings, "설정", { icons++ })
            }) {
                click("한도 연결")
                click("설정")
                assertEquals(1 to 1, texts to icons, "$style 누름")
                press(Key.Tab)
                press(Key.Enter)
                assertEquals(3, texts + icons, "$style 키보드")
            }
        }

    @Test
    fun `컴포넌트는 터치용 크기가 아니라 마우스로 누르는 크기다`() =
        scene(UiStyle.Windows, {
            AppButton("연결", {})
            AppIconButton(AppIcon.Settings, "설정", {})
            AppReorderRow("알림", true, {}, {}, {})
            AppSwitch("움직임", true) {}
            AppMenuPicker("도구", "Claude", listOf("Claude"), { it }) {}
            AppSegmented("보기", listOf("먼저", "전체"), 0, {})
            AppSlider("기준", 0.5f, {}, 0f..1f)
        }) {
            listOf("연결", "설정", "알림", "움직임", "도구", "보기", "기준").forEach {
                val height = node(it).boundsInWindow.height
                assertTrue(height in 14f..34f, "$it $height")
            }
        }

    @Test
    fun `마우스로 누르면 초점 테두리를 그리지 않고 키보드를 쓰면 그린다`() =
        eachStyle { style ->
            scene(style, { AppButton("연결", {}) }) {
                val before = png()
                click("연결")
                leave()
                assertTrue(before.contentEquals(png()), "$style 누름")
                press(Key.Tab)
                assertFalse(before.contentEquals(png()), "$style 키보드")
            }
        }

    @Test
    fun `키보드 초점이 있는 컴포넌트를 테두리로 알린다`() =
        eachStyle { style ->
            val controls =
                listOf<@Composable () -> Unit>(
                    { AppButton("연결", {}) },
                    { AppTextButton("남음 80%") {} },
                    { AppIconButton(AppIcon.Copy, "복사", {}) },
                    { AppReorderRow("알림", true, {}, {}, {}) },
                    { AppSwitch("움직임", true) {} },
                    { AppSegmented("보기", listOf("먼저", "전체"), 0, {}) },
                    { AppSlider("기준", 0.5f, {}, 0f..1f) },
                    { AppMenuPicker("도구", "Claude", listOf("Claude", "Codex"), { it }) {} },
                    { AppScreen("설정", onBack = {}) {} },
                )
            controls.forEachIndexed { index, control ->
                scene(style, control) {
                    val before = png()
                    press(Key.Tab)
                    assertFalse(before.contentEquals(png()), "$style $index")
                }
            }
        }

    @Test
    fun `글자 버튼은 채우지 않고 이름과 버튼 역할로 누름과 키보드에 반응한다`() =
        eachStyle { style ->
            var count = 0
            scene(style, { AppTextButton("남음 80%") { count++ } }) {
                val button = node("남음 80%")
                assertEquals(Role.Button, button.config[SemanticsProperties.Role], "$style")
                val image = decode(png())
                val box = button.boundsInWindow
                assertEquals(
                    image.getRGB(image.width - 1, image.height - 1),
                    image.getRGB(box.left.toInt() + 1, box.center.y.toInt()),
                    "$style 바탕",
                )
                click("남음 80%")
                press(Key.Tab)
                press(Key.Enter)
                assertEquals(2, count, "$style")
            }
        }

    @Test
    fun `상태 줄은 길어도 두 줄까지이고 전체 글을 읽어 준다`() =
        eachStyle { style ->
            val long = "사냥 중 · " + "가".repeat(100)
            val longer = long + "가".repeat(200)
            scene(style, {
                AppStatusLine("짧음")
                AppStatusLine(long)
                AppStatusLine(longer)
            }) {
                val one = node("짧음").boundsInWindow.height
                val two = node(long).boundsInWindow.height
                assertTrue(two > one * 1.5f && two < one * 2.5f, "$style $one $two")
                assertEquals(two, node(longer).boundsInWindow.height, "$style")
            }
        }

    @Test
    fun `꺼진 버튼은 반응하지 않는다`() =
        eachStyle { style ->
            var count = 0
            scene(style, { AppButton("복사", { count++ }, enabled = false) }) {
                click("복사")
                press(Key.Tab)
                press(Key.Enter)
                assertEquals(0, count, "$style")
            }
        }

    @Test
    fun `순서 줄의 체크박스는 이름을 누르면 반대 값을 알린다`() =
        eachStyle { style ->
            val received = mutableListOf<Boolean>()
            scene(style, { AppReorderRow("알림", false, received::add, {}, {}) }) {
                click("알림")
                assertEquals(listOf(true), received, "$style 누름")
            }
        }

    @Test
    fun `나눔 단추는 누른 항목과 화살표로 고른 항목을 알린다`() =
        eachStyle { style ->
            var selected by mutableStateOf(0)
            scene(style, { AppSegmented("보기", listOf("먼저 볼 것", "전체"), selected, { selected = it }) }) {
                node("보기")
                click("전체")
                assertEquals(1, selected, "$style 누름")
                press(Key.Tab)
                press(Key.DirectionLeft)
                assertEquals(0, selected, "$style 왼쪽")
                press(Key.DirectionRight)
                assertEquals(1, selected, "$style 오른쪽")
            }
        }

    @Test
    fun `밀대는 이름을 갖고 화살표로 한 칸씩 움직인다`() =
        eachStyle { style ->
            var value by mutableStateOf(30f)
            scene(style, { AppSlider("경고 기준", value, { value = it }, 20f..70f, steps = 9) }) {
                node("경고 기준")
                press(Key.Tab)
                press(Key.DirectionRight)
                assertEquals(35f, value, "$style 오른쪽")
                press(Key.DirectionLeft)
                assertEquals(30f, value, "$style 왼쪽")
            }
        }

    @Test
    fun `고르기 단추는 목록을 열어 고른 값을 알린다`() =
        eachStyle { style ->
            var selected by mutableStateOf("Claude")
            scene(style, { AppMenuPicker("도구", selected, listOf("Claude", "Codex"), { it }) { selected = it } }) {
                click("도구")
                click("Codex")
                assertEquals("Codex", selected, "$style 누름")
                assertNull(find("Claude"), "$style 닫힘")
            }
            selected = "Claude"
            scene(style, { AppMenuPicker("도구", selected, listOf("Claude", "Codex"), { it }) { selected = it } }) {
                press(Key.Tab)
                press(Key.Enter)
                assertNotNull(find("Codex"), "$style 키보드로 열기")
            }
        }

    @Test
    fun `고르기 단추는 이름을 왼쪽에 목록 단추를 오른쪽에 한 줄로 보여준다`() =
        eachStyle { style ->
            scene(style, { AppMenuPicker("처음 열 탭", "전체", listOf("전체"), { it }) {} }) {
                val box = node("처음 열 탭").boundsInWindow
                assertTrue(box.right > 340f && box.left > 180f, "$style $box")
                val image = decode(png())
                val background = image.getRGB(image.width - 1, image.height - 1)
                val name = (box.top.toInt() until box.bottom.toInt()).flatMap { y -> (0 until 100).map { it to y } }
                assertTrue(name.any { (x, y) -> image.getRGB(x, y) != background }, "$style 이름")
            }
        }

    @Test
    fun `입력칸은 이름을 갖고 입력한 글을 담는다`() =
        eachStyle { style ->
            val state = TextFieldState()
            scene(style, { AppTextField(state, "계정 이름") }) {
                node("계정 이름")
                press(Key.Tab)
                val input = nodes().first { SemanticsActions.SetText in it.config }
                assertEquals(true, input.config[SemanticsProperties.Focused], "$style 초점")
                input.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("회사"))
                settle()
                assertEquals("회사", state.text.toString(), "$style")
            }
        }

    @Test
    fun `한도 줄의 막대는 설명을 알리고 단계와 표시선을 다르게 그린다`() =
        eachStyle { style ->
            var line by mutableStateOf(line(MeterTone.Good))
            scene(style, { AppLimitRow(line) }) {
                val info = node("Claude 5시간 설명").config[SemanticsProperties.ProgressBarRangeInfo]
                assertEquals(0.4f, info.current, "$style")
                val tones =
                    MeterTone.entries.map {
                        line = line(it)
                        png().toList()
                    }
                assertEquals(3, tones.toSet().size, "$style 단계")
                val plain = png()
                line = line(MeterTone.Critical, mark = 0.7f)
                assertFalse(plain.contentEquals(png()), "$style 표시선")
            }
        }

    @Test
    fun `화면은 제목과 뒤로 단추와 고정된 머리와 아래 줄을 보여준다`() =
        eachStyle { style ->
            var back = 0
            var refresh = 0
            scene(style, {
                AppScreen(
                    "설정",
                    onBack = { back++ },
                    header = { AppText("머리") },
                    leading = { AppTextButton("왼쪽") { refresh++ } },
                    footer = { AppButton("오른쪽", {}) },
                ) { repeat(30) { AppGroup { AppText("카드 안 $it") } } }
            }) {
                node("설정")
                node("머리")
                assertTrue(node("오른쪽").boundsInWindow.bottom > 280f, "$style")
                click("뒤로")
                click("왼쪽")
                assertEquals(1 to 1, back to refresh, "$style")
            }
            scene(style, { AppScreen {} }) { assertNull(find("뒤로"), "$style") }
        }

    @Test
    fun `모든 컴포넌트를 두 밝기로 그린다`() {
        val folder = File("build/controls").apply { mkdirs() }
        listOf(UiStyle.Windows).forEach { style ->
            listOf(false, true).forEach { dark ->
                val name = "${style.name}-${if (dark) "dark" else "light"}".lowercase()
                ControlScene(IntSize(360, 640), content = { AppTheme(dark) { Gallery() } }).use { scene ->
                    File(folder, "$name.png").writeBytes(scene.png())
                    scene.press(Key.Tab)
                    scene.press(Key.Tab)
                    File(folder, "$name-focus.png").writeBytes(scene.png())
                    scene.click("도구")
                    File(folder, "$name-menu.png").writeBytes(scene.png())
                }
            }
        }
        assertEquals(6, folder.listFiles().orEmpty().count { it.name.startsWith("windows") })
    }

    private fun line(
        tone: MeterTone,
        mark: Float? = null,
    ) = LimitLine("5시간", 0.4f, tone, "40%", "2일 5시간", "Claude 5시간 설명", mark)

    @Composable
    private fun Gallery() =
        AppScreen("설정", onBack = {}, footer = { AppMenuButton(AppIcon.Settings, "더 보기", listOf("종료")) {} }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("한도 연결", {})
                AppButton("꺼짐", {}, enabled = false)
                AppIconButton(AppIcon.Settings, "설정 열기", {})
                AppIconButton(AppIcon.Copy, "복사", {})
            }
            AppReorderRow("알림 켬", true, {}, {}, {})
            AppSwitch("움직임", true) {}
            AppSegmented("보기", listOf("먼저 볼 것", "전체"), 0, {})
            AppSlider("경고 기준", 30f, {}, 20f..70f, steps = 9, valueText = "30%")
            AppMenuPicker("도구", "Claude", listOf("Claude", "Codex"), { it }) {}
            AppTextField(TextFieldState("회사"), "계정 이름")
            AppGroup("Claude", "C") {
                AppLimitRow(line(MeterTone.Good, 0.5f))
                AppLimitRow(line(MeterTone.Critical))
                AppValueRow("오늘", "48.2M 토큰")
            }
        }

    private fun eachStyle(block: (UiStyle) -> Unit) = listOf(UiStyle.Windows).forEach(block)

    private fun scene(
        style: UiStyle,
        content: @Composable () -> Unit,
        block: ControlScene.() -> Unit,
    ) = ControlScene(IntSize(360, 320), content = { AppTheme(dark = false) { Column { content() } } }).use(block)
}
