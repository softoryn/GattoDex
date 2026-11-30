package com.gattodex.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.gattodex.app.ui.theme.G
import kotlin.math.roundToInt

/** Shown only when GitHub has a newer GattoDex release. */
@Composable
fun UpdateBanner(state: UpdateState, onClick: () -> Unit) {
    val (title, sub, button) = when (state) {
        is UpdateState.Available -> Triple("Update available", "Version ${state.info.versionName} is ready", "Update")
        is UpdateState.Downloading -> Triple("Downloading update…", "${(state.progress * 100).roundToInt()}%", null)
        is UpdateState.Ready -> Triple("Update downloaded", "Tap Install to finish", "Install")
        is UpdateState.Failed -> Triple("Update failed", state.message, "Retry")
        UpdateState.None -> return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(G.Mint.copy(alpha = 0.12f))
            .border(1.dp, G.Mint.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = G.Mint, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = G.Text)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = G.Muted)
            }
            if (button != null) {
                Button(onClick = onClick, shape = RoundedCornerShape(50)) { Text(button) }
            }
        }
        if (state is UpdateState.Downloading) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = G.Mint,
                trackColor = G.Bg,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}
