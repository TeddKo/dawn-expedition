package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** 효과의 점 하나. `core`는 밝은 심지. */
internal data class FxPixel(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val core: Boolean,
)

/** 효과 한 프레임. `shake`는 장면의 캐릭터를 밀 거리, `flash`는 화면 전체의 번쩍임. */
internal data class FxShot(
    val pixels: List<FxPixel> = emptyList(),
    val shake: IntOffset = IntOffset.Zero,
    val flash: Boolean = false,
)

/** 기 모으기, 날아가기, 맞기, 사라지기. */
internal enum class FxPhase { Windup, Travel, Impact, Fade }

/** 효과가 이어지는 프레임 수. 크기 1은 4, 크기 4는 16. */
internal fun fxFrames(size: Int): Int = size.coerceIn(1, MAX_SIZE) * FRAMES_PER_SIZE

/** [frame]의 단계와 그 단계 안의 진행(0 초과 1 이하). */
internal fun fxPhaseOf(
    frame: Int,
    size: Int,
): Pair<FxPhase, Float> {
    val quarter = fxFrames(size) / FRAMES_PER_SIZE
    val impact = max(1, fxFrames(size) * 3 / 8)
    val spans =
        listOf(
            FxPhase.Windup to quarter,
            FxPhase.Travel to quarter,
            FxPhase.Impact to impact,
            FxPhase.Fade to fxFrames(size) - quarter * 2 - impact,
        )
    var start = 0
    spans.forEach { (phase, length) ->
        if (frame < start + length) return phase to (frame - start + 1f) / length
        start += length
    }
    return FxPhase.Fade to 1f
}

/**
 * [from]의 시전자가 [to]의 대상에게 쓰는 효과의 [frame]번째 프레임. 범위 밖 프레임은 빈 효과.
 *
 * [scene]이 좁으면 크기와 수를 가장 작게 줄임. 모든 점은 테두리까지 [scene] 안.
 */
internal fun fxShotOf(
    fx: SkillFx,
    frame: Int,
    from: IntOffset,
    to: IntOffset,
    scene: IntSize,
): FxShot {
    if (frame !in 0 until fxFrames(fx.size)) return FxShot()
    val (phase, t) = fxPhaseOf(frame, fx.size)
    val brush = Brush(fx, frame, from, to, scene)
    when (phase) {
        FxPhase.Windup -> {
            brush.windup(t)
        }

        FxPhase.Travel -> {
            brush.body(t, fading = false)
        }

        FxPhase.Impact -> {
            brush.body(1f, fading = false)
            brush.impact(t)
        }

        FxPhase.Fade -> {
            if (t <= 0.5f || fx.shape == FxShape.Shield) brush.body(1f, fading = true)
            brush.fade(t)
        }
    }
    val hit = phase == FxPhase.Impact
    val push = if (scene.width >= WIDE) fx.size.coerceAtMost(2) else 1
    val sign = if (frame % 2 == 0) 1 else -1
    return FxShot(
        brush.pixels,
        shake = if (hit && fx.shake) IntOffset(push * sign, (push - 1) * -sign) else IntOffset.Zero,
        flash = fx.flash && hit && fxPhaseOf(frame - 1, fx.size).first != FxPhase.Impact,
    )
}

private const val MAX_SIZE = 4
private const val FRAMES_PER_SIZE = 4
private const val WIDE = 120
private const val SMALL_RADIUS = 4
private const val SMALL_DROP = 10
private const val SMALL_PILLAR = 13
private const val GOLDEN_ANGLE = 2.39996f
private const val TURN = (PI * 2).toFloat()

/** 조각 종류의 점 모양. `#`은 몸통, `o`는 심지. */
private val glyphsOfDetail =
    listOf(
        "o",
        "o|#",
        "##.|.o#",
        ".#.|#o#|.#.",
        "..o|.#.|#..",
        "o|#",
        "###|#o#|###",
        "#.#|.o.|#.#",
        ".#.|#o#|.#.",
        "#..#|.oo.|#..#",
        "##|#o",
        "###|#oo|###",
        "#.#|.o.|#.#",
        ".##.|#o##|.##.",
        ".##|.#.|oo.",
    ).map { it.split('|') }

