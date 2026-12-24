package dawn.desktop.statusbar

import dawn.core.SPRITE_SIZE
import dawn.core.game.Front
import dawn.core.statusbar.Activity
import dawn.core.world.Land
import dawn.core.world.LandNote
import dawn.core.world.NameRef
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.SCENE_HEIGHT
import dawn.desktop.ui.SCENE_WIDTH
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val slash = SkillFx(FxShape.Slash, FxTone.Blood)

/** 지어낸 전투. 0 원정대장, 1 마물 환수, 2 원정대원, 3과 4는 적. */
private val sprites = listOf("swordsman-m2a", "ggulbi", "priest-f2a", beastsOf(0)[0], beastsOf(0)[1])

private fun beat(
    vararg health: Float,
    actor: Int = 0,
    hits: List<ReelHit> = emptyList(),
    marks: List<Set<Mark>> = emptyList(),
) = ReelBeat(actor, slash, hits, health.toList(), List(5) { 0f }, marks)

private fun reel(
    beats: List<ReelBeat>,
    won: Boolean = true,
    boss: Boolean = false,
    foes: List<Int> = listOf(3, 4),
    front: Front = Front.Stage,
    value: Int = 3,
    land: Land? = null,
) = Reel(sprites, listOf(0, 1, 2), foes, beat(1f, 1f, 1f, 1f, 1f), beats, won, 96, boss, front, value, land)

private fun pictureWith(reel: Reel): StatusBarPicture {
    val look = ActorLook(null, null, false)
    return StatusBarPicture(
        activity = Activity.Hunting,
        frame = 0,
        number = 58,
        dark = false,
        hero = look,
        pet = look,
        sprites = sprites[0] to sprites[1],
        others = listOf(PartyActor(sprites[2], look)),
        reel = reel,
    )
}

/** `beat`번째 동작의 `step`번째 프레임. */
private fun at(
    beat: Int,
    step: Int,
) = REEL_INTRO + beat * BEAT_FRAMES + step

private fun testLand(id: String) = Land(id, null, 1, "지어낸 땅", "지하", "canyon", "지어낸 무리", "가", "나", emptyList(), 1)

class SceneLooksTest {
    private val fallen =
        reel(
            listOf(
                beat(1f, 1f, 1f, 1f, 1f),
                beat(0f, 0f, 1f, 1f, 0f),
                beat(0f, 0f, 1f, 1f, 0f),
                beat(0f, 0f, 1f, 1f, 0f),
            ),
            won = false,
        )

    private fun shot(
        reel: Reel,
        frame: Int,
    ) = shotOf(pictureWith(reel), frame, 12)

    @Test
    fun `쓰러진 사람은 눕고 마물은 주저앉아 끝까지 일어나지 않는다`() {
        (at(1, 3) until fallen.length).forEach {
            val shot = shot(fallen, it)
            assertEquals(-90f, shot.party[0].turn, "frame $it")
            assertTrue(shot.party[0].down && shot.party[1].down, "frame $it")
            assertEquals(0f, shot.party[1].turn, "frame $it")
            assertTrue(shot.party[1].squash < 0.6f, "frame $it ${shot.party[1]}")
            assertTrue(!shot.party[2].down, "frame $it")
        }
    }

    @Test
    fun `쓰러지는 첫 순간은 반쯤 기울고 먼지가 인다`() {
        val first = shot(fallen, at(1, 1))
        assertTrue(first.party[0].turn in -89f..-1f, "${first.party[0]}")
        assertTrue(first.dots.any { it.glow == Glow.Steam }, "${first.dots}")
        assertTrue(shot(fallen, at(3, 1)).dots.none { it.glow == Glow.Steam })
    }

    @Test
    fun `쓰러진 적은 사라지지 않고 누워 있고 막대는 지운다`() {
        val late = shot(fallen, at(3, 1))
        assertEquals(2, late.foes.size)
        assertTrue(late.foes[1].squash < 0.6f, "${late.foes}")
        assertEquals(1, late.gauges.count { it.foe })
    }

