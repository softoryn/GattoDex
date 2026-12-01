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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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

/** Sort order used everywhere cats are listed: dex number, then newest first. */
fun List<CatRecord>.byDexNumber(): List<CatRecord> =
    sortedWith(compareBy<CatRecord> { Dex.get(it.entryId).number }.thenByDescending { it.caughtAt })

@Composable
fun DexScreen(
    cats: List<CatRecord>,
    tab: HomeTab,
    onTab: (HomeTab) -> Unit,
    filter: DexFilter,
    onFilter: (DexFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    catQuery: String,
    onCatQuery: (String) -> Unit,
    onOpenEntry: (String) -> Unit,
    onCatClick: (CatRecord) -> Unit,
    onToggleFavorite: (CatRecord) -> Unit,
    onSettings: () -> Unit,
    update: UpdateState,
    onUpdate: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val byEntry = remember(cats) { cats.groupBy { it.entryId } }
    val favorites = remember(cats) { cats.filter { it.favorite }.byDexNumber() }
    val totalSpecies = Dex.entries.count { it.habitat != Habitat.MYSTERY }
    val caughtSpecies = byEntry.keys.count { Dex.contains(it) && it != Dex.MYSTERY_ID }

    Scaffold(
        containerColor = G.Bg,
        floatingActionButton = { CatchBar(onCamera, onGallery) },
        floatingActionButtonPosition = FabPosition.Center,
    ) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (tab == HomeTab.DEX) 104.dp else 150.dp),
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
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "top") {
                TopHeader(tab, onTab, cats.size, onSettings)
            }
            when (tab) {
                HomeTab.DEX -> dexTab(
                    byEntry, favorites, caughtSpecies, totalSpecies, cats.size,
                    filter, onFilter, query, onQuery, onOpenEntry, onCatClick,
                )
                HomeTab.MY_CATS -> myCatsTab(cats, favorites, catQuery, onCatQuery, onCatClick, onToggleFavorite, onCamera)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ Dex tab
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.dexTab(
    byEntry: Map<String, List<CatRecord>>,
    favorites: List<CatRecord>,
    caught: Int,
    total: Int,
    catCount: Int,
    filter: DexFilter,
    onFilter: (DexFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onOpenEntry: (String) -> Unit,
    onCatClick: (CatRecord) -> Unit,
) {
    val q = query.trim().lowercase()
    val visible = Dex.entries.filter {
        (q.isEmpty() || it.name.lowercase().contains(q) || dexNumber(it.number).contains(q)) && when (filter) {
            DexFilter.ALL -> it.habitat != Habitat.MYSTERY || byEntry.containsKey(it.id)
            DexFilter.CAUGHT -> byEntry.containsKey(it.id)
            DexFilter.DOMESTIC -> it.habitat == Habitat.DOMESTIC
            DexFilter.WILD -> it.habitat == Habitat.WILD
        }
    }
    item(span = { GridItemSpan(maxLineSpan) }, contentType = "progress") {
        ProgressCard(caught, total, catCount)
    }
    if (favorites.isNotEmpty() && q.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }, contentType = "favs") {
            Column {
                SectionTitle("★  Favorites", "${favorites.size}")
                VSpace(8)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favorites, key = { it.id }) { cat -> FavoriteChipCard(cat, onClick = { onCatClick(cat) }) }
                }
            }
        }
    }
    item(span = { GridItemSpan(maxLineSpan) }, contentType = "search") {
        Column {
            SearchField(query, onQuery, "Search $total cats")
            VSpace(10)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DexFilter.entries.forEach { f ->
                    FilterChip(
                        selected = f == filter,
                        onClick = { onFilter(f) },
                        label = { Text(f.label) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = G.Card, labelColor = G.Muted,
                            selectedContainerColor = G.Accent, selectedLabelColor = G.OnAccent,
                        ),
                        border = null,
                    )
                }
            }
        }
    }
    items(visible, key = { "entry-" + it.id }, contentType = { "card" }) { entry ->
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

// ------------------------------------------------------------------------------------------ My Cats tab
private fun androidx.compose.foundation.lazy.grid.LazyGridScope.myCatsTab(
    cats: List<CatRecord>,
    favorites: List<CatRecord>,
    query: String,
    onQuery: (String) -> Unit,
    onCatClick: (CatRecord) -> Unit,
    onToggleFavorite: (CatRecord) -> Unit,
    onCamera: () -> Unit,
) {
    if (cats.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painterResource(R.drawable.ic_cat_silhouette), contentDescription = null,
                    colorFilter = ColorFilter.tint(G.Accent.copy(alpha = 0.25f)), modifier = Modifier.size(96.dp),
                )
                VSpace(12)
                Text("No cats yet", style = MaterialTheme.typography.titleLarge, color = G.Text)
                VSpace(6)
                Text("Every cat you catch shows up here. Tap Catch! to snap your first one.", color = G.Muted)
            }
        }
        return
    }
    val q = query.trim().lowercase()
    val all = cats.byDexNumber().filter {
        q.isEmpty() || it.name.lowercase().contains(q) || Dex.get(it.entryId).name.lowercase().contains(q) ||
            dexNumber(Dex.get(it.entryId).number).contains(q)
    }
    val favs = favorites.filter { f -> all.any { it.id == f.id } }

    item(span = { GridItemSpan(maxLineSpan) }, contentType = "search") {
        SearchField(query, onQuery, "Search your ${cats.size} cats by name or type")
    }
    if (favs.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }, contentType = "title") { SectionTitle("★  Favorites", "${favs.size}") }
        items(favs, key = { "fav-" + it.id }, contentType = { "cat" }) { cat ->
            CatCard(cat, onClick = { onCatClick(cat) }, onToggleFavorite = { onToggleFavorite(cat) })
        }
    }
    item(span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
        SectionTitle("All cats · by dex number", "${all.size}")
    }
    items(all, key = { "all-" + it.id }, contentType = { "cat" }) { cat ->
        CatCard(cat, onClick = { onCatClick(cat) }, onToggleFavorite = { onToggleFavorite(cat) })
    }
    if (all.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("No cats match \"$query\"", color = G.Muted, modifier = Modifier.padding(vertical = 24.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------ pieces
@Composable
private fun TopHeader(tab: HomeTab, onTab: (HomeTab) -> Unit, catCount: Int, onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(52.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("GattoDex", style = MaterialTheme.typography.headlineMedium, color = G.Text)
                Text("Gotta pet 'em all", style = MaterialTheme.typography.bodyMedium, color = G.Muted)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = G.Muted)
            }
        }
        VSpace(16)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(G.Card)
                .padding(4.dp)
        ) {
            TabPill("Dex", tab == HomeTab.DEX, Modifier.weight(1f)) { onTab(HomeTab.DEX) }
            TabPill("My Cats · $catCount", tab == HomeTab.MY_CATS, Modifier.weight(1f)) { onTab(HomeTab.MY_CATS) }
        }
    }
}