/** 한 효과를 점으로 찍는 도구. 좌표는 장면 안으로 잘림. */
private class Brush(
    val fx: SkillFx,
    val frame: Int,
    val from: IntOffset,
    val to: IntOffset,
    val scene: IntSize,
) {
    val pixels = ArrayList<FxPixel>()
    private val wide = scene.width >= WIDE
    private val size = if (wide) fx.size.coerceIn(1, MAX_SIZE) else 1
    private val count = fx.count.coerceIn(1, if (wide) 8 else 2)
    private val facing = if (to.x >= from.x) 1 else -1

    /** 대상에서 퍼지는 거리. 크기 4는 장면을 채움. */
    private val radius =
        when {
            !wide -> SMALL_RADIUS
            size == MAX_SIZE -> scene.width / 3
            else -> max(4, scene.height * (size + 1) / 12)
        }

    /** 위에서 내려오는 모양의 시작 높이. */
    private val ceiling = if (wide) 0 else to.y - SMALL_DROP

    private val thick = if (wide) 1 + size / 2 else 1

    fun dot(
        x: Int,
        y: Int,
        w: Int = 1,
        h: Int = 1,
        core: Boolean = false,
    ) {
        val left = max(1, x)
        val top = max(1, y)
        val right = min(scene.width - 1, x + w)
        val bottom = min(scene.height - 1, y + h)
        if (right > left && bottom > top) pixels += FxPixel(left, top, right - left, bottom - top, core)
    }

    /** 가운데를 [x], [y]에 둔 점. 큰 점은 모서리를 깎아 둥글게 함. */
    private fun blob(
        x: Int,
        y: Int,
        side: Int,
        core: Boolean = false,
    ) {
        val cut = if (side >= 5) side / 4 else 0
        dot(x - side / 2 + cut, y - side / 2, side - cut * 2, side, core)
        if (cut > 0) dot(x - side / 2, y - side / 2 + cut, side, side - cut * 2, core)
    }

    private fun line(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        side: Int,
        core: Boolean = false,
    ) {
        val steps = max(1, max(abs(x1 - x0), abs(y1 - y0)) / max(1, side - 1))
        for (i in 0..steps) blob(x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, side, core)
    }

    /** 몸통과 그 안의 심지를 함께 긋는 선. */
    private fun ray(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        side: Int,
    ) {
        line(x0, y0, x1, y1, side)
        line(x0, y0, x1, y1, max(1, side - 2), core = true)
    }

    private fun arc(
        cx: Int,
        cy: Int,
        rx: Int,
        ry: Int,
        start: Float,
        sweep: Float,
        side: Int,
        core: Boolean = false,
    ) {
        val steps = max(2, (max(rx, ry) * abs(sweep) / max(1, side - 1)).toInt())
        for (i in 0..steps) {
            val a = start + sweep * i / steps
            blob(cx + (cos(a) * rx).roundToInt(), cy + (sin(a) * ry).roundToInt(), side, core)
        }
    }

    private fun glyph(
        x: Int,
        y: Int,
        detail: FxDetail,
    ) {
        if (detail == FxDetail.None) return
        val rows = glyphsOfDetail[detail.ordinal - 1]
        rows.forEachIndexed { row, marks ->
            marks.forEachIndexed { column, mark ->
                if (mark != '.') dot(x - marks.length / 2 + column, y - rows.size / 2 + row, core = mark == 'o')
            }
        }
    }

    private fun towards(t: Float) =
        IntOffset(from.x + ((to.x - from.x) * t).roundToInt(), from.y + ((to.y - from.y) * t).roundToInt())

    /** 시전자에게 모이는 빛. */
    fun windup(t: Float) {
        val sparks = if (wide) 3 + size * 2 else 3 + size / 2
        val reach = (3 + size * 2) * (1.2f - t)
        val gap = if (fx.supportive) radius else 0
        repeat(sparks) {
            val a = it * TURN / sparks + frame * 0.7f
            val x = from.x + (cos(a) * (reach + 2 + gap)).roundToInt()
            val y = from.y + (sin(a) * (reach + 2 + gap)).roundToInt()
            val inner = gap + (reach + 2) / 2
            line(x, y, from.x + (cos(a) * inner).roundToInt(), from.y + (sin(a) * inner).roundToInt(), 1)
            blob(x, y, 2, core = true)
        }
        if (fx.supportive) return
        blob(from.x, from.y, 1 + (t * (1 + size)).toInt(), core = true)
        if (size >= 3) arc(from.x, from.y + 6, (4 + size * 2), 3, 0f, TURN * t, 1)
    }

    /** 모양별 본체. [t]는 날아간 정도이고 [fading]이면 가늘어짐. */
    fun body(
        t: Float,
        fading: Boolean,
    ) {
        val side = if (fading) max(1, thick - 1) else thick
        when (fx.shape) {
            FxShape.Slash -> slash(t, side)
            FxShape.Thrust -> thrust(t, side)
            FxShape.Shot -> shot(t, side)
            FxShape.Rain -> rain(t, side)
            FxShape.Bolt -> bolt(t, side)
            FxShape.Burst -> burst(t, side)
            FxShape.Beam -> beam(t, side)
            FxShape.Wave -> wave(t, side)
            FxShape.Quake -> quake(t, side)
            FxShape.Vortex -> vortex(t, side)
            FxShape.Shield -> shield(t, side)
            FxShape.Heal -> heal(t)
            FxShape.Aura -> aura(t, side)
            FxShape.Bind -> bind(t, side)
            FxShape.Summon -> summon(t, side)
            FxShape.Breath -> breath(t, side)
            FxShape.Mark -> mark(t, side)
            FxShape.Swarm -> swarm(t)
        }
    }

    private fun spread(index: Int) = ((index + 1) / 2) * (if (index % 2 == 0) -1 else 1)

    private fun slash(
        t: Float,
        side: Int,
    ) = repeat(min(count, 3)) { i ->
        val r = min(radius, scene.height / 2 - 6) + i * 2
        val turned = if (i % 2 == 0) 1 else -1
        val start = if (turned > 0) -TURN * 0.32f else TURN * 0.32f
        val sweep = turned * TURN * 0.62f * min(1f, t * 1.2f)
        val x = to.x - facing * (r / 2 - i * 3)
        arc(x, to.y, r * facing, r, start, sweep, side + 1)
        arc(x + facing, to.y, (r - 1) * facing, r - 1, start + turned * 0.3f, sweep * 0.7f, max(1, side - 1), true)
    }

    private fun thrust(
        t: Float,
        side: Int,
    ) = repeat(min(count, 4)) { i ->
        val y = spread(i) * (side + 3)
        val tip = towards(min(1f, t)).x + facing * radius / 2
        val tail = from.x + ((tip - from.x) * max(0f, t - 0.6f)).toInt()
        ray(tail, from.y + y, tip, to.y + y, side + 1)
        repeat(3 + size) { k -> dot(tip - facing * k, to.y + y - (2 + size - k) / 2 - 1, 1, 3 + size - k, k < 2) }
    }

    private fun shot(
        t: Float,
        side: Int,
    ) = repeat(count) { i ->
        val lag = max(0f, t * (1f + count * 0.08f) - i * 0.08f)
        val head = towards(min(1f, lag))
        val tail = towards(max(0f, min(1f, lag) - 0.3f))
        val y = spread(i) * (if (wide) 4 else 3)
        line(tail.x, tail.y + y, head.x, head.y + y, max(1, side - 1))
        blob(head.x, head.y + y, side + 1)
        blob(head.x + facing, head.y + y, max(1, side - 1), core = true)
    }

    private fun rain(
        t: Float,
        side: Int,
    ) {
        val drops = count * (if (wide) 3 else 2) + size
        val half = radius + size * 3
        val length = 3 + size * 2
        repeat(drops) { i ->
            val x = to.x - half + (i * 37 % (half * 2 + 1))
            val fall = (t * 1.3f + (i % 5) * 0.2f) % 1.01f
            val y = ceiling + (fall * (to.y + radius / 2 - ceiling)).toInt()
            line(x - facing * length / 3, y - length, x, y, side)
            line(x - facing * length / 6, y - length / 2, x, y, max(1, side - 2), core = true)
            blob(x, y, side + 1, core = true)
        }
    }

    private fun bolt(
        t: Float,
        side: Int,
    ) = repeat(min(count, 4)) { i ->
        val x = to.x + spread(i) * (radius / 2 + 4)
        val steps = 5
        var px = x + spread(i + 1) * 3
        var py = ceiling
        val bottom = ((to.y - ceiling) * min(1f, t * 1.4f)).toInt()
        for (step in 1..steps) {
            val jag = if ((step + frame + i) % 2 == 0) 2 + size else -2 - size
            val nx = if (step == steps) x else x + jag
            val ny = ceiling + bottom * step / steps
            ray(px, py, nx, ny, side + 1)
            if (step == 2 && size > 1) line(nx, ny, nx + jag * 2, ny + 5, 1)
            px = nx
            py = ny
        }
    }

    private fun burst(
        t: Float,
        side: Int,
    ) {
        if (t < 1f) {
            val at = towards(t)
            val y = at.y - (sin(t * PI) * scene.height / 4).toInt()
            blob(at.x, y, side + 3)
            blob(at.x, y - 1, side, core = true)
        } else {
            val spikes = 4 + count + size
            repeat(spikes) {
                val a = it * TURN / spikes + size
                val r = if (it % 2 == 0) radius else radius * 2 / 3
                ray(to.x, to.y, to.x + (cos(a) * r).toInt(), to.y + (sin(a) * r).toInt(), side)
            }
            blob(to.x, to.y, radius / 2 + 1, core = true)
        }
    }

    private fun beam(
        t: Float,
        side: Int,
    ) {
        val width = side * 2 + size * 2 + frame % 2
        val end = towards(min(1f, t * 1.2f))
        val x = if (t >= 1f) to.x + facing * radius else end.x
        line(from.x, from.y, x, end.y, width)
        line(from.x, from.y, x, end.y, max(1, width / 2), core = true)
        if (size >= 2 && t >= 1f) {
            dot(to.x - width / 2, 0, width, to.y)
            dot(to.x - width / 4, 0, max(1, width / 2), to.y, core = true)
        }
        blob(from.x, from.y, width + 2, core = true)
    }

    private fun wave(
        t: Float,
        side: Int,
    ) = repeat(min(count, 4)) { i ->
        val at = towards(max(0f, t - i * 0.18f))
        val r = radius * (6 + i) / 8 + 2
        val base = if (facing > 0) 0f else TURN / 2
        arc(at.x - facing * r / 2, at.y, r * 2 / 3, r, base - 1.1f, 2.2f, side + 1)
        arc(at.x - facing * r / 2 - facing, at.y, r * 2 / 3, r, base - 0.7f, 1.4f, max(1, side - 1), true)
        if (i == 0) glyph(at.x + facing * 3, at.y - r / 2, fx.detail)
    }

    private fun quake(
        t: Float,
        side: Int,
    ) {
        val ground = min(scene.height - 3, to.y + scene.height / 6)
        val spikes = count + size + 2
        val reach = abs(to.x - from.x) + radius
        repeat(spikes) { i ->
            val at = (i + 1f) / spikes
            if (at <= t + 0.05f) {
                val x = from.x + facing * (reach * at).toInt()
                val h = 5 + (radius * at * 1.4f).toInt() - (i % 2) * 2
                for (k in 0 until h) {
                    val w = max(1, (h - k) * (side + 4) / h)
                    dot(x - w / 2, ground - k, w, 1, core = k > h / 2)
                }
                line(x, ground, x - facing * reach / spikes, ground + 1 + i % 2, 1)
            }
        }
    }

    private fun vortex(
        t: Float,
        side: Int,
    ) {
        val arms = 2 + min(count, 3)
        repeat(arms) { arm ->
            repeat(6 + size) { k ->
                val a = arm * TURN / arms + k * 0.45f + frame * 0.9f
                val r = (radius + 2) * (k + 1) / (6f + size) * min(1f, t + 0.3f)
                val x = to.x + (cos(a) * r).roundToInt()
                val y = to.y + (sin(a) * r * 0.7f).roundToInt()
                blob(x, y, if (k > 3) side else side + 1, core = k < 2)
            }
        }
    }

    private fun shield(
        t: Float,
        side: Int,
    ) {
        val r = (radius * (0.8f + 0.2f * min(1f, t))).toInt() + 4
        repeat(if (wide) min(count, 2) else 1) { i ->
            val rr = r + i * 3
            val corners = (0..6).map { IntOffset.polar(to, rr, it * TURN / 6 - TURN / 4) }
            corners.zipWithNext().forEach { (a, b) -> line(a.x, a.y, b.x, b.y, side) }
        }
        val glint = IntOffset.polar(to, r, (frame % 6) * TURN / 6 - TURN / 4)
        blob(glint.x, glint.y, side + 2, core = true)
    }

    private fun IntOffset.Companion.polar(
        center: IntOffset,
        r: Int,
        a: Float,
    ) = IntOffset(center.x + (cos(a) * r).roundToInt(), center.y + (sin(a) * r).roundToInt())

    private fun heal(t: Float) {
        val crosses = count + size + (if (wide) 2 else 0)
        repeat(crosses) { i ->
            val x = to.x + spread(i) * (4 + size)
            val y = to.y + radius / 2 - ((t * radius * 1.6f).toInt() + i * 5) % (radius + 8)
            val arm = 1 + (i % 2) + size / 3
            dot(x - arm, y, arm * 2 + 1, 1)
            dot(x, y - arm, 1, arm * 2 + 1)
            dot(x, y, core = true)
        }
        arc(to.x, to.y + radius / 2 + 2, radius, 3, 0f, TURN * min(1f, t), 1)
    }

    private fun aura(
        t: Float,
        side: Int,
    ) {
        val flames = 3 + count + size
        val half = 5 + size * 3
        val base = min(scene.height - 3, to.y + radius / 2 + 4)
        repeat(flames) { i ->
            val x = to.x - half + i * half * 2 / max(1, flames - 1)
            val h = (min(1f, t + 0.2f) * (radius + ((i * 7 + frame * 3) % (radius + 2)))).toInt()
            line(x, base, x + (frame + i) % 3 - 1, base - h, side)
            line(x, base, x, base - h / 2, max(1, side - 1), core = true)
            blob(x, base - h - 3, 1, core = true)
        }
    }

    private fun bind(
        t: Float,
        side: Int,
    ) = repeat(min(count, 3) + 1) { i ->
        val rx = (radius * (2.2f - min(1f, t) * 1.2f)).toInt() + 2
        val y = to.y + (i - min(count, 3) / 2f).times(5 + size).roundToInt()
        arc(to.x, y, rx, max(2, rx / 3), frame * 0.6f + i, TURN * 0.8f, side)
        repeat(4) {
            val a = frame * 0.6f + i + it * TURN / 4
            blob(to.x + (cos(a) * rx).roundToInt(), y + (sin(a) * max(2, rx / 3)).roundToInt(), side + 1, core = true)
        }
    }

    private fun summon(
        t: Float,
        side: Int,
    ) {
        val ground = min(scene.height - 4, to.y + radius / 2 + 2)
        val r = radius + 4
        arc(to.x, ground, r, max(2, r / 3), frame * 0.4f, TURN * min(1f, t * 2), side)
        arc(to.x, ground, r * 2 / 3, max(1, r / 5), -frame * 0.6f, TURN * min(1f, t * 2), 1, true)
        repeat(3 + count) {
            val a = it * TURN / (3 + count) + frame * 0.4f
            glyph(to.x + (cos(a) * r).roundToInt(), ground + (sin(a) * r / 3).roundToInt(), fx.detail)
        }
        val rise = ((radius * 2 + 4) * t).toInt()
        dot(to.x - 2 - size, ground - rise, 4 + size * 2, rise)
        dot(to.x - 1, ground - rise - 2, 2 + size / 2, rise, core = true)
        blob(to.x, ground - rise, 4 + size * 2, core = true)
    }

    private fun breath(
        t: Float,
        side: Int,
    ) {
        val length = min(1f, t * 1.2f)
        val spreadMax = radius * 3 / 4 + count
        val puffs = if (wide) 18 + size * 4 else 10
        repeat(puffs) { i ->
            val at = ((i + frame * 3) % puffs + 1f) / puffs * length
            val p = towards(at)
            val y = p.y + (((i * 5) % 7 - 3) / 3f * spreadMax * at).toInt()
            blob(p.x, y, side + (at * size).toInt() + 1, core = i % 4 == 0)
        }
        ray(from.x, from.y, towards(length * 0.6f).x, towards(length * 0.6f).y, side + 1)
    }

    /** 땅의 과녁과 머리 위의 느낌표. */
    private fun mark(
        t: Float,
        side: Int,
    ) {
        val r = (radius * (1.6f - 0.6f * min(1f, t))).toInt() + if (wide) 3 else 0
        val ground = min(scene.height - 4, to.y + scene.height / 6)
        val blink = frame % 2 == 0
        arc(to.x, ground, r, max(2, r / 4), 0f, TURN, side, core = blink)
        line(to.x - r - 3, ground, to.x - r / 2, ground, 1)
        line(to.x + r / 2, ground, to.x + r + 3, ground, 1)
        val top = max(2, ground - if (wide) scene.height * 2 / 3 else SMALL_PILLAR)
        val height = if (wide) max(5, scene.height / 6) else 4
        val half = if (wide) side else 1
        dot(to.x - half, top, half * 2, height, core = !blink)
        dot(to.x - half, top + height + 2, half * 2, half * 2, core = !blink)
    }

    private fun swarm(t: Float) {
        val bees = count * 2 + size * 2 + (if (wide) 4 else 0)
        repeat(bees) { i ->
            val at = (t * 1.4f - (i % 4) * 0.12f).coerceIn(0f, 1f)
            val p = towards(at)
            val wobble = sin(frame * 1.7f + i) * (3 + size)
            val x = p.x + spread(i % 5) * (2 + size)
            val y = p.y + wobble.roundToInt() + spread(i % 3) * (3 + size)
            blob(x, y, 2 + size / 3)
            dot(x, y, core = true)
            dot(x - facing * 3, y - 1 - (frame + i) % 2)
        }
    }

    /** 흰 심지, 퍼지는 고리, 흩어지는 조각. */
    fun impact(t: Float) {
        val support = fx.shape == FxShape.Heal || fx.shape == FxShape.Aura
        if (fx.shape == FxShape.Mark || fx.shape == FxShape.Shield) return
        if (t <= 0.5f && !support) {
            val star = 2 + size * (if (wide) 3 else 2)
            ray(to.x - star, to.y, to.x + star, to.y, 1 + size / 2)
            ray(to.x, to.y - star, to.x, to.y + star, 1 + size / 2)
            blob(to.x, to.y, 2 + size * 2, core = true)
        }
        ring((radius * (0.4f + t)).toInt(), if (t < 0.6f) 2 else 1)
        if (size >= 3 && t > 0.3f) ring((radius * t * 1.8f).toInt(), 1)
        particles(t, 0.25f + t * 0.7f)
    }

    fun fade(t: Float) {
        if (fx.shape != FxShape.Mark && fx.shape != FxShape.Shield) particles(t, 0.95f + t * 0.2f)
    }

    private fun ring(
        r: Int,
        side: Int,
    ) {
        val dots = if (side > 1) r * 4 else r * 2
        repeat(dots) {
            val a = it * TURN / max(1, dots)
            blob(to.x + (cos(a) * r).roundToInt(), to.y + (sin(a) * r * 0.75f).roundToInt(), side)
        }
    }

    private fun particles(
        t: Float,
        distance: Float,
    ) {
        val detail = fx.detail
        if (detail == FxDetail.None) return
        val all = 3 + size * 3 + count / 2
        val shown = if (wide) all else max(3, all / 3)
        val drift =
            when (detail) {
                FxDetail.Embers, FxDetail.Bubbles, FxDetail.Smoke, FxDetail.Notes -> -1f
                FxDetail.Leaves, FxDetail.Feathers, FxDetail.Snow, FxDetail.Coins, FxDetail.Pages -> 1f
                else -> 0f
            }
        repeat(shown) { i ->
            val a = i * GOLDEN_ANGLE
            val r = radius * distance * (0.6f + (i % 3) * 0.25f)
            val x = to.x + (cos(a) * r).roundToInt()
            val y = to.y + (sin(a) * r * 0.75f + drift * t * radius * 0.6f).roundToInt()
            glyph(x, y, detail)
        }
    }
}
