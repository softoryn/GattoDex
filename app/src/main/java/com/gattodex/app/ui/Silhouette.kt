package com.gattodex.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.gattodex.app.data.DexEntry

private class Prepared(val paths: List<Path>, val bounds: FloatArray, val mirror: Boolean)

/** Parsed silhouettes, cached for the app's lifetime. */
private object SilhouetteCache {
    private val cache = HashMap<String, Prepared>()

    @Synchronized
    fun get(entry: DexEntry): Prepared = cache.getOrPut(entry.id) {
        val s = Silhouettes.get(entry.id)
        Prepared(s.parts.map { PathParser().parsePathString(it.d).toPath() }, s.bounds, s.mirror)
    }
}

/** Name of the pose for a locked entry, e.g. "Sitting pretty". */
fun poseName(entry: DexEntry): String = Silhouettes.get(entry.id).pose

private val Ink = Color(0xFF040405)

/**
 * A solid black "who's that cat?" silhouette (realistic pose + breed-shaped ears, tail, build),
 * centred in its box on a soft spotlight of [tint].
 */
@Composable
fun CatSilhouette(entry: DexEntry, tint: Color, modifier: Modifier = Modifier) {
    val prepared = remember(entry.id) { SilhouetteCache.get(entry) }
    val glow = remember(tint) {
        listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f), Color.Transparent)
    }
    Canvas(modifier) {
        drawRect(
            Brush.radialGradient(glow, center = Offset(size.width / 2, size.height * 0.55f), radius = size.maxDimension * 0.62f)
        )
        val b = prepared.bounds
        val bw = b[2] - b[0]
        val bh = b[3] - b[1]
        val scale = minOf(size.width * 0.86f / bw, size.height * 0.86f / bh)
        val dx = (size.width - bw * scale) / 2f - b[0] * scale
        val dy = (size.height - bh * scale) / 2f - b[1] * scale
        withTransform({
            if (prepared.mirror) scale(-1f, 1f, pivot = Offset(size.width / 2f, size.height / 2f))
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            prepared.paths.forEach { drawPath(it, Ink) }
        }
    }
}
