package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SkillFxLogicTest {
    private val popup = IntSize(164, 72)
    private val icons = listOf(IntSize(68, 36), IntSize(32, 32))

    private fun shots(
        fx: SkillFx,
        scene: IntSize = popup,
    ) = (0 until fxFrames(fx.size)).map {
        fxShotOf(
            fx,
            it,
            IntOffset(scene.width / 5, scene.height / 2),
            IntOffset(scene.width * 4 / 5, scene.height / 2),
            scene,
        )
    }

    private fun all(size: Int) =
        FxShape.entries.map {
            SkillFx(
                it,
                FxTone.Flame,
                size,
                count = 3,
                detail = FxDetail.Stars,
                shake = true,
                flash = true,
            )
        }

    @Test
    fun `크기가 클수록 길게 이어지고 네 단계를 순서대로 지난다`() {
        assertEquals(listOf(4, 8, 12, 16), (1..4).map(::fxFrames))
        (1..4).forEach { size ->
            val phases = (0 until fxFrames(size)).map { fxPhaseOf(it, size).first }
            assertEquals(FxPhase.entries, phases.distinct(), "$size")
            assertEquals(phases.sorted(), phases, "$size")
        }
    }

    @Test
    fun `모든 모양은 모든 프레임에 그릴 것이 있고 장면 밖으로 나가지 않는다`() =
        (icons + popup).forEach { scene ->
            (1..4).flatMap(::all).forEach { fx ->
                shots(fx, scene).forEachIndexed { frame, shot ->
                    if (frame <
                        fxFrames(fx.size) - 1
                    ) {
                        assertTrue(shot.pixels.isNotEmpty(), "${fx.shape} ${fx.size} $frame $scene")
                    }
                    shot.pixels.forEach {
                        assertTrue(
                            it.x >= 1 && it.y >= 1 && it.x + it.width <= scene.width - 1,
                            "${fx.shape} $it $scene",
                        )
                        assertTrue(it.y + it.height <= scene.height - 1, "${fx.shape} $it $scene")
                    }
                }
            }
        }

    @Test
    fun `범위 밖 프레임은 비어 있다`() =
        listOf(-1, 4, 99).forEach {
            val fx = SkillFx(FxShape.Slash, FxTone.Steel)
            assertEquals(FxShot(), fxShotOf(fx, it, IntOffset.Zero, IntOffset.Zero, popup))
        }

    @Test
    fun `모양마다 다르다`() = assertEquals(FxShape.entries.size, all(2).map { shots(it) }.toSet().size)

    @Test
    fun `흔들림과 번쩍임은 맞는 순간에만 있다`() {
        val fx = SkillFx(FxShape.Burst, FxTone.Flame, size = 4, shake = true, flash = true)
        val shots = shots(fx)
        assertEquals(listOf(8), shots.indices.filter { shots[it].flash })
        shots.forEachIndexed { frame, shot ->
            assertEquals(fxPhaseOf(frame, 4).first == FxPhase.Impact, shot.shake != IntOffset.Zero, "$frame")
        }
        assertTrue(shots(fx.copy(shake = false, flash = false)).none { it.flash || it.shake != IntOffset.Zero })
    }

    @Test
    fun `조각이 없는 기술은 불티를 뿌리지 않는다`() {
        val bare = SkillFx(FxShape.Slash, FxTone.Steel)
        assertTrue(shots(bare).last().pixels.isEmpty())
        assertTrue(shots(bare.copy(detail = FxDetail.Sparks)).last().pixels.isNotEmpty())
    }

    @Test
    fun `방패는 가운데의 얼굴을 비운다`() =
        (icons + popup).forEach { scene ->
            val at = IntOffset(scene.width / 2, scene.height / 2)
            (1..3).forEach { size ->
                val fx = SkillFx(FxShape.Shield, FxTone.Forest, size, count = 3, detail = FxDetail.Leaves)
                val clear = if (scene == popup) 10 else 4
                (0 until fxFrames(size)).forEach { frame ->
                    fxShotOf(fx, frame, at, at, scene).pixels.forEach {
                        val dx = maxOf(it.x - at.x, at.x - (it.x + it.width - 1), 0)
                        val dy = maxOf(it.y - at.y, at.y - (it.y + it.height - 1), 0)
                        assertTrue(dx * dx + dy * dy >= clear * clear, "$scene $size $frame $it")
                    }
                }
            }
        }

    @Test
    fun `작은 그림의 효과는 적보다 크지 않다`() {
        val scene = IntSize(68, 36)
        val from = IntOffset(16, 18)
        val to = IntOffset(57, 22)
        (1..4).flatMap(::all).map { it.copy(count = 8) }.forEach { fx ->
            (0 until fxFrames(fx.size)).forEach { frame ->
                listOf(from to to, to to to).forEach { (a, b) ->
                    val pixels = fxShotOf(fx, frame, a, b, scene).pixels
                    if (pixels.isEmpty()) return@forEach
                    val height = pixels.maxOf { it.y + it.height } - pixels.minOf { it.y }
                    assertTrue(height <= 22, "${fx.shape} ${fx.size} $frame height $height")
                    assertTrue(
                        pixels.all { it.x >= minOf(a.x, b.x) - 12 },
                        "${fx.shape} ${fx.size} $frame ${pixels.minOf { it.x }}",
                    )
                    if (a == b) {
                        val width = pixels.maxOf { it.x + it.width } - pixels.minOf { it.x }
                        assertTrue(width <= 22, "${fx.shape} ${fx.size} $frame width $width")
                    }
                }
            }
        }
    }

    @Test
    fun `좁은 장면은 조각이 적다`() {
        val fx = SkillFx(FxShape.Swarm, FxTone.Dark, size = 3, count = 4)
        assertTrue(shots(fx, icons.first()).sumOf { it.pixels.size } < shots(fx).sumOf { it.pixels.size })
        assertNotEquals(shots(fx), shots(fx, icons.first()))
    }

    @Test
    fun `자료의 소문자 값을 읽는다`() {
        val text = """{"shape":"bolt","tone":"thunder","size":3,"count":2,"detail":"sparks","shake":true}"""
        val json = Json { decodeEnumsCaseInsensitive = true }
        assertEquals(
            SkillFx(FxShape.Bolt, FxTone.Thunder, 3, 2, FxDetail.Sparks, shake = true),
            json.decodeFromString(SkillFx.serializer(), text),
        )
    }
}
