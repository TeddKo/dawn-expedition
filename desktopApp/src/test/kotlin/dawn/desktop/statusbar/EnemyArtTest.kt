package dawn.desktop.statusbar

import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EnemyArtTest {
    private val lands = 0 until 6

    private fun popup(
        activity: Activity,
        stage: Int,
    ) = (0..300).flatMap { shotOf(partyPicture(8, activity, stage = stage), it, 10).foes }.map { it.sprite }.toSet()

    private fun icon(
        activity: Activity,
        stage: Int,
    ) = (0..300)
        .mapNotNull { iconShotOf(partyPicture(2, activity, stage = stage).copy(frame = it), wideStage).foe?.sprite }
        .toSet()

    @Test
    fun `사냥과 맹공의 적은 지금 땅의 마물이다`() =
        lands.forEach { land ->
            val stage = land * 20 + 1
            val own = beastsOf(land).toSet()
            assertEquals(8, own.size)
            listOf(Activity.Hunting, Activity.Onslaught).forEach { activity ->
                val shown = popup(activity, stage) + icon(activity, stage)
                assertTrue(shown.isNotEmpty() && own.containsAll(shown), "$land $activity $shown")
            }
        }

    @Test
    fun `열째 스테이지까지는 중간 보스, 그 뒤는 땅 보스다`() =
        lands.forEach { land ->
            val first = land * 20 + 1
            val mid = popup(Activity.BossFight, land * 20 + 10).single()
            val boss = popup(Activity.BossFight, land * 20 + 20).single()
            assertEquals(mid, popup(Activity.BossFight, first).single())
            assertEquals(boss, popup(Activity.BossFight, land * 20 + 11).single())
            assertTrue(mid.startsWith("mid-") && boss.startsWith("land-"), "$mid $boss")
            assertEquals(setOf(boss), icon(Activity.BossFight, land * 20 + 20))
        }

    @Test
    fun `적마다 고유한 이름과 기술이 있다`() {
        val enemies = lands.flatMap { beastsOf(it) + bossSpriteOf(it * 20 + 10) + bossSpriteOf(it * 20 + 20) }
        assertEquals(60, enemies.toSet().size)
        assertEquals(60, enemies.mapNotNull(::enemyNameOf).toSet().size)
        lands.flatMap { listOf(bossSpriteOf(it * 20 + 10), bossSpriteOf(it * 20 + 20)) }.forEach {
            assertTrue(bossSkillsOf(it).skill != wildSkills.skill, it)
        }
        beastKeys.forEach { assertTrue(skillsOf(it) != wildSkills, it) }
    }

    @Test
    fun `보스 이름은 고른 언어로 나온다`() {
        assertEquals("외눈 늑대 가르무", KoStrings.bossName(0, mid = true))
        assertEquals("Garm the One-Eyed Wolf", EnStrings.bossName(0, mid = true))
        assertEquals("隻眼の狼ガルム", JaStrings.bossName(0, mid = true))
        listOf(KoStrings, EnStrings, JaStrings).forEach { text ->
            val names = lands.flatMap { listOf(text.bossName(it, mid = true), text.bossName(it, mid = false)) }
            assertEquals(12, names.toSet().size)
            assertTrue(names.none { it.isBlank() || '{' in it }, "$names")
        }
    }

    @Test
    fun `모든 적과 포획한 마물의 그림은 4칸이고 캐시는 정한 수를 넘지 않는다`() {
        val keys =
            beastKeys +
                lands.flatMap {
                    listOf("mid", "land").map { kind ->
                        bossSpriteOf(
                            it * 20 +
                                if (kind ==
                                    "mid"
                                ) {
                                    10
                                } else {
                                    20
                                },
                        )
                    }
                }
        keys.forEach {
            val sprite = spriteOf(it)
            assertEquals(SPRITE_SIZE * 4 to SPRITE_SIZE, sprite.width to sprite.height, it)
        }
        assertTrue(cachedSprites <= SPRITE_CACHE, "$cachedSprites")
    }

    @Test
    fun `상태바의 마물 동료는 적 쪽을 본다`() =
        listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight, Activity.Patrol).forEach { activity ->
            val picture = partyPicture(3, activity, extras = listOf("ggulbi"))
            listOf("kkamu-2", "ggulbi").forEach { pet ->
                val cast = picture.copy(second = PartyActor(pet, picture.pet), others = emptyList())
                (0..100).forEach {
                    assertTrue(
                        iconShotOf(cast.copy(frame = it), wideStage).pet.flip,
                        "$pet $activity $it",
                    )
                }
            }
        }

    @Test
    fun `상태바의 보스는 원정대 옆에 얼굴이 남는다`() {
        assertTrue(wideStage.boss - wideStage.bossPet >= 19)
        (0..100).forEach {
            val shot = iconShotOf(partyPicture(8, Activity.BossFight).copy(frame = it), wideStage)
            val boss = checkNotNull(shot.foe)
            assertTrue(boss.big && boss.x >= 36 && boss.x + SPRITE_SIZE <= wideStage.width + 2, "$boss")
        }
    }
}
