package com.gattodex.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.gattodex.app.data.DexEntry
import com.gattodex.app.ui.theme.G

private class Piece(val path: Path, val stroke: Float, val prop: Boolean)
private class Prepared(val pieces: List<Piece>, val bounds: FloatArray, val markings: List<Marking>)

/** A coat marking, in silhouette coordinates. */
private sealed interface Marking {
    class Dot(val x: Float, val y: Float, val r: Float) : Marking
    class Ring(val x: Float, val y: Float, val r: Float) : Marking
    class Blob(val x: Float, val y: Float, val rx: Float, val ry: Float) : Marking
    class Line(val path: Path) : Marking
}

/** Same tiny LCG as tools/poses.py, so the app matches the design preview exactly. */
private class Lcg(seed: Int) {
    private var s: Long = (seed.toLong() * 2654435761L) and 0xFFFFFFFFL
    fun next(): Float {
        s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
        return (s ushr 8).toFloat() / (1 shl 24).toFloat()
    }
}

private fun markings(kind: String, b: FloatArray, seed: Int): List<Marking> {
    val (x0, y0, x1, y1) = b.toList()
    val out = ArrayList<Marking>()
    val rnd = Lcg(seed)
    when (kind) {
        "spots", "rosettes" -> {
            val step = if (kind == "spots") 7.5f else 10f
            var y = y0
            var row = 0
            while (y < y1) {
                var x = x0 + if (row % 2 == 1) step / 2 else 0f
                while (x < x1) {
                    val jx = (rnd.next() - 0.5f) * step * 0.5f
                    val jy = (rnd.next() - 0.5f) * step * 0.5f
                    out += if (kind == "spots") Marking.Dot(x + jx, y + jy, 1.6f + rnd.next() * 0.9f)
                    else Marking.Ring(x + jx, y + jy, 2.8f)
                    x += step
                }
                y += step * 0.85f
                row++
            }
        }
        "stripes" -> {
            var x = x0
            while (x < x1) {
                out += Marking.Line(Path().apply {
                    moveTo(x, y0)
                    quadraticBezierTo(x + 4f, (y0 + y1) / 2f, x - 1f, y1)
                })
                x += 8f
            }
        }
        "patches" -> repeat(5) {
            val cx = x0 + rnd.next() * (x1 - x0)
            val cy = y0 + rnd.next() * (y1 - y0)
            out += Marking.Blob(cx, cy, 7f + rnd.next() * 6f, 5f + rnd.next() * 4f)
        }
    }
    return out
}

/** Parsed silhouettes, cached for the app's lifetime. */
private object SilhouetteCache {
    private val cache = HashMap<String, Prepared>()

    @Synchronized
    fun get(entry: DexEntry): Prepared = cache.getOrPut(entry.id) {
        val s = Silhouettes.get(entry.id)
        Prepared(
            pieces = s.parts.map { Piece(PathParser().parsePathString(it.d).toPath(), it.stroke, it.prop) },
            bounds = s.bounds,
            markings = markings(s.pattern, s.bounds, entry.number),
        )
    }
}

/** Name of the pose for a locked entry, e.g. "Belly up". */
fun poseName(entry: DexEntry): String = Silhouettes.get(entry.id).pose

/**
 * A black "who's that cat?" silhouette in a funny pose with breed hints (ears, tail, mane,
 * coat markings), centred in its box, with a soft rim in [tint] so it reads on the dark theme.
 */
@Composable
fun CatSilhouette(entry: DexEntry, tint: Color, modifier: Modifier = Modifier) {
    val prepared = remember(entry.id) { SilhouetteCache.get(entry) }
    val rim = remember(tint) { lerp(G.Card, tint, 0.5f) }
    val marking = remember(tint) { tint.copy(alpha = 0.38f) }
    val body = Color(0xFF050506)
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val b = prepared.bounds
        val bw = b[2] - b[0]
        val bh = b[3] - b[1]
        val scale = minOf(size.width / bw, size.height / bh)
        val dx = (size.width - bw * scale) / 2f - b[0] * scale
        val dy = (size.height - bh * scale) / 2f - b[1] * scale
        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            // 1) the cat itself
            prepared.pieces.filter { !it.prop }.forEach { drawPiece(it, body, 0f, BlendMode.SrcOver) }
            // 2) coat markings, only where the cat is
            prepared.markings.forEach { m ->
                when (m) {
                    is Marking.Dot -> drawCircle(marking, m.r, Offset(m.x, m.y), blendMode = BlendMode.SrcAtop)
                    is Marking.Ring -> drawCircle(marking, m.r, Offset(m.x, m.y), style = Stroke(1.3f), blendMode = BlendMode.SrcAtop)
                    is Marking.Blob -> drawOval(
                        marking, Offset(m.x - m.rx, m.y - m.ry),
                        androidx.compose.ui.geometry.Size(m.rx * 2, m.ry * 2), blendMode = BlendMode.SrcAtop,
                    )
                    is Marking.Line -> drawPath(m.path, marking, style = Stroke(2.2f), blendMode = BlendMode.SrcAtop)
                }
            }
            // 3) props + hats in front, plain black
            prepared.pieces.filter { it.prop }.forEach { drawPiece(it, body, 0f, BlendMode.SrcOver) }
            // 4) soft coloured rim behind everything
            prepared.pieces.forEach { drawPiece(it, rim, 3f, BlendMode.DstOver) }
        }
    }
}

private fun DrawScope.drawPiece(p: Piece, color: Color, grow: Float, mode: BlendMode) {
    if (p.stroke > 0f) {
        drawPath(p.path, color, style = Stroke(p.stroke + grow, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = mode)
    } else {
        drawPath(p.path, color, style = Fill, blendMode = mode)
        if (grow > 0f) drawPath(p.path, color, style = Stroke(grow, join = StrokeJoin.Round), blendMode = mode)
    }
}
