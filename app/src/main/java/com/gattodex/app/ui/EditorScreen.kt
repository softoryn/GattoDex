package com.gattodex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gattodex.app.data.Dex
import com.gattodex.app.names.NameStyle
import com.gattodex.app.ui.theme.G
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    draft: Draft,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onEntry: (String) -> Unit,
    onStyle: (NameStyle) -> Unit,
    onReroll: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val entry = Dex.get(draft.entryId)
    val tint = Color(entry.color)

    Scaffold(
        containerColor = G.Bg,
        topBar = {
            TopAppBar(
                title = { Text(if (draft.isNew) "New catch!" else "Edit cat") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (draft.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                            if (draft.favorite) "Remove from favorites" else "Add to favorites",
                            tint = if (draft.favorite) G.Gold else G.Muted,
                        )
                    }
                    if (!draft.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, "Release cat", tint = G.Muted)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = G.Bg),
            )
        },
        bottomBar = {
            Box(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                Button(
                    onClick = onSave,
                    enabled = !draft.analyzing && draft.photo != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(vertical = 16.dp),
                ) {
                    Icon(Icons.Filled.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (draft.isNew) "Catch & reveal 🎲" else "Save changes", style = MaterialTheme.typography.titleSmall)
                }
            }
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Photo
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(G.Card)
                    .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                draft.photo?.let {
                    AsyncImage(
                        model = File(it), contentDescription = draft.name,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                }
                if (draft.analyzing) {
                    Box(Modifier.fillMaxSize().background(G.Bg.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = G.Accent)
                            VSpace(12)
                            Text("Analyzing whiskers…", color = G.Text)
                        }
                    }
                }
            }

            VSpace(14)
            DetectionBanner(draft)
            if (!draft.analyzing && draft.alternatives.isNotEmpty()) {
                VSpace(10)
                Text("Could also be", style = MaterialTheme.typography.bodySmall, color = G.Muted, modifier = Modifier.padding(start = 4.dp))
                VSpace(6)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.alternatives.forEach { (id, p) ->
                        val e = Dex.get(id)
                        FilterChip(
                            selected = draft.entryId == id,
                            onClick = { onEntry(id) },
                            label = { Text("${e.name} · ${(p * 100).roundToInt().coerceAtLeast(1)}%") },
                            leadingIcon = { ColorDot(Color(e.color), 8) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = G.Card, labelColor = G.Text,
                                selectedContainerColor = G.Accent.copy(alpha = 0.25f), selectedLabelColor = G.Text,
                            ),
                            border = null,
                        )
                    }
                }
            }

            // Type
            VSpace(20)
            SectionLabel("CAT TYPE")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(G.Card)
                    .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .clickable(enabled = !draft.analyzing) { showPicker = true }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dexNumber(entry.number), style = MaterialTheme.typography.labelSmall, color = tint)
                Spacer(Modifier.width(12.dp))
                Text(entry.name, style = MaterialTheme.typography.titleMedium, color = G.Text, modifier = Modifier.weight(1f))
                HabitatTag(entry.habitat)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Edit, "Change type", tint = G.Muted, modifier = Modifier.size(18.dp))
            }

            // Name
            VSpace(20)
            SectionLabel("NAME")
            OutlinedTextField(
                value = draft.name,
                onValueChange = onName,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text("Give your cat a name") },
                trailingIcon = {
                    IconButton(onClick = onReroll) { Icon(Icons.Filled.Casino, "Generate name", tint = G.Gold) }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = G.Card,
                    unfocusedContainerColor = G.Card,
                    focusedBorderColor = G.Accent,
                    unfocusedBorderColor = G.Outline,
                ),
            )
            VSpace(12)
            Text("Name generator", style = MaterialTheme.typography.bodySmall, color = G.Muted)
            VSpace(6)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NameStyle.entries.forEach { s ->
                    FilterChip(
                        selected = s == draft.style,
                        onClick = { onStyle(s) },
                        label = { Text("${s.emoji}  ${s.label}") },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = G.Card,
                            labelColor = G.Text,
                            selectedContainerColor = G.Gold,
                            selectedLabelColor = Color(0xFF241A00),
                        ),
                        border = null,
                    )
                }
            }
            VSpace(4)
            TextButton(onClick = onReroll) {
                Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp), tint = G.Gold)
                Spacer(Modifier.width(6.dp))
                Text("Another ${draft.style.label.lowercase()} name", color = G.Gold)
            }
            VSpace(24)
        }
    }

    if (showPicker) {
        TypePickerSheet(
            selected = draft.entryId,
            detected = draft.autoEntryId,
            onPick = { onEntry(it); showPicker = false },
            onDismiss = { showPicker = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Release ${draft.name}?") },
            text = { Text("This removes the cat and its photo from your GattoDex.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Release", color = G.Accent) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
            containerColor = G.CardHi,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = G.Muted, modifier = Modifier.padding(bottom = 8.dp, start = 4.dp))
}

@Composable
private fun DetectionBanner(draft: Draft) {
    val (title, sub, color) = when {
        draft.analyzing -> Triple("Scanning…", "Running the cat detector on your phone", G.Muted)
        draft.autoEntryId == null || draft.autoEntryId == Dex.MYSTERY_ID ->
            Triple("Couldn't identify this one", "Pick the type below — or keep it as a Mystery Cat", G.Violet)
        else -> {
            val e = Dex.get(draft.autoEntryId)
            val pct = (draft.confidence * 100).roundToInt().coerceIn(1, 99)
            val manual = draft.entryId != draft.autoEntryId
            Triple(
                "Detected: ${e.name} · $pct%",
                if (manual) "You overrode it with ${Dex.get(draft.entryId).name}" else "Wrong? Tap the type below to fix it",
                Color(e.color),
            )
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ColorDot(color, 12)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = G.Text)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = G.Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypePickerSheet(
    selected: String,
    detected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val list = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) Dex.entries
        else Dex.entries.filter { it.name.lowercase().contains(q) || it.habitat.label.lowercase().contains(q) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = G.Surface,
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Choose cat type", style = MaterialTheme.typography.titleLarge, color = G.Text)
            VSpace(12)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Search breeds & species") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = G.Card, unfocusedContainerColor = G.Card,
                    focusedBorderColor = G.Accent, unfocusedBorderColor = G.Outline,
                ),
            )
            VSpace(8)
        }
        LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 32.dp)) {
            items(list, key = { it.id }) { e ->
                val isSel = e.id == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSel) G.Accent.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { onPick(e.id) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ColorDot(Color(e.color), 12)
                    Spacer(Modifier.width(12.dp))
                    Text(dexNumber(e.number), style = MaterialTheme.typography.labelSmall, color = G.Muted)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        e.name,
                        color = G.Text,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    if (e.id == detected && detected != Dex.MYSTERY_ID) {
                        Text("AI PICK", style = MaterialTheme.typography.labelSmall, color = G.Gold)
                        Spacer(Modifier.width(8.dp))
                    }
                    HabitatTag(e.habitat)
                    if (isSel) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Check, null, tint = G.Accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