    @Test
    fun `되살아나면 일어나는 모습을 거쳐 선다`() {
        val revived =
            reel(listOf(beat(0f, 1f, 1f, 1f, 1f), beat(0.5f, 1f, 1f, 1f, 1f), beat(0.5f, 1f, 1f, 1f, 1f)))
        val rising = shot(revived, at(1, 1)).party[0]
        assertTrue(rising.turn in -89f..-1f && !rising.down, "$rising")
        assertEquals(0f, shot(revived, at(2, 3)).party[0].turn)
    }

    @Test
    fun `이기면 한 번 뛰고 자세를 잡고 선다`() {
        val won = reel(listOf(beat(1f, 1f, 1f, 0f, 0f)))
        val ys = (won.outroStart until won.length).map { shot(won, it).party[0].y }
        assertTrue(ys.take(8).any { it < GROUND }, "$ys")
        assertEquals(setOf(GROUND - 1), ys.drop(8).toSet(), "$ys")
    }

    @Test
    fun `보호막과 화상, 중독, 출혈은 저마다의 모습이 있다`() {
        val looks =
            mapOf(
                Mark.Shield to Glow.Shield,
                Mark.Burn to Glow.Flame,
                Mark.Poison to Glow.Poison,
                Mark.Bleed to Glow.Blood,
            )
        looks.forEach { (mark, glow) ->
            val marked =
                reel(listOf(beat(1f, 1f, 1f, 1f, 1f, marks = List(5) { if (it == 0) setOf(mark) else emptySet() })))
            val home = formationOf(3)[0]
            val dots = shot(marked, at(0, 2)).dots.filter { it.glow == glow }
            assertTrue(dots.isNotEmpty(), "$mark")
            assertTrue(dots.all { it.x in home.x - 2..home.x + SPRITE_SIZE + 2 }, "$mark $dots")
            val icon = iconShotOf(pictureWith(marked).copy(frame = at(0, 2)), wideStage)
            assertTrue(icon.dots.any { it.glow == glow }, "icon $mark")
        }
    }

    @Test
    fun `하는 중인 캐릭터를 가장 앞에 그린다`() {
        val acting = reel(listOf(beat(1f, 1f, 1f, 1f, 1f, actor = 2, hits = listOf(ReelHit(3, 5, false)))))
        val shot = shot(acting, at(0, 1))
        assertEquals(2, shot.acting)
        assertEquals(2, drawOrder(shot).second.last())
    }

    @Test
    fun `전투의 배경은 싸우는 곳을 따르고 두 크기의 그림이 있다`() {
        val places =
            listOf(
                reel(emptyList(), front = Front.Tower, value = 24) to "tower-3",
                reel(emptyList(), front = Front.Tower, value = 100) to "tower-10",
                reel(emptyList(), front = Front.Dungeon, value = 2) to "dungeon-library",
                reel(emptyList(), front = Front.Labyrinth, value = 1) to "maze",
                reel(emptyList(), front = Front.Throne, value = 3) to "throne-3",
                reel(emptyList(), front = Front.Abyss, value = 9) to "abyss",
                reel(emptyList(), front = Front.Boss, value = 40, boss = true) to "canyon-boss",
                reel(emptyList(), front = Front.Land, value = 10, land = testLand("x")) to "canyon-mid",
            )
        places.forEach { (reel, key) -> assertEquals(key, sceneOfReel(pictureWith(reel), reel), "$key") }
        val all =
            (1..10).map { "tower-$it" } + (1..3).map { "throne-$it" } +
                listOf("dungeon-gold", "dungeon-forge", "dungeon-library", "maze", "abyss")
        (all + all.map { "wide-$it" }).forEach { key ->
            val image = ImageIO.read(assertNotNull(javaClass.getResourceAsStream("/scenes/$key.png"), key))
            val wide = key.startsWith("wide-")
            assertEquals(if (wide) SCENE_WIDTH to SCENE_HEIGHT else 68 to 36, image.width to image.height, key)
        }
    }

    @Test
    fun `새 땅은 있는 배경에 지형의 색을 입힌다`() {
        val land = reel(emptyList(), front = Front.Land, value = 1, land = testLand("x"))
        assertNotNull(tintOfReel(pictureWith(land), land))
        val plain = reel(emptyList())
        assertEquals(null, tintOfReel(pictureWith(plain), plain))
    }

