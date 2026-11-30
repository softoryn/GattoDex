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
import com.gattodex.app.data.Dex
import com.gattodex.app.ui.DexScreen
import com.gattodex.app.ui.EditorScreen
import com.gattodex.app.ui.EntryScreen
import com.gattodex.app.ui.GattoViewModel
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

    BackHandler(enabled = vm.stack.size > 1) { vm.back() }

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
                filter = vm.filter,
                onFilter = { vm.filter = it },
                query = vm.query,
                onQuery = { vm.query = it },
                onOpenEntry = vm::openEntry,
                update = vm.update,
                onUpdate = vm::onUpdateClick,
                onCamera = onCamera,
                onGallery = onGallery,
            )
            is Screen.Entry -> EntryScreen(
                entry = Dex.get(screen.entryId),
                cats = cats.filter { it.entryId == screen.entryId },
                onBack = vm::back,
                onCatClick = vm::editCat,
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
                )
            }
        }
    }
}
