package dawn.desktop.statusbar

import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.desktop.ui.SCENE_WIDTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val fresh = ActorLook(0.8f, HealthLevel.Healthy, halo = false)
private val tired = ActorLook(0.2f, HealthLevel.Tired, halo = false)
private val gone = ActorLook(0f, HealthLevel.Down, halo = false)

/** 지어낸 원정대. 앞에서부터 동료 환수, 포획한 마물, 동료 환수, 다른 도구의 원정대원. */
internal val partyExtras =
    listOf("ggulbi", "tori-2", "swordsman-m2a", "priest-f2a", "rogue-m2b", "bard-f2b")

/** 원정대장과 환수를 넣어 [size]명인 그림. */
internal fun partyPicture(
    size: Int,
    activity: Activity,
    stage: Int = 1,
    extras: List<String> = partyExtras,
    hero: ActorLook = fresh,
    others: ActorLook = fresh,
) = StatusBarPicture(
    activity,
    0,
    80,
    false,
    hero,
    fresh,
    stage = stage,
    others = extras.take((size - 2).coerceAtLeast(0)).map { PartyActor(it, others) },
)

class PartySceneTest {
    private val sizes = listOf(2, 3, 4, 6, 8)

    private fun shots(picture: StatusBarPicture) = (0..400).map { shotOf(picture, it, 10) }

    @Test
    fun `모든 캐릭터가 화면 안에 서고 제자리가 겹치지 않는다`() =
        sizes.forEach { size ->
            Activity.entries.forEach { activity ->
                listOf(10, 23).forEach { hour ->
                    (0..200).forEach { frame ->
                        val shot = shotOf(partyPicture(size, activity), frame, hour)
                        val standing = if (activity == Activity.Retired) 2 else size
                        assertEquals(standing, shot.party.size, "$size $activity")
                        assertTrue(
                            shot.party.all { it.x in 0..SCENE_WIDTH - SPRITE_SIZE },
                            "$size $activity ${shot.party}",
                        )
                    }
                }
            }
            val homes = formationOf(size)
            homes.groupBy { it.y }.values.forEach { row ->
                row
                    .map { it.x }
                    .sorted()
                    .zipWithNext()
                    .forEach { (a, b) -> assertTrue(b - a >= 20, "$size $row") }
            }
        }

    @Test
    fun `걷거나 뛰어도 앞줄의 막대는 발밑에 남는다`() =
        listOf(Activity.Patrol, Activity.Growth).forEach { activity ->
            sizes.forEach { size ->
                (0..40).forEach { frame ->
                    val homes = shotOf(partyPicture(size, activity), frame, 10).homes
                    assertEquals(
                        setOf(GROUND, BACK_GROUND)
                            .take(
                                if (size >
                                    2
                                ) {
                                    2
                                } else {
                                    1
                                },
                            ).toSet(),
                        homes.map { it.y }.toSet(),
                    )
                }
            }
        }

    @Test
    fun `사냥에서는 모두가 차례로 치고 기술도 쓴다`() =
        sizes.forEach { size ->
            val levels = List<HealthLevel?>(size) { HealthLevel.Healthy }
            val strikers = (0 until size).flatMap { wave -> (0 until 3).map { strikerOf(levels, 3, wave, it) } }
            assertEquals((0 until size).toSet(), strikers.filterNotNull().toSet(), "$size")
        }

    @Test
    fun `쓰러진 캐릭터는 제자리에 주저앉고 차례를 건너뛴다`() {
        val levels = listOf(HealthLevel.Healthy, HealthLevel.Down, HealthLevel.Healthy)
        val strikers = (0 until 6).flatMap { wave -> (0 until 3).map { strikerOf(levels, 3, wave, it) } }
        assertTrue(1 !in strikers)
        val shots = shots(partyPicture(4, Activity.Hunting, others = gone))
        assertEquals(1, shots.map { it.party[2] }.toSet().size)
    }

    @Test
    fun `시작한 기술은 모두 맞는다`() =
        Activity.entries.forEach { activity ->
            sizes.forEach { size ->
                val shots = (0 until 2640).map { shotOf(partyPicture(size, activity), it, 10) }

                fun same(
                    a: FxCall,
                    b: FxCall,
                ) = a.fx == b.fx && a.caster == b.caster && (a.caster == Caster.Foe || a.from == b.from) &&
                    a.amount == b.amount
                shots.forEachIndexed { t, shot ->
                    shot.fx.forEach { call ->
                        val where = "$activity $size $t $call"
                        if (call.frame > 0 && t >= call.frame) {
                            assertTrue(shots[t - call.frame].fx.any { same(it, call) && it.frame == 0 }, "중간부터 $where")
                        }
                        if (call.frame != 0 || t + fxFrames(call.fx.size) > shots.size) return@forEach
                        (1 until fxFrames(call.fx.size)).forEach { k ->
                            assertTrue(shots[t + k].fx.any { same(it, call) && it.frame == k }, "끊김 $k $where")
                        }
                        if (call.caster != Caster.Foe && !call.fx.supportive) {
                            val landed = shots[t + fxFrames(call.fx.size) / 2]
                            assertTrue(landed.damages.any { it.amount == call.amount.toLong() }, "피해 없음 $where")
                        }
                    }
                }
            }
        }

