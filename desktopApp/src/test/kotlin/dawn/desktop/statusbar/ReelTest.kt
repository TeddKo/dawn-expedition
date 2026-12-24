package dawn.desktop.statusbar

import dawn.core.SPRITE_SIZE
import dawn.core.battle.EventKind
import dawn.core.battle.Side
import dawn.desktop.game.replayAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ReelTest {
    private val early = replayAt(stage = 3)
    private val boss = replayAt(stage = 20)

    @Test
    fun `장면의 기록은 전투 결과와 같다`() {
        for (scene in listOf(early, boss)) {
            val result = scene.replay.fight()
            val reel = scene.reel
            assertEquals(result.winner == Side.Ally, reel.won)
            val dealt =
                result.events
                    .filter {
                        it.kind == EventKind.Damage || it.kind == EventKind.Heal
                    }.map { it.value }
            assertTrue(reel.beats.flatMap { beat -> beat.hits.map { it.amount } }.all { it in dealt })
            assertTrue(reel.beats.any { beat -> beat.hits.any { it.amount > 0 } })
            assertTrue(reel.length in reel.beats.size * BEAT_FRAMES until 400)
            assertEquals(0, FRAME_CYCLE % reel.length)
        }
        assertTrue(boss.reel.boss)
    }

    @Test
    fun `한 명뿐인 원정대는 넓은 그림에 한 번만 선다`() {
        val full = early.reel
        val alone =
            with(full) { Reel(sprites, party.take(1), foes, start, beats, won, length, boss) }
        val picture = early.picture().copy(reel = alone)
        for (frame in 0 until early.reel.length) {
            val icon = iconShotOf(picture.copy(frame = frame), wideStage)
            assertTrue(icon.pet.x <= -SPRITE_SIZE, "frame $frame pet ${icon.pet.x}")
        }
    }

    @Test
    fun `전투가 되풀이되는 동안 화면이 멈추지 않는다`() {
        for (scene in listOf(early, boss)) {
            val picture = scene.picture()
            val shots = (0 until scene.reel.length * 2).map { shotOf(picture, it, 12) }
            val icons = (0 until scene.reel.length * 2).map { iconShotOf(picture.copy(frame = it), wideStage) }
            for (i in 0 until shots.size - 2) {
                assertTrue(shots[i] != shots[i + 1] || shots[i] != shots[i + 2], "popup $i")
                assertTrue(icons[i] != icons[i + 1] || icons[i] != icons[i + 2], "icon $i")
            }
            assertNotEquals(shots[0], shots[scene.reel.length / 2])
        }
    }
}
