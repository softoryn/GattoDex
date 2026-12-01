package com.gattodex.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gattodex.app.data.Attributes
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.Dex
import com.gattodex.app.data.Tier
import com.gattodex.app.ui.theme.G
import kotlinx.coroutines.delay
import java.io.File
import java.text.DateFormat
import java.util.Date

fun Tier.c(): Color = Color(color)
fun tierOf(i: Int): Tier = Tier.entries[i.coerceIn(0, Tier.entries.lastIndex)]

/** Rarity-coloured brush; Mythic & Cosmic shimmer. */
@Composable
fun rarityBrush(tier: Tier): Brush {
    if (tier.ordinal < Tier.MYTHIC.ordinal) return Brush.linearGradient(listOf(tier.c(), tier.c()))
    val t = rememberInfiniteTransition(label = "shimmer")
    val shift by t.animateFloat(0f, 1000f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "shift")
    val colors = if (tier == Tier.COSMIC) listOf(Color(0xFF7DF9FF), Color(0xFFB98CFF), Color(0xFFFF5C8A), Color(0xFFFFD27A), Color(0xFF7DF9FF))
    else listOf(Color(0xFFFF5C8A), Color(0xFFFFB547), Color(0xFFFF5C8A))
    return Brush.linearGradient(colors, start = androidx.compose.ui.geometry.Offset(shift, 0f),
        end = androidx.compose.ui.geometry.Offset(shift + 600f, 600f), tileMode = androidx.compose.ui.graphics.TileMode.Mirror)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    cat: CatRecord,
    reveal: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val a = cat.attrs ?: return
    val entry = Dex.get(cat.entryId)
    val tier = a.tier
    // Staged reveal right after a catch; instant when just browsing.
    var shown by rememberSaveable(cat.id) { mutableIntStateOf(if (reveal) 0 else 99) }
    LaunchedEffect(cat.id) {
        while (shown < 8) {
            delay(if (shown == 0) 250 else 330)
            shown++
        }
    }

    Scaffold(
        containerColor = G.Bg,
        topBar = {
            TopAppBar(
                title = { Text(if (reveal) "New catch!" else "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(if (cat.favorite) Icons.Filled.Star else Icons.Filled.StarBorder, "Favorite",
                            tint = if (cat.favorite) G.Gold else G.Muted)
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit", tint = G.Muted) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = G.Bg),
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- photo with rarity frame
            val brush = rarityBrush(tier)
            val pop by animateFloatAsState(if (shown >= 1) 1f else 0.92f, tween(450, easing = FastOutSlowInEasing), label = "pop")
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer { scaleX = pop; scaleY = pop }
                    .drawBehind {
                        drawRoundRect(brush, alpha = 0.35f, cornerRadius = androidx.compose.ui.geometry.CornerRadius(34.dp.toPx()))
                    }
                    .padding(4.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .border(3.dp, brush, RoundedCornerShape(30.dp)),
            ) {
                AsyncImage(File(cat.photo), cat.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (a.cosmic) {
                    Text("✨ COSMIC", style = MaterialTheme.typography.labelSmall, color = Color.Black,
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(50))
                            .background(brush).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }

            // ---- name + rarity + power
            Stage(shown >= 1) {
                Column {
                    Text(cat.name, style = MaterialTheme.typography.headlineMedium, color = G.Text)
                    a.title?.let { Text("“$it”", color = G.Text.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyLarge) }
                    Text("${dexNumber(entry.number)} · ${entry.name}", color = Color(entry.color), style = MaterialTheme.typography.titleSmall)
                    VSpace(10)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tier.label.uppercase(), style = MaterialTheme.typography.labelSmall,
                            color = if (tier.ordinal >= Tier.MYTHIC.ordinal) Color.Black else G.Bg,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(brush).padding(horizontal = 12.dp, vertical = 5.dp))
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("POWER LEVEL", style = MaterialTheme.typography.labelSmall, color = G.Muted)
                            CountUp(a.power, shown >= 1, style = MaterialTheme.typography.headlineSmall, color = tier.c())
                        }
                    }
                }
            }

            // ---- personality
            Stage(shown >= 2) {
                InfoCard {
                    if (a.element != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                            Text("${a.elementEmoji} ${a.element.uppercase()} TYPE", style = MaterialTheme.typography.labelSmall, color = G.Text,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(G.CardHi).padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                    Label("PERSONALITY")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.personality, style = MaterialTheme.typography.titleLarge, color = G.Text, modifier = Modifier.weight(1f))
                        TierTag(tierOf(a.personalityTier))
                    }
                }
            }

            // ---- stats
            Stage(shown >= 3) {
                InfoCard {
                    Label("STATS")
                    a.stats.forEachIndexed { i, v -> StatBar(Attributes.STAT_EMOJI[i], Attributes.STAT_NAMES[i], v, animate = shown >= 3) }
                }
            }

            // ---- quirks
            Stage(shown >= 4) {
                InfoCard {
                    Label("QUIRKS")
                    a.quirks.forEach { q ->
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(tierOf(q.tier).c()))
                            Spacer(Modifier.width(10.dp))
                            Text(q.text, color = G.Text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (q.tier > 0) TierTag(tierOf(q.tier))
                        }
                    }
                }
            }

            // ---- weapon / ability
            Stage(shown >= 5) {
                val w = a.weapon
                if (w == null) {
                    InfoCard {
                        Label("WEAPON")
                        Text("Unarmed. Fights with pure vibes.", color = G.Muted, style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    val wt = tierOf(w.tier)
                    val wb = rarityBrush(wt)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(wt.c().copy(alpha = 0.22f), G.Card)))
                            .border(1.5.dp, wb, RoundedCornerShape(22.dp)).padding(18.dp)
                    ) {
                        Label("WEAPON · ${wt.label.uppercase()}")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.emoji, fontSize = 40.sp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(w.name, style = MaterialTheme.typography.titleLarge, color = G.Text)
                                Text(w.desc, style = MaterialTheme.typography.bodyMedium, color = G.Text.copy(alpha = 0.75f))
                            }
                        }
                        VSpace(8)
                        Text("+${w.power} attack", style = MaterialTheme.typography.labelLarge, color = wt.c(), fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ---- flavour
            Stage(shown >= 6) {
                InfoCard {
                    a.catchphrase?.let {
                        Text("“$it”", style = MaterialTheme.typography.titleMedium, color = G.Gold,
                            modifier = Modifier.padding(bottom = 10.dp))
                    }
                    Fact("Special move", a.move)
                    a.talent?.let { Fact("Hidden talent", it) }
                    a.voice?.let { Fact("Voice", it) }
                    Fact("Arch-nemesis", a.nemesis)
                    Fact("Favorite thing", a.favorite)
                    Fact("Caught", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(cat.caughtAt)))
                }
            }
            VSpace(28)
        }
    }
}

