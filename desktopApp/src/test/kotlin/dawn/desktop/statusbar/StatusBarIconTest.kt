package dawn.desktop.statusbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.assertGolden
import dawn.desktop.decode
import dawn.desktop.renderPng
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val GREEN = 0xFF34B45A.toInt()
private const val ORANGE = 0xFFF08C1E.toInt()
private const val RED = 0xFFE0303A.toInt()
private const val HALO = 0xFF28AAF0.toInt()
private const val BOSS_BORDER = 0xFFD63C42.toInt()
private const val TRACK = 0xFFBEC3CD.toInt()
private const val BAR_EDGE = 0xFF14101E.toInt()
private const val FLAG = 0xFFFFD23C.toInt()

class StatusBarIconTest {
    private val shapes =
        listOf<Triple<String, IntSize, @Composable (StatusBarPicture) -> Unit>>(
            Triple("wide", WideIconSize) { WideStatusBarIcon(it) },
            Triple("square", SquareIconSize) { SquareStatusBarIcon(it) },
        )

    private val healthy = ActorLook(0.7f, HealthLevel.Healthy, halo = false)

    private val levels =
        mapOf(
            HealthLevel.Healthy to 0.7f,
            HealthLevel.Tired to 0.25f,
            HealthLevel.Critical to 0.08f,
            HealthLevel.Down to 0f,
        )

    private fun look(level: HealthLevel) = ActorLook(levels.getValue(level), level, halo = false)

    private fun picture(
        activity: Activity = Activity.Hunting,
        dark: Boolean = false,
        number: Int? = 42,
        hero: ActorLook = healthy,
        pet: ActorLook = healthy,
        frame: Int = 2,
    ) = StatusBarPicture(activity, frame, number, dark, hero, pet, bossHp = 0.5f)

    private fun wide(picture: StatusBarPicture) = decode(renderPng(WideIconSize) { WideStatusBarIcon(picture) })

    private fun BufferedImage.pixels(
        columns: IntRange,
        rows: IntRange = 0 until height,
    ) = rows.flatMap { y -> columns.map { x -> getRGB(x, y) } }

    private fun List<Int>.near(color: Int) =
        count { pixel -> listOf(0, 8, 16, 24).all { abs((pixel ushr it and 0xFF) - (color ushr it and 0xFF)) <= 2 } }

    @Test
    fun `숫자는 네 글자를 넘지 않는다`() {
        assertEquals("42%", percentText(42))
        assertEquals("100%", percentText(100))
        assertEquals("100%", percentText(250))
        assertEquals("0%", percentText(-3))
        assertEquals("", percentText(null))
    }

    @Test
    fun `여덟 활동의 움직임이 모두 다르다`() {
        shapes.forEach { (name, size, icon) ->
            val motions =
                Activity.entries.map { activity ->
                    (0..3).flatMap { frame -> renderPng(size) { icon(picture(activity, frame = frame)) }.toList() }
                }
            assertEquals(8, motions.toSet().size, name)
        }
    }

    @Test
    fun `100퍼센트 숫자가 오른쪽 끝에 닿지 않는다`() {
        val image = wide(picture(number = 100))
        assertTrue(image.pixels(70 until 118).any { it ushr 24 > 0 })
        assertTrue(image.pixels(118 until 120).all { it ushr 24 == 0 })
    }

    @Test
    fun `막대 길이는 남은 기력이다`() {
        fun green(health: Float) =
            wide(picture(hero = healthy.copy(health = health))).pixels(0 until 32, 34..34).near(GREEN)
        assertEquals(28, green(1f))
        assertEquals(14, green(0.5f))
        assertEquals(1, green(0.01f))
        assertEquals(0, green(0f))
    }

    @Test
    fun `막대 색은 기력 단계를 따른다`() {
        val colors =
            HealthLevel.entries.map { level ->
                wide(picture(pet = ActorLook(0.5f, level, halo = false))).getRGB(36, 34)
            }
        assertEquals(listOf(GREEN, ORANGE, RED, RED), colors)
    }

    @Test
    fun `기력을 모르면 막대를 그리지 않는다`() {
        val unknown = ActorLook(null, null, halo = false)
        val bars = wide(picture(hero = unknown, pet = unknown)).pixels(2 until 66, 31..34)
        listOf(GREEN, ORANGE, RED, TRACK, BAR_EDGE).forEach { assertEquals(0, bars.near(it)) }
    }

