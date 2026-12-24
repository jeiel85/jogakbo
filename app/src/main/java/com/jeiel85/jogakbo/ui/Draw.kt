package com.jeiel85.jogakbo.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jeiel85.jogakbo.core.Cloth
import com.jeiel85.jogakbo.core.Patch

/** The cloth a wrapping cloth is sewn on. */
class Weave(val name: String, ground: Long, board: Long, ink: Long) {
    val ground = Color(ground); val board = Color(board); val ink = Color(ink)
}
val WEAVES = listOf(
    Weave("모시", 0xFFF3EEE2, 0xFFE3DAC6, 0xFF3B352C),
    Weave("쪽빛", 0xFF1F2A44, 0xFF2C3A5B, 0xFFE9EEF8),
    Weave("감물", 0xFFEAD8C0, 0xFFD8C1A1, 0xFF45311F),
    Weave("옥색", 0xFFDCEBE6, 0xFFC5DAD3, 0xFF24403B),
)
val Cloth.weave get() = WEAVES[(number - 1) % WEAVES.size]
// Indigo, gardenia, safflower, mugwort, sappanwood, gromwell, jade, persimmon.
private val DYES = listOf(0xFF3F5E8C, 0xFFE2B65A, 0xFFD9697B, 0xFF7FA07A, 0xFFB5654A, 0xFFA58BB8, 0xFF6FB3AC, 0xFFC98F5E).map { Color(it) }
private val SIDES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)

/** A patch with its box's corner at [at]: dyed cloth with a line of stitches inside its edge. */
fun DrawScope.patch(p: Patch, at: Offset, c: Float, lifted: Boolean = false, alpha: Float = 1f) {
    val dye = DYES[p.dye]
    fun each(draw: (Offset) -> Unit) { for (i in p.cells) draw(at + Offset(i % p.bw * c, i / p.bw * c)) }
    if (lifted) each { drawRect(Color.Black.copy(alpha = .22f), it + Offset(c * .07f, c * .11f), Size(c, c)) }
    val cloth = Brush.linearGradient(listOf(lerp(dye, Color.White, .2f), dye, lerp(dye, Color.Black, .12f)), at, at + Offset(p.bw * c, p.bh * c))
    // A hair wider than the cell, so that no gap shows between the cells of one patch.
    each { drawRect(cloth, it, Size(c + .6f, c + .6f), alpha = alpha) }
    if (alpha < 1f) return
    each { for (k in 1..3) drawLine(Color.White.copy(alpha = .07f), it + Offset(0f, c * k / 4), it + Offset(c, c * k / 4), c * .02f) }
    val thread = lerp(dye, Color.White, .78f); val dash = PathEffect.dashPathEffect(floatArrayOf(c * .1f, c * .07f)); val inset = .13f
    for (i in p.cells) {
        val x = i % p.bw; val y = i / p.bw; val mid = at + Offset((x + .5f) * c, (y + .5f) * c)
        for ((nx, ny) in SIDES) {
            if (p.has(x + nx, y + ny)) continue
            val tx = -ny; val ty = nx
            // The stitches turn inside an outer corner, run on along a straight edge, and reach across into an inner corner.
            fun reach(s: Int) = if (!p.has(x + s * tx, y + s * ty)) .5f - inset else if (p.has(x + s * tx + nx, y + s * ty + ny)) .5f + inset else .5f
            val line = mid + Offset(nx * c, ny * c) * (.5f - inset); val along = Offset(tx * c, ty * c)
            drawLine(thread, line - along * reach(-1), line + along * reach(1), c * .035f, pathEffect = dash)
        }
    }
}

/** The empty cloth the patches are sewn onto. */
fun DrawScope.board(cloth: Cloth, origin: Offset, c: Float) {
    val weave = cloth.weave; val m = c * .12f; val size = Size(cloth.w * c + 2 * m, cloth.h * c + 2 * m)
    drawRoundRect(Color.Black.copy(alpha = .13f), origin - Offset(m, m - c * .06f), size, CornerRadius(c * .1f))
    drawRoundRect(weave.board, origin - Offset(m, m), size, CornerRadius(c * .1f))
    drawRoundRect(weave.ink.copy(alpha = .3f), origin - Offset(m / 2, m / 2), Size(size.width - m, size.height - m), CornerRadius(c * .06f), style = Stroke(c * .025f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(c * .1f, c * .07f))))
    val mark = weave.ink.copy(alpha = .16f); val r = c * .06f
    for (y in 1 until cloth.h) for (x in 1 until cloth.w) {
        val at = origin + Offset(x * c, y * c)
        drawLine(mark, at - Offset(r, 0f), at + Offset(r, 0f), c * .02f); drawLine(mark, at - Offset(0f, r), at + Offset(0f, r), c * .02f)
    }
}

/** A finished cloth as a picture, for the album. */
fun portrait(cloth: Cloth, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) {
        val c = side * .8f / maxOf(cloth.w, cloth.h); val origin = center - Offset(cloth.w * c / 2, cloth.h * c / 2)
        board(cloth, origin, c)
        for (p in cloth.patches) patch(p, origin + Offset(p.homeX * c, p.homeY * c), c)
    }
}