@Composable
private fun Stage(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 6 } + scaleIn(tween(380), initialScale = 0.96f),
    ) { content() }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(G.Card).padding(18.dp)
    ) { content() }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = G.Muted, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
fun TierTag(t: Tier) {
    Text(
        t.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = t.c(),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(t.c().copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(label, color = G.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(120.dp))
        Text(value, color = G.Text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun StatBar(emoji: String, name: String, value: Int, animate: Boolean) {
    val target = if (animate) (value / 100f).coerceIn(0f, 1.5f) else 0f
    val p by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "stat")
    val color = when {
        value > 100 -> Tier.COSMIC.c()
        value >= 90 -> Tier.LEGENDARY.c()
        value >= 75 -> Tier.EPIC.c()
        value >= 55 -> Tier.RARE.c()
        value >= 35 -> Tier.UNCOMMON.c()
        else -> Tier.COMMON.c()
    }
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, modifier = Modifier.width(26.dp))
        Text(name, color = G.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(72.dp))
        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50)).background(G.Bg)) {
            Box(Modifier.fillMaxWidth(p.coerceAtMost(1f)).height(10.dp).clip(RoundedCornerShape(50)).background(color))
        }
        Text("$value", color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(40.dp).padding(start = 10.dp))
    }
}

@Composable
private fun CountUp(target: Int, run: Boolean, style: androidx.compose.ui.text.TextStyle, color: Color) {
    val v by animateFloatAsState(if (run) target.toFloat() else 0f, tween(1100, easing = FastOutSlowInEasing), label = "count")
    Text("%,d".format(v.toInt()), style = style, color = color)
}
