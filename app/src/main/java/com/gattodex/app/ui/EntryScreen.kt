package com.gattodex.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gattodex.app.R
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.DexEntry
import com.gattodex.app.ui.theme.G
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryScreen(
    entry: DexEntry,
    cats: List<CatRecord>,
    onBack: () -> Unit,
    onCatClick: (CatRecord) -> Unit,
    onToggleFavorite: (CatRecord) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val tint = Color(entry.color)
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    Scaffold(
        containerColor = G.Bg,
        topBar = {
            TopAppBar(
                title = { Text(dexNumber(entry.number), color = tint, style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = G.Bg),
            )
        },
        floatingActionButton = { CatchBar(onCamera, onGallery) },
        floatingActionButtonPosition = FabPosition.Center,
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding(),
                bottom = pad.calculateBottomPadding() + 110.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.32f), G.Card)))
                        .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.headlineMedium, color = G.Text)
                            VSpace(8)
                            HabitatTag(entry.habitat)
                        }
                        val cover = cats.firstOrNull { it.favorite } ?: cats.maxByOrNull { it.caughtAt }
                        if (cover == null) {
                            CatSilhouette(
                                entry, tint,
                                Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(tint.copy(alpha = 0.10f))
                                    .padding(4.dp),
                            )
                        } else {
                            AsyncImage(
                                model = File(cover.photo), contentDescription = cover.name, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)),
                            )
                        }
                    }
                    VSpace(14)
                    Text(entry.blurb, style = MaterialTheme.typography.bodyMedium, color = G.Text.copy(alpha = 0.85f))
                    VSpace(14)
                    Text(
                        if (cats.isEmpty()) "NOT CAUGHT YET · LAST SEEN: ${poseName(entry).uppercase()}" else "CAUGHT: ${cats.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (cats.isEmpty()) G.Muted else tint,
                    )
                }
            }
            if (cats.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "No ${entry.name} in your collection yet. Snap one, or upload a photo!",
                        color = G.Muted,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 4.dp),
                    )
                }
            }
            items(cats, key = { it.id }) { cat ->
                Column(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(G.Card)
                        .clickable { onCatClick(cat) }
                ) {
                    Box {
                        AsyncImage(
                            model = File(cat.photo),
                            contentDescription = cat.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)),
                        )
                        FavoriteButton(cat.favorite, { onToggleFavorite(cat) }, Modifier.align(Alignment.TopEnd).padding(6.dp))
                    }
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            cat.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = G.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                dateFmt.format(Date(cat.caughtAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = G.Muted,
                                modifier = Modifier.weight(1f),
                            )
                            cat.attrs?.let { a ->
                                a.weapon?.let { Text(it.emoji + " ", style = MaterialTheme.typography.bodySmall) }
                                Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(a.tier.c()))
                            }
                        }
                    }
                }
            }
        }
    }
}
