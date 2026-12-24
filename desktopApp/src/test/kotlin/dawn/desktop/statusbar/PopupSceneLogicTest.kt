package dawn.desktop.statusbar

import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Health
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitId
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.settings.AppSettings
import dawn.desktop.ui.SCENE_STILL_FRAME
import dawn.desktop.ui.SCENE_WIDTH
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val fresh = ActorLook(0.8f, HealthLevel.Healthy, halo = false)

internal fun scenePicture(
    activity: Activity,
    hero: ActorLook = fresh,
    stage: Int = 1,
    rest: LimitWindow = LimitWindow.Session,
) = StatusBarPicture(activity, 0, 80, false, hero, fresh, stage = stage, rest = rest)

class PopupSceneLogicTest {
    private val hours = listOf(10, 18, 23)

    private fun shots(
        activity: Activity,
        hour: Int = 10,
        hero: ActorLook = fresh,
    ) = (0..600).map { shotOf(scenePicture(activity, hero), it, hour) }

    @Test
    fun `모든 활동은 프레임마다 달라지는 것이 있다`() =
        Activity.entries.forEach { activity ->
            hours.forEach { hour -> assertTrue(shots(activity, hour).toSet().size > 1, "$activity $hour") }
        }

    @Test
    fun `캐릭터와 적은 화면 폭을 벗어나지 않는다`() =
        Activity.entries.forEach { activity ->
            hours.forEach { hour ->
                shots(activity, hour).forEach { shot ->
                    val xs = listOf(shot.hero.x, shot.pet.x) + shot.foes.map { it.x }
                    assertTrue(xs.all { it in 0..SCENE_WIDTH }, "$activity $hour $xs")
                }
            }
        }

    @Test
    fun `걸음과 배경 흐름은 끊기지 않고 이어진다`() =
        hours.forEach { hour ->
            listOf(Activity.Patrol, Activity.Resting, Activity.Hunting, Activity.Onslaught).forEach { activity ->
                shots(activity, hour).zipWithNext().forEach { (a, b) ->
                    assertTrue((b.scroll - a.scroll).mod(SCENE_WIDTH) <= 3, "$activity 흐름")
                    if (activity == Activity.Patrol || activity == Activity.Resting) {
                        assertTrue(abs(b.hero.x - a.hero.x) <= 1 && abs(b.pet.x - a.pet.x) <= 1, "$activity 걸음")
                    }
                }
            }
        }

    @Test
    fun `사냥은 원정대장과 환수가 번갈아 치고 적이 쓰러진 뒤 다음 적이 온다`() {
        val shots = shots(Activity.Hunting)
        val casters = shots.filter { it.damages.isNotEmpty() }.flatMap { shot -> shot.fx.map { it.caster } }.toSet()
        assertEquals(Caster.entries.toSet(), casters)
        assertTrue(shots.any { shot -> shot.foes.any { it.flash } })
        assertTrue(shots.any { shot -> shot.foes.any { it.turn > 0f } })
        assertTrue(shots.flatMap { shot -> shot.foes.map { it.sprite } }.toSet().size > 1)
    }

    @Test
    fun `맹공은 적이 둘이고 보스전은 큰 보스 하나다`() {
        assertTrue(shots(Activity.Onslaught).any { it.foes.size == 2 })
        shots(Activity.BossFight).forEach {
            assertEquals(1, it.foes.size)
            assertTrue(it.foes.single().big)
            assertEquals("wide-forest-boss", it.backdrop)
        }
    }

    @Test
    fun `맹공의 타격은 쓰러지지 않은 적을 노린다`() {
        val hits = shots(Activity.Onslaught).filter { it.damages.isNotEmpty() }
        assertTrue(hits.isNotEmpty())
        hits.forEach { shot ->
            val standing = shot.foes.filter { it.turn == 0f }.minByOrNull { it.x } ?: return@forEach
            shot.damages.forEach { assertTrue(it.x >= standing.x, "${shot.foes} $it") }
        }
    }

    @Test
    fun `쓰러진 캐릭터는 땅에 발을 둔 채 눈을 감고 누워 움직이지 않는다`() {
        val down = ActorLook(0f, HealthLevel.Down, halo = false)
        Activity.entries.filter { it != Activity.Retired }.forEach { activity ->
            hours.forEach { hour ->
                val pose = shots(activity, hour, down).map { it.hero }.toSet().single()
                val lying = Pose(40, GROUND + 3, EYES_CLOSED_FRAME, squash = 0.96f, turn = -90f, down = true)
                assertEquals(lying, pose, "$activity $hour")
            }
        }
    }