    @Test
    fun `모든 보스 그림의 경로가 있다`() {
        val arts =
            listOf(
                "mid-forest",
                "land-night",
                "belmor",
                "dungeon-gold",
                "tower-10",
                "tower-100",
                "salt-coast-boss",
                "late-winter-mid",
            )
        arts.forEach { assertNotNull(javaClass.getResourceAsStream(spritePath(it)), "$it ${spritePath(it)}") }
    }

    @Test
    fun `설명은 있는 곳과 하는 일을 세 언어로 말한다`() {
        val tower = reel(emptyList(), front = Front.Tower, value = 24, boss = true)
        val texts = listOf(KoStrings, EnStrings, JaStrings).map { reelCaption(it, tower, Activity.Hunting) }
        assertEquals("별의 탑 24층에서 보스전 중", texts[0])
        assertEquals("Star Tower, floor 24: boss fight", texts[1])
        assertEquals("星の塔24階でボス戦中", texts[2])
        Front.entries.forEach { front ->
            val boss = reel(emptyList(), front = front, value = 1, boss = true, land = testLand("salt-coast"))
            listOf(KoStrings, EnStrings, JaStrings).forEach { text ->
                val line = reelCaption(text, boss, Activity.Hunting)
                assertTrue(listOf("사냥", "hunting", "狩り").none { it in line }, "$front $line")
                assertNotEquals(
                    line,
                    reelCaption(text, boss.let { reel(emptyList(), front = front, value = 2) }, Activity.Hunting),
                )
            }
        }
    }

    @Test
    fun `만든 땅의 설명은 그 언어의 이름을 부름`() {
        val note = LandNote(NameRef(), NameRef(), emptyList())
        val made = testLand("land-9").copy(name = "노래하는 해안", note = note)
        val reel = reel(emptyList(), front = Front.Land, value = 2, land = made)
        val captions = listOf(KoStrings, EnStrings, JaStrings).map { reelCaption(it, reel, Activity.Hunting) }
        assertTrue("노래하는 해안" in captions[0], captions[0])
        assertTrue("Singing Shore, step 2" in captions[1], captions[1])
        assertTrue("歌う海岸" in captions[2], captions[2])
    }

    @Test
    fun `숫자는 그림 안에 있고 큰 보스의 얼굴을 가리지 않는다`() {
        val hits = listOf(ReelHit(3, 1_234_567, false))
        val boss = reel(listOf(beat(1f, 1f, 1f, 1f, hits = hits)), boss = true, foes = listOf(3))
        (0 until BEAT_FRAMES).forEach { step ->
            shot(boss, at(0, step)).damages.forEach {
                assertTrue(it.y >= 43 && it.y <= SCENE_HEIGHT - 6, "$it")
                assertTrue(damageLeft(it) >= 0 && damageLeft(it) < SCENE_WIDTH - 8, "$it")
            }
        }
        (0..600).forEach {
            shotOf(partyPicture(3, Activity.BossFight), it, 10).damages.filter { d -> d.x > 98 }.forEach { d ->
                assertTrue(d.y >= 43, "$it $d")
            }
        }
        assertEquals(0, damageLeft(Damage(1, 10, 999_999_999)))
        assertTrue(damageLeft(Damage(SCENE_WIDTH - 1, 10, 999_999)) == SCENE_WIDTH - 4 * 4)
    }

    @Test
    fun `침대의 작은 환수도 몸의 대부분이 이불 위에 보인다`() {
        val pets = petKeys.map { "$it-1" } + beastKeys.take(12) + "swordsman-m2a"
        pets.forEach { sprite ->
            val look = ActorLook(0f, null, false)
            val picture =
                StatusBarPicture(Activity.Retired, 0, 0, false, look, look, sprites = "swordsman-m2a" to sprite)
            val rows = opaqueRows(sprite)
            val height = rows.last - rows.first + 1
            (0..32).forEach { frame ->
                val popup = shotOf(picture, frame, 10).pet
                assertTrue(54 - (popup.y + rows.first) >= height * 2 / 3, "$sprite popup $popup $rows")
                val icon = iconShotOf(picture.copy(frame = frame), wideStage).pet
                assertTrue(20 - (icon.y + rows.first) >= minOf(height * 2 / 3, 20), "$sprite icon $icon $rows")
                assertTrue(icon.y + rows.first >= 0, "$sprite icon $icon $rows")
            }
        }
    }
}
