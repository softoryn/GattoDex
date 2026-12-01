package com.gattodex.app

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gattodex.app.data.Backup
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.Dex
import com.gattodex.app.ui.DexScreen
import com.gattodex.app.ui.EditorScreen
import com.gattodex.app.ui.EntryScreen
import com.gattodex.app.ui.GattoViewModel
import com.gattodex.app.ui.HomeTab
import com.gattodex.app.ui.ProfileScreen
import com.gattodex.app.ui.SettingsScreen
import com.gattodex.app.ui.Screen
import com.gattodex.app.ui.theme.GattoTheme
import com.gattodex.app.util.ImageUtils

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { GattoTheme { GattoApp() } }
    }
}

@Composable
private fun GattoApp(vm: GattoViewModel = viewModel()) {
    val context = LocalContext.current
    val cats by vm.cats.collectAsStateWithLifecycle()
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) vm.onImage(Uri.parse(uri))
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onImage(uri)
    }
    val onCamera: () -> Unit = remember {
        {
            val uri = ImageUtils.newCameraUri(context)
            pendingCameraUri = uri.toString()
            try {
                takePicture.launch(uri)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val onGallery: () -> Unit = remember {
        { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(uri)
    }

    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    BackHandler(enabled = vm.stack.size == 1 && vm.tab == HomeTab.MY_CATS) { vm.tab = HomeTab.DEX }

    AnimatedContent(
        targetState = vm.current,
        transitionSpec = {
            (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f)) togetherWith fadeOut(tween(150))
        },
        label = "screen",
    ) { screen ->
        when (screen) {
            Screen.Dex -> DexScreen(
                cats = cats,
                tab = vm.tab,
                onTab = { vm.tab = it },
                filter = vm.filter,
                onFilter = { vm.filter = it },
                query = vm.query,
                onQuery = { vm.query = it },
                catQuery = vm.catQuery,
                onCatQuery = { vm.catQuery = it },
                onOpenEntry = vm::openEntry,
                onCatClick = vm::openProfile,
                onToggleFavorite = vm::toggleFavorite,
                onSettings = vm::openSettings,
                update = vm.update,
                onUpdate = vm::onUpdateClick,
                onCamera = onCamera,
                onGallery = onGallery,
            )
            is Screen.Entry -> EntryScreen(
                entry = Dex.get(screen.entryId),
                cats = cats.filter { it.entryId == screen.entryId }
                    .sortedWith(compareByDescending<CatRecord> { it.favorite }.thenByDescending { it.caughtAt }),
                onBack = vm::back,
                onCatClick = vm::openProfile,
                onToggleFavorite = vm::toggleFavorite,
                onCamera = onCamera,
                onGallery = onGallery,
            )
            Screen.Edit -> vm.draft?.let { d ->
                EditorScreen(
                    draft = d,
                    onBack = vm::back,
                    onName = vm::setName,
                    onEntry = vm::setEntry,
                    onStyle = vm::setStyle,
                    onReroll = vm::rerollName,
                    onSave = vm::save,
                    onDelete = vm::deleteCurrent,
                    onToggleFavorite = vm::toggleDraftFavorite,
                )
            }
            is Screen.Profile -> {
                val cat = cats.firstOrNull { it.id == screen.catId }
                if (cat == null) {
                    androidx.compose.runtime.LaunchedEffect(screen) { vm.back() }
                } else {
                    ProfileScreen(
                        cat = cat,
                        reveal = screen.reveal,
                        onBack = vm::back,
                        onEdit = { vm.editCat(cat) },
                        onToggleFavorite = { vm.toggleFavorite(cat) },
                    )
                }
            }
            Screen.Settings -> SettingsScreen(
                catCount = cats.size,
                favoriteCount = cats.count { it.favorite },
                lastBackupAt = vm.lastBackupAt,
                busy = vm.backupBusy,
                versionName = vm.versionName,
                checkingUpdates = vm.checkingUpdates,
                onBack = vm::back,
                onExport = { exportBackup.launch(Backup.suggestedFileName()) },
                onImport = { importBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
                onCheckUpdates = vm::checkForUpdates,
            )
        }
    }
}