    @Test
    fun `쓰러진 캐릭터의 머리 옆에만 땀방울이 흘러내린다`() {
        val down = ActorLook(0f, HealthLevel.Down, halo = false)

        fun drops(shot: SceneShot) = shot.dots.filter { it.glow == Glow.Sweat }
        Activity.entries.filter { it != Activity.Retired }.forEach { activity ->
            assertTrue(shots(activity).all { drops(it).isEmpty() }, "$activity")
            val fallen = shots(activity, hero = down).map(::drops)
            assertTrue(fallen.all { it.isNotEmpty() }, "$activity")
            assertTrue(fallen.map { it.first().y }.toSet().size > 1, "$activity")
        }
    }

    @Test
    fun `원정대장과 환수가 모두 쓰러지면 흐름과 적 없이 제자리에서 쉰다`() {
        val down = ActorLook(0f, HealthLevel.Down, halo = false)
        Activity.entries.filter { it != Activity.Retired }.forEach { activity ->
            (0..200).map { shotOf(scenePicture(activity, down).copy(pet = down), it, 10) }.forEach { shot ->
                assertEquals(0, shot.scroll, "$activity")
                assertTrue(shot.foes.isEmpty() && shot.damages.isEmpty(), "$activity")
                if (activity !=
                    Activity.Growth
                ) {
                    assertEquals(listOf(40, 6), listOf(shot.hero.x, shot.pet.x), "$activity")
                }
            }
        }
    }

    @Test
    fun `배경은 시각과 지역과 리타이어한 창을 따른다`() {
        fun backdrop(
            activity: Activity,
            hour: Int = 10,
            stage: Int = 1,
            rest: LimitWindow = LimitWindow.Session,
        ) = shotOf(scenePicture(activity, stage = stage, rest = rest), 0, hour).backdrop
        assertEquals("wide-village-day", backdrop(Activity.Resting, 9))
        assertEquals("wide-village-dusk", backdrop(Activity.Resting, 18))
        assertEquals("wide-village-night", backdrop(Activity.Resting, 2))
        assertEquals("wide-canyon-road", backdrop(Activity.Patrol, stage = 21))
        assertEquals("wide-rest-spring", backdrop(Activity.Retired, rest = LimitWindow.Weekly))
        assertNull(shotOf(scenePicture(Activity.Patrol), 0, 10).front)
        assertEquals("wide-rest-ward-front", shotOf(scenePicture(Activity.Retired), 0, 10).front)
    }

    @Test
    fun `네 번째 타격마다 기술이 나가고 적은 반격하며 원정대는 움찔한다`() {
        val shots = shots(Activity.Hunting)
        val sizes = shots.flatMap { shot -> shot.fx.filter { it.caster != Caster.Foe }.map { it.fx.size } }.toSet()
        assertTrue(1 in sizes && sizes.size > 1, "$sizes")
        assertTrue(shots.any { shot -> shot.fx.any { it.caster == Caster.Foe } && shot.hero.squash < 1f })
    }

    @Test
    fun `다가가지 않는 직업은 제자리에서 공격한다`() =
        shots(Activity.Hunting).forEach { assertTrue(abs(it.hero.x - it.heroBar) <= 5, "${it.hero}") }

    @Test
    fun `보스는 예고한 뒤에 가장 큰 기술을 쓴다`() {
        val fx = shots(Activity.BossFight).map { shot -> shot.fx.map { it.fx } }
        assertTrue(
            fx.indexOfFirst { bossWarning in it } < fx.indexOfFirst { bossSkillsOf(bossSpriteOf(1)).skill in it },
        )
        assertTrue(fx.indexOfFirst { bossWarning in it } >= 0)
    }

    @Test
    fun `멈춘 장면의 사냥은 치는 순간이다`() =
        assertTrue(shotOf(scenePicture(Activity.Hunting), SCENE_STILL_FRAME, 10).damages.isNotEmpty())

    @Test
    fun `설명은 장소와 활동을 함께 말한다`() {
        fun caption(
            activity: Activity,
            actor: ActorStatus = ActorStatus(null, false),
        ) = sceneCaption(
            AppState(
                AppSettings(),
                null,
                actor,
                actor,
                ActivityState(activity, 0),
            ),
            now = 0,
        )
        assertEquals("숲길에서 사냥 중", caption(Activity.Hunting))
        assertEquals("등불 마을에서 쉬는 중", caption(Activity.Resting))
        assertEquals("요양소에서 쉬는 중", caption(Activity.Retired))
        assertEquals("숲 보스 방에서 외눈 늑대 가르무 상대 중", caption(Activity.BossFight))
        val down = ActorStatus(Health(LimitId(Tool.Claude, LimitWindow.Session), 0, HealthLevel.Down, null, 0), false)
        assertEquals("숲길에서 기력이 다해 쉬는 중", caption(Activity.Hunting, down))
    }
}
