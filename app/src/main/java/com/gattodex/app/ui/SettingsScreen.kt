package com.gattodex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.gattodex.app.ui.theme.G
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    catCount: Int,
    favoriteCount: Int,
    lastBackupAt: Long,
    busy: Boolean,
    versionName: String,
    checkingUpdates: Boolean,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onCheckUpdates: () -> Unit,
) {
    Scaffold(
        containerColor = G.Bg,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = G.Bg),
            )
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- Backup
            SettingsCard(
                icon = Icons.Filled.CloudUpload,
                tint = G.Gold,
                title = "Backup & restore",
                body = buildString {
                    append("Save all $catCount cats")
                    if (favoriteCount > 0) append(" (incl. $favoriteCount favorites)")
                    append(" and their photos into one file. Keep it in Drive, Downloads or anywhere safe. ")
                    append("Restoring adds cats back without removing any you already have.")
                },
                footer = if (lastBackupAt > 0)
                    "Last backup: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastBackupAt))
                else "No backup yet",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onExport,
                        enabled = !busy && catCount > 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 14.dp),
                    ) {
                        Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Back up")
                    }
                    FilledTonalButton(
                        onClick = onImport,
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = G.CardHi, contentColor = G.Text),
                    ) {
                        Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restore")
                    }
                }
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = G.Gold, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Working on it…", color = G.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // ---- Updates
            SettingsCard(
                icon = Icons.Filled.SystemUpdate,
                tint = G.Mint,
                title = "App updates",
                body = "GattoDex checks for new versions each time it opens. Updates install over the app and keep all your cats.",
                footer = "Installed version: v$versionName",
            ) {
                FilledTonalButton(
                    onClick = onCheckUpdates,
                    enabled = !checkingUpdates,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = G.CardHi, contentColor = G.Text),
                ) {
                    if (checkingUpdates) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = G.Mint, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Check for updates")
                }
            }

            // ---- About
            SettingsCard(
                icon = Icons.Filled.Info,
                tint = G.Violet,
                title = "About",
                body = "Cat recognition runs entirely on your phone — photos never leave the device. " +
                    "Your cats are stored privately in the app.",
                footer = null,
            ) {}
            VSpace(24)
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String,
    footer: String?,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(G.Card)
            .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = G.Text)
        }
        VSpace(8)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = G.Text.copy(alpha = 0.8f))
        if (footer != null) {
            VSpace(8)
            Text(footer, style = MaterialTheme.typography.bodySmall, color = G.Muted)
        }
        VSpace(14)
        content()
    }
}
