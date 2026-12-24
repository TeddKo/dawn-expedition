package dawn.desktop.statusbar

import androidx.compose.ui.ImageComposeScene
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.desktop.ui.rgbaBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val well = ActorLook(0.7f, HealthLevel.Healthy, halo = false)
private val exhausted = ActorLook(0f, HealthLevel.Down, halo = false)

private fun icon(
    activity: Activity,
    frame: Int,
    look: ActorLook = well,
    rest: LimitWindow = LimitWindow.Session,
) = StatusBarPicture(activity, frame, 70, false, look, look, rest = rest, timeLeft = "1:00")

private class Case(
    val activity: Activity,
    val look: ActorLook,
    val rest: LimitWindow,
)

/** Compose의 그림 구현은 처음 여는 Compose 장면이 등록하므로 먼저 하나를 열고 닫음. */
class IconSceneLogicTest {
    init {
        ImageComposeScene(1, 1) {}.close()
    }

    private val cases =
        Activity.entries.flatMap {
            listOf(
                Case(it, well, LimitWindow.Session),
                Case(it, exhausted, LimitWindow.Session),
            )
        } +
            Case(Activity.Retired, well, LimitWindow.Weekly)

    @Test
    fun `어느 상태든 같은 그림이 1초를 넘겨 이어지지 않는다`() =
        cases.forEach { case ->
            listOf(true, false).forEach { wide ->
                val worn = case.look == exhausted && case.activity != Activity.Retired
                val millis = frameMillisOf(case.activity, worn)
                val raster = IconRaster(wide)
                var held = 0L
                (0..96).forEach { frame ->
                    val changed = raster.render(icon(case.activity, frame, case.look, case.rest))
                    held = if (changed) millis else held + millis
                    assertTrue(held <= 1000, "${case.activity} ${case.look.level} wide=$wide frame=$frame")
                }
            }
        }

    @Test
    fun `주기 끝에서 처음으로 끊김 없이 이어진다`() =
        cases.forEach { case ->
            listOf(wideStage, squareStage).forEach { stage ->
                fun at(frame: Int) = iconShotOf(icon(case.activity, frame, case.look, case.rest), stage)
                (0..48).forEach { assertEquals(at(it), at(it + FRAME_CYCLE), "${case.activity} $it") }
            }
        }

    @Test
    fun `전투에서는 효과가 나가고 사냥의 적은 오른쪽에서 와 터진다`() {
        listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight).forEach { activity ->
            val shots = (0 until 96).map { iconShotOf(icon(activity, it), wideStage) }
            assertTrue(shots.any { shot -> shot.fx.any { it.caster == Caster.Hero } }, "$activity")
            assertTrue(shots.any { shot -> shot.fx.any { it.caster == Caster.Pet } }, "$activity")
            assertTrue(shots.any { it.foe?.flash == true }, "$activity")
        }
        val hunt = (0 until 24).map { iconShotOf(icon(Activity.Hunting, it), wideStage).foe }
        assertTrue(checkNotNull(hunt.first()).x > checkNotNull(hunt[9]).x)
        assertTrue(hunt.last() == null)
    }

    @Test
    fun `보스전은 예고한 뒤 가장 큰 기술이 온다`() {
        val fx =
            (0 until 48).flatMap {
                iconShotOf(icon(Activity.BossFight, it), wideStage).fx.map { call ->
                    it to
                        call.fx
                }
            }
        assertTrue(
            fx.first { it.second == bossWarning }.first <
                fx.first { it.second == bossSkillsOf(bossSpriteOf(1)).skill }.first,
        )
    }

    @Test
    fun `쓰러진 캐릭터는 누워서 숨 쉬며 공격하지 않는다`() {
        val shots = (0..3).map { iconShotOf(icon(Activity.Hunting, it, exhausted), wideStage) }
        assertTrue(shots.all { it.fx.isEmpty() && it.foe == null && it.scroll == 0 && it.hero.squash < 1f })
        assertTrue(shots.map { it.hero.squash }.toSet().size > 1)
    }

    @Test
    fun `효과는 숫자 자리에 닿지 않는다`() =
        listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight).forEach { activity ->
            val raster = IconRaster(wide = true)

            fun number(frame: Int): List<Byte> {
                raster.render(icon(activity, frame))
                return rgbaBytes(raster.image).toList().chunked(120 * 4).flatMap { it.drop(68 * 4) }
            }
            val first = number(0)
            (1 until 96).forEach { assertEquals(first, number(it), "$activity $it") }
        }

    @Test
    fun `멈춘 그림의 사냥은 공격이 닿는 순간이다`() =
        assertFalse(iconShotOf(icon(Activity.Hunting, ICON_STILL_FRAME), wideStage).fx.isEmpty())
}