@Composable
private fun TabPill(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) G.Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) G.OnAccent else G.Muted)
    }
}

@Composable
private fun ProgressCard(caught: Int, total: Int, catCount: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(G.AccentDeep, G.Card)))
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
        VSpace(14)
        PawTrail(if (total == 0) 0f else caught / total.toFloat(), Modifier.fillMaxWidth())
    }
}

@Composable
private fun SectionTitle(title: String, count: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = G.Text)
        Spacer(Modifier.width(8.dp))
        Text(count, style = MaterialTheme.typography.labelSmall, color = G.Muted)
    }
}

@Composable
private fun SearchField(value: String, onValue: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            if (value.isNotEmpty()) IconButton(onClick = { onValue("") }) { Icon(Icons.Filled.Close, "Clear") }
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = G.Card, unfocusedContainerColor = G.Card,
            focusedBorderColor = G.Accent, unfocusedBorderColor = G.Outline,
        ),
    )
}

@Composable
private fun FavoriteChipCard(cat: CatRecord, onClick: () -> Unit) {
    val e = Dex.get(cat.entryId)
    Column(
        Modifier
            .width(112.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(G.Card)
            .border(1.dp, rarityBorder(cat), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(6.dp)
    ) {
        AsyncImage(
            model = File(cat.photo), contentDescription = cat.name, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(13.dp)),
        )
        VSpace(6)
        Text(cat.name, style = MaterialTheme.typography.labelLarge, color = G.Text, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        Text(dexNumber(e.number), style = MaterialTheme.typography.labelSmall, color = Color(e.color),
            modifier = Modifier.padding(horizontal = 2.dp))
    }
}

/** A single caught cat: photo, favorite star, name and its dex number/type. */
@Composable
fun CatCard(cat: CatRecord, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    val e = Dex.get(cat.entryId)
    val shape = remember { CatEarShape(corner = 20.dp, ear = 12.dp) }
    Column(
        Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(e.color).copy(alpha = 0.18f), G.Card)))
            .border(if ((cat.attrs?.rarity ?: 0) >= 2) 1.5.dp else 1.dp, rarityBorder(cat), shape)
            .clickable(onClick = onClick)
            .padding(top = 18.dp, start = 6.dp, end = 6.dp)
    ) {
        Box {
            AsyncImage(
                model = File(cat.photo), contentDescription = cat.name, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)),
            )
            FavoriteButton(cat.favorite, onToggleFavorite, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
            Text(cat.name, style = MaterialTheme.typography.titleSmall, color = G.Text, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            Text("${dexNumber(e.number)} · ${e.name}", style = MaterialTheme.typography.bodySmall,
                color = Color(e.color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            cat.attrs?.let { a ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    TierTag(a.tier)
                    a.weapon?.let { Text("  ${it.emoji}", style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.weight(1f))
                    Text("⚡${a.power}", style = MaterialTheme.typography.labelMedium, color = G.Muted)
                }
            }
        }
    }
}

@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
            tint = if (favorite) G.Gold else Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DexCard(entry: DexEntry, cats: List<CatRecord>?, onClick: () -> Unit) {
    val caught = !cats.isNullOrEmpty()
    // Show a favorite cat's photo if there is one, otherwise the newest catch.
    val cover = cats?.filter { it.favorite }?.maxByOrNull { it.caughtAt } ?: cats?.maxByOrNull { it.caughtAt }
    val hasFavorite = cats?.any { it.favorite } == true
    val tint = Color(entry.color)
    val shape = remember { CatEarShape(corner = 18.dp, ear = 11.dp) }
    Column(
        Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = if (caught) 0.26f else 0.05f), G.Card)))
            .border(1.dp, if (caught) tint.copy(alpha = 0.5f) else G.Outline, shape)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 19.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (cover != null) G.Bg else tint.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(
                    model = File(cover.photo),
                    contentDescription = cover.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CatSilhouette(entry, tint, Modifier.fillMaxSize().padding(3.dp))
            }
            if (hasFavorite) {
                Icon(
                    Icons.Filled.Star, contentDescription = "Has a favorite",
                    tint = G.Gold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(3.dp)
                        .size(14.dp),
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


/** Border colour for a caught cat: its rarity (Common cats get a quiet outline). */
fun rarityBorder(cat: CatRecord): Color {
    val t = cat.attrs?.tier ?: return G.Outline
    return if (t.ordinal == 0) (if (cat.favorite) G.Gold.copy(alpha = 0.5f) else G.Outline) else t.c().copy(alpha = 0.75f)
}