    @Test
    fun `막대에는 어두운 테두리가 있다`() {
        val image = wide(picture())
        listOf(1 to 33, 30 to 33, 10 to 31, 10 to 35).forEach { (x, y) ->
            assertEquals(1, listOf(image.getRGB(x, y)).near(BAR_EDGE), "$x,$y")
        }
    }

    @Test
    fun `배경이 비어 있지 않고 모서리만 둥글다`() {
        Activity.entries.forEach { activity ->
            shapes.forEach { (name, size, icon) ->
                val image = decode(renderPng(size) { icon(picture(activity)) })
                val width = minOf(size.width, 68)
                val clear =
                    (0 until size.height).sumOf { y ->
                        (0 until width).count { x -> image.getRGB(x, y) ushr 24 != 255 }
                    }
                assertEquals(12, clear, "$name $activity")
            }
        }
    }

    @Test
    fun `활동마다 배경이 다르고 스테이지를 따른다`() {
        fun sky(picture: StatusBarPicture) = wide(picture).pixels(0 until 68, 1..1)
        val places =
            listOf(Activity.BossFight, Activity.Growth, Activity.Hunting, Activity.Upkeep, Activity.Resting)
                .map { sky(picture(it)) }
        assertEquals(5, places.toSet().size)
        assertNotEquals(sky(picture()), sky(picture().copy(stage = 21)))
    }

    @Test
    fun `순찰, 사냥, 맹공에서만 배경이 흐르고 끝에서 이어진다`() {
        assertEquals(
            setOf(Activity.Patrol, Activity.Hunting, Activity.Onslaught),
            Activity.entries
                .filter { activity -> (0..8).any { iconShotOf(picture(activity, frame = it), wideStage).scroll != 0 } }
                .toSet(),
        )
        shapes.forEach { (name, size, icon) ->
            fun at(
                activity: Activity,
                frame: Int,
            ) = renderPng(size) { icon(picture(activity, frame = frame)) }.toList()
            listOf(Activity.Patrol, Activity.Hunting, Activity.Onslaught).forEach {
                assertNotEquals(at(it, 0), at(it, 4), "$name $it")
                assertEquals(at(it, 0), at(it, FRAME_CYCLE), "$name $it")
            }
        }
    }

    @Test
    fun `보스전은 붉은 테두리를 두른다`() {
        assertEquals(1, listOf(wide(picture(Activity.BossFight)).getRGB(0, 18)).near(BOSS_BORDER))
        assertEquals(0, listOf(wide(picture(Activity.Growth)).getRGB(0, 18)).near(BOSS_BORDER))
    }

    @Test
    fun `밝은 막대에서도 윤곽선을 그린다`() {
        assertTrue(wide(picture(dark = false)).pixels(0 until 68, 0 until 31).near(0xFFEEF0F6.toInt()) > 40)
    }

    @Test
    fun `지친 표정과 쓰러진 자세는 해당 캐릭터에만 적용한다`() {
        val normal = wide(picture())
        listOf(HealthLevel.Tired, HealthLevel.Down).forEach { level ->
            val changed = wide(picture(pet = look(level)))
            assertEquals(normal.pixels(0 until 16, 0 until 32), changed.pixels(0 until 16, 0 until 32), "$level")
            assertNotEquals(normal.pixels(17 until 68, 0 until 32), changed.pixels(17 until 68, 0 until 32), "$level")
        }
    }

    @Test
    fun `빛무리는 하늘색 윤곽이고 표정과 함께 보인다`() {
        listOf(false, true).forEach { dark ->
            fun pet(look: ActorLook) = wide(picture(dark = dark, pet = look)).pixels(33 until 69, 0 until 33)
            assertEquals(0, pet(healthy).near(HALO))
            val halo = pet(healthy.copy(halo = true))
            val tired = pet(look(HealthLevel.Tired).copy(halo = true))
            assertTrue(halo.near(HALO) > 20)
            assertTrue(tired.near(HALO) > 20)
            assertNotEquals(halo, tired)
        }
    }

