package com.gattodex.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.FabPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gattodex.app.R
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.Dex
import com.gattodex.app.data.DexEntry
import com.gattodex.app.data.Habitat
import com.gattodex.app.ui.theme.G
import java.io.File

@Composable
fun DexScreen(
    cats: List<CatRecord>,
    filter: DexFilter,
    onFilter: (DexFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onOpenEntry: (String) -> Unit,
    update: UpdateState,
    onUpdate: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val byEntry = remember(cats) { cats.groupBy { it.entryId } }
    val visible = remember(filter, byEntry, query) {
        val q = query.trim().lowercase()
        Dex.entries.filter {
            (q.isEmpty() || it.name.lowercase().contains(q) || dexNumber(it.number).contains(q)) && when (filter) {
                DexFilter.ALL -> it.habitat != Habitat.MYSTERY || byEntry.containsKey(it.id)
                DexFilter.CAUGHT -> byEntry.containsKey(it.id)
                DexFilter.DOMESTIC -> it.habitat == Habitat.DOMESTIC
                DexFilter.WILD -> it.habitat == Habitat.WILD
            }
        }
    }
    val totalSpecies = Dex.entries.count { it.habitat != Habitat.MYSTERY }
    val caughtSpecies = byEntry.keys.count { Dex.contains(it) && it != Dex.MYSTERY_ID }

    Scaffold(
        containerColor = G.Bg,
        floatingActionButton = { CatchBar(onCamera, onGallery) },
        floatingActionButtonPosition = FabPosition.Center,
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 110.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (update !is UpdateState.None) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "update") {
                    UpdateBanner(update, onUpdate)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                DexHeader(caughtSpecies, totalSpecies, cats.size, filter, onFilter, query, onQuery)
            }
            items(visible, key = { it.id }, contentType = { "card" }) { entry ->
                DexCard(entry, byEntry[entry.id], onClick = { onOpenEntry(entry.id) })
            }
            if (visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (query.isNotBlank()) "No cats match \"$query\"" else "Nothing caught yet. Point your camera at a cat!",
                        color = G.Muted,
                        modifier = Modifier.padding(vertical = 40.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DexHeader(
    caught: Int,
    total: Int,
    catCount: Int,
    filter: DexFilter,
    onFilter: (DexFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(52.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("GattoDex", style = MaterialTheme.typography.headlineMedium, color = G.Text)
                Text("Gotta pet 'em all", style = MaterialTheme.typography.bodyMedium, color = G.Muted)
            }
        }
        VSpace(18)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2A1420), G.Card)))
                .border(1.dp, G.Accent.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$caught", style = MaterialTheme.typography.headlineLarge, color = G.Text)
                Text(" / $total species", style = MaterialTheme.typography.titleMedium, color = G.Muted,
                    modifier = Modifier.padding(bottom = 4.dp))
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("$catCount", style = MaterialTheme.typography.titleLarge, color = G.Gold)
                    Text("cats caught", style = MaterialTheme.typography.labelSmall, color = G.Muted)
                }
            }
            VSpace(12)
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else caught / total.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                color = G.Accent,
                trackColor = G.Bg,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
        VSpace(14)
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            placeholder = { Text("Search ${total} cats") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, "Clear") }
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = G.Card, unfocusedContainerColor = G.Card,
                focusedBorderColor = G.Accent, unfocusedBorderColor = G.Outline,
            ),
        )
        VSpace(10)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DexFilter.entries.forEach { f ->
                FilterChip(
                    selected = f == filter,
                    onClick = { onFilter(f) },
                    label = { Text(f.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = G.Card,
                        labelColor = G.Muted,
                        selectedContainerColor = G.Accent,
                        selectedLabelColor = Color.White,
                    ),
                    border = null,
                )
            }
        }
        VSpace(2)
    }
}

@Composable
private fun DexCard(entry: DexEntry, cats: List<CatRecord>?, onClick: () -> Unit) {
    val caught = !cats.isNullOrEmpty()
    val latest = cats?.maxByOrNull { it.caughtAt }
    val tint = Color(entry.color)
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = if (caught) 0.30f else 0.07f), G.Card)))
            .border(1.dp, if (caught) tint.copy(alpha = 0.45f) else G.Outline, shape)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(G.Bg.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            if (latest != null) {
                AsyncImage(
                    model = File(latest.photo),
                    contentDescription = latest.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    painterResource(R.drawable.ic_cat_silhouette),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(tint.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxSize(0.55f),
                )
            }
            val count = cats?.size ?: 0
            if (count > 1) {
                Text(
                    "×$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        VSpace(8)
        Text(
            dexNumber(entry.number),
            style = MaterialTheme.typography.labelSmall,
            color = if (caught) tint else G.Muted.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            entry.name,
            style = MaterialTheme.typography.titleSmall,
            color = if (caught) G.Text else G.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}
