package com.gattodex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gattodex.app.data.Habitat
import com.gattodex.app.ui.theme.G

fun Habitat.tint(): Color = when (this) {
    Habitat.DOMESTIC -> G.Gold
    Habitat.WILD -> G.Mint
    Habitat.MYSTERY -> G.Violet
}

fun dexNumber(n: Int) = "#%03d".format(n)

@Composable
fun HabitatTag(habitat: Habitat, modifier: Modifier = Modifier) {
    val c = habitat.tint()
    Text(
        habitat.label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = c,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Floating "catch" bar: gallery + camera. */
@Composable
fun CatchBar(onCamera: () -> Unit, onGallery: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.navigationBarsPadding().padding(bottom = 12.dp),
        shape = RoundedCornerShape(50),
        color = G.Card,
        shadowElevation = 16.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilledTonalButton(
                onClick = onGallery,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = G.CardHi, contentColor = G.Text),
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Upload")
            }
            Button(
                onClick = onCamera,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
            ) {
                Icon(Icons.Filled.Pets, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Catch", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
fun ColorDot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))


/**
 * Rounded card with two little cat ears on top. The ears live in the top [ear] px of the
 * bounds, so give the content at least that much top padding.
 */
class CatEarShape(
    private val corner: androidx.compose.ui.unit.Dp = 20.dp,
    private val ear: androidx.compose.ui.unit.Dp = 9.dp,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val r = with(density) { corner.toPx() }
        val e = with(density) { ear.toPx() }
        val w = size.width
        val h = size.height
        val earW = (w * 0.17f).coerceAtMost(e * 2.6f)
        val lx = r * 0.85f
        val rx = w - lx - earW
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, e + r)
            quadraticBezierTo(0f, e, r * 0.6f, e)
            lineTo(lx, e)
            // left ear: tip leans outward
            quadraticBezierTo(lx + earW * 0.08f, e * 0.25f, lx + earW * 0.2f, 0f)
            lineTo(lx + earW, e)
            lineTo(rx, e)
            // right ear (mirror)
            lineTo(rx + earW * 0.8f, 0f)
            quadraticBezierTo(rx + earW * 0.92f, e * 0.25f, rx + earW, e)
            lineTo(w - r * 0.6f, e)
            quadraticBezierTo(w, e, w, e + r)
            lineTo(w, h - r)
            quadraticBezierTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticBezierTo(0f, h, 0f, h - r)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

/** Progress as a trail of paw prints. */
@Composable
fun PawTrail(progress: Float, modifier: Modifier = Modifier, paws: Int = 10) {
    val filled = (progress.coerceIn(0f, 1f) * paws).let { if (progress > 0f) kotlin.math.ceil(it).toInt() else 0 }
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        repeat(paws) { i ->
            Icon(
                Icons.Filled.Pets,
                contentDescription = null,
                tint = if (i < filled) G.Accent else G.Outline,
                modifier = Modifier
                    .size(18.dp)
                    .padding(top = if (i % 2 == 0) 0.dp else 6.dp, bottom = if (i % 2 == 0) 6.dp else 0.dp)
                    .graphicsLayer { rotationZ = 90f },
            )
        }
    }
}