    @Test
    fun `사냥과 맹공에서는 원정대장을 비롯한 모두가 기술을 쓴다`() =
        listOf(Activity.Hunting, Activity.Onslaught).forEach { activity ->
            sizes.forEach { size ->
                val picture = partyPicture(size, activity)
                val basics = picture.cast.map { skillsOf(it.sprite).basic }.toSet()
                val casters =
                    (0 until 2640)
                        .flatMap { shotOf(picture, it, 10).fx }
                        .filter { it.caster != Caster.Foe && it.fx !in basics }
                assertEquals(size, casters.map { it.from }.toSet().size, "$activity $size")
                assertTrue(casters.any { it.caster == Caster.Hero }, "$activity $size")
            }
        }

    @Test
    fun `요양소에는 침대의 둘만 눕고 나머지는 수로 알린다`() =
        sizes.forEach { size ->
            val shot = shotOf(partyPicture(size, Activity.Retired), 0, 10)
            assertEquals(2, shot.party.size)
            assertEquals(size - 2, shot.unseen)
        }

    @Test
    fun `땀방울은 쓰러진 캐릭터의 머리에 맺힌다`() {
        val picture = partyPicture(8, Activity.Hunting, others = gone)
        val homes = formationOf(8).drop(2)
        val drops = shotOf(picture, 0, 10).dots.filter { it.glow == Glow.Sweat }
        assertEquals(homes.size * 2, drops.size)
        homes.zip(drops.chunked(2)).forEach { (home, pair) ->
            pair.forEach { assertTrue(it.x in home.x + 4..home.x + 14 && it.y >= home.y, "$home $it") }
        }
    }

    @Test
    fun `상태바와 팝업의 보스는 같다`() =
        (0 until 12).forEach { n ->
            val picture = partyPicture(2, Activity.BossFight, stage = n * 20 + 1)
            assertEquals(
                shotOf(picture, 0, 10).foes.single().sprite,
                iconShotOf(picture, wideStage).foe?.sprite,
                "${picture.stage}",
            )
        }

    @Test
    fun `넓은 그림의 두 캐릭터는 잘리지 않는다`() =
        Activity.entries.forEach { activity ->
            (0 until 192).forEach { frame ->
                val shot = iconShotOf(partyPicture(6, activity).copy(frame = frame), wideStage)
                listOf(shot.hero, shot.pet).forEach {
                    assertTrue(it.x >= 0 && it.x + SPRITE_SIZE <= 68, "$activity $frame $it")
                }
            }
        }

    @Test
    fun `한 명만 쓰러져도 초당 여덟 장에서 천천히 숨 쉰다`() =
        listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight).forEach { activity ->
            val picture = partyPicture(2, activity, hero = gone)
            val breaths = (0 until 64).map { iconShotOf(picture.copy(frame = it), wideStage).hero.squash }
            assertEquals(2, breaths.toSet().size, "$activity")
            breaths.chunked(4).forEach { assertEquals(1, it.toSet().size, "$activity $breaths") }
        }

    @Test
    fun `다섯부터는 맹공의 적이 셋이고 보스전은 하나다`() {
        assertEquals(3, shots(partyPicture(6, Activity.Onslaught)).maxOf { it.foes.size })
        assertEquals(2, shots(partyPicture(4, Activity.Onslaught)).maxOf { it.foes.size })
        assertTrue(shots(partyPicture(8, Activity.BossFight)).all { it.foes.size == 1 })
    }

    @Test
    fun `상태바는 대장과 한 명만 세우고 판이 바뀔 때만 둘째를 바꾼다`() =
        listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight, Activity.Upkeep).forEach { activity ->
            val picture = partyPicture(6, activity)
            val frames = waveFramesOf(activity)
            val seen =
                (0 until frames * 5).map { frame ->
                    slotted(picture.copy(frame = frame)).also { assertEquals(2, it.cast.size) }.cast[1].sprite
                }
            seen.chunked(frames).forEach { assertEquals(1, it.toSet().size, "$activity") }
            assertEquals(5, seen.toSet().size, "$activity")
        }

    @Test
    fun `지친 대원보다 위험한 대원이 둘째 자리에 먼저 선다`() {
        val picture =
            partyPicture(2, Activity.Hunting)
                .copy(others = listOf(PartyActor("moru-2", tired), PartyActor("tori-2", gone)))
        assertEquals("tori-2", slotted(picture).cast[1].sprite)
    }

    @Test
    fun `좁은 그림은 환수만 보인다`() {
        val picture = partyPicture(6, Activity.Hunting)
        (0 until 96).forEach {
            val shot = iconShotOf(picture.copy(frame = it), squareStage)
            assertTrue(shot.fx.none { call -> call.caster == Caster.Hero })
            assertEquals(iconShotOf(partyPicture(2, Activity.Hunting).copy(frame = it), squareStage), shot)
        }
    }
}