    @Test
    fun `위험한 숫자는 붉게 그린다`() {
        fun red(picture: StatusBarPicture) = wide(picture).pixels(70 until 118).near(0xFFC8232D.toInt())
        assertEquals(0, red(picture()))
        assertTrue(red(picture(pet = look(HealthLevel.Critical))) > 0)
        assertEquals(0, red(picture(pet = look(HealthLevel.Critical)).copy(numberLevel = HealthLevel.Healthy)))
    }

    @Test
    fun `Windows 그림도 환수의 기력 막대를 그린다`() {
        val image = decode(renderPng(SquareIconSize) { SquareStatusBarIcon(picture(pet = look(HealthLevel.Tired))) })
        assertEquals(7, image.pixels(0 until 32, 30..30).near(ORANGE))
    }

    private fun retired(window: LimitWindow) =
        picture(Activity.Retired, number = null, hero = look(HealthLevel.Down), pet = look(HealthLevel.Down))
            .copy(numberLevel = null, rest = window, timeLeft = if (window == LimitWindow.Weekly) "3D" else "23:59")

    @Test
    fun `리타이어 그림은 기력과 상관없이 숨 쉬듯 움직이고 창마다 다르다`() {
        shapes.forEach { (name, size, icon) ->
            fun at(picture: StatusBarPicture) = renderPng(size) { icon(picture) }.toList()
            val session = retired(LimitWindow.Session)
            assertNotEquals(at(session), at(session.copy(frame = 1)), name)
            assertEquals(at(session), at(session.copy(hero = healthy, pet = healthy)), name)
            assertNotEquals(at(session), at(retired(LimitWindow.Weekly)), name)
        }
    }

    @Test
    fun `남은 시간은 그림 안에 들어가고 쌍점과 날짜 글자를 쓴다`() {
        listOf("23:59", "0:00", "7D").forEach { text ->
            val image = wide(retired(LimitWindow.Session).copy(timeLeft = text))
            assertTrue(image.pixels(69 until 120).any { it ushr 24 > 0 }, text)
        }
    }

    @Test
    fun `임시 원정대장은 장면 오른쪽 위에 노란 깃발을 단다`() {
        shapes.forEach { (name, size, icon) ->
            val right = minOf(size.width, 68)

            fun flag(acting: Boolean) =
                decode(renderPng(size) { icon(picture().copy(acting = acting)) })
                    .pixels(right - 8 until right, 0 until 10)
                    .near(FLAG)
            assertEquals(0, flag(false), name)
            assertEquals(18, flag(true), name)
        }
    }

    @Test
    fun `도구마다 모습이 다르다`() {
        shapes.forEach { (name, size, icon) ->
            assertNotEquals(
                renderPng(size) { icon(picture()) }.toList(),
                renderPng(size) { icon(picture().copy(tool = Tool.Codex)) }.toList(),
                name,
            )
        }
    }

    @Test
    fun `화면 번쩍임은 효과와 함께 캐릭터 위에 덮지 않는다`() {
        val png =
            renderPng(WideIconSize) { Canvas(Modifier.fillMaxSize()) { drawFx(FxShot(flash = true), FxTone.Flame) } }
        val image = decode(png)
        assertTrue(image.pixels(0 until image.width).all { it ushr 24 == 0 })
    }

    @Test
    fun `기준 그림과 같다`() {
        val pictures =
            (Activity.entries - Activity.Retired).map { it.name to picture(it, number = 70) } +
                levels.map { (level, health) ->
                    "level${level.name}" to
                        picture(number = (health * 100).roundToInt(), hero = look(level), pet = look(level))
                } +
                listOf(
                    LimitWindow.Session,
                    LimitWindow.Weekly,
                ).map { "Retired-${it.name.lowercase()}" to retired(it) } +
                ("Acting" to picture(number = 70).copy(tool = Tool.Codex, acting = true)) +
                (
                    "halo" to
                        picture(
                            number = 25,
                            hero = healthy.copy(halo = true),
                            pet = look(HealthLevel.Tired).copy(halo = true),
                        )
                )
        shapes.forEach { (shape, size, icon) ->
            pictures.forEach { (name, picture) ->
                listOf(false, true).forEach { dark ->
                    val id = "$shape-$name-${if (dark) "dark" else "light"}"
                    assertGolden(id, renderPng(size) { icon(picture.copy(dark = dark)) })
                }
            }
        }
    }
}
