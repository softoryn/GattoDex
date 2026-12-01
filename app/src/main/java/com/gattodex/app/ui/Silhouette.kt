package com.gattodex.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.gattodex.app.data.DexEntry
import com.gattodex.app.ui.theme.G

private class Piece(val path: Path, val stroke: Float)

/** Parsed silhouettes, cached for the app's lifetime (tiny: ~120 small paths at most). */
private object SilhouetteCache {
    private val cache = HashMap<Int, List<Piece>>()

    @Synchronized
    fun get(pose: Int, hat: Int): List<Piece> = cache.getOrPut(pose * 16 + hat) {
        (Poses.bodies[pose] + Poses.hats[pose][hat]).map { Piece(PathParser().parsePathString(it.d).toPath(), it.stroke) }
    }
}

/** Every dex number gets its own pose + hat combination (24 poses x 5 variants = 120 unique). */
fun silhouetteFor(entry: DexEntry): Pair<Int, Int> {
    val i = entry.number - 1
    return (i % Poses.COUNT) to ((i / Poses.COUNT) % Poses.HAT_VARIANTS)
}

/** Name of the pose for a locked entry, e.g. "Belly up". */
fun poseName(entry: DexEntry): String = Poses.names[silhouetteFor(entry).first]

/**
 * A black "who's that cat?" silhouette in a funny pose, with a soft rim in [tint]
 * so it reads on the dark theme.
 */
@Composable
fun CatSilhouette(entry: DexEntry, tint: Color, modifier: Modifier = Modifier) {
    val (pose, hat) = silhouetteFor(entry)
    val pieces = remember(pose, hat) { SilhouetteCache.get(pose, hat) }
    val rim = remember(tint) { lerp(G.Card, tint, 0.5f) }
    val body = Color(0xFF050506)
    Canvas(modifier) {
        val scale = minOf(size.width, size.height) / 100f
        val dx = (size.width - 100f * scale) / 2f
        val dy = (size.height - 100f * scale) / 2f
        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            // 1) rim: everything slightly fattened in the tint colour
            for (p in pieces) {
                if (p.stroke > 0f) {
                    drawPath(p.path, rim, style = Stroke(p.stroke + 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    drawPath(p.path, rim, style = Fill)
                    drawPath(p.path, rim, style = Stroke(3f, join = StrokeJoin.Round))
                }
            }
            // 2) the black silhouette on top
            for (p in pieces) {
                if (p.stroke > 0f) {
                    drawPath(p.path, body, style = Stroke(p.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    drawPath(p.path, body, style = Fill)
                }
            }
        }
    }
}
