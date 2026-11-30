package com.gattodex.app.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.CatRepository
import com.gattodex.app.data.Dex
import com.gattodex.app.ml.CatClassifier
import com.gattodex.app.names.NameGenerator
import com.gattodex.app.names.NameStyle
import com.gattodex.app.update.UpdateInfo
import com.gattodex.app.update.Updater
import com.gattodex.app.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface Screen {
    data object Dex : Screen
    data class Entry(val entryId: String) : Screen
    data object Edit : Screen
}

sealed interface UpdateState {
    data object None : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val info: UpdateInfo, val message: String) : UpdateState
}

enum class DexFilter(val label: String) { ALL("All"), CAUGHT("Caught"), DOMESTIC("Domestic"), WILD("Wild") }

data class Draft(
    val key: String = UUID.randomUUID().toString(),
    val catId: String?,
    val photo: String?,
    val name: String,
    val entryId: String,
    val autoEntryId: String?,
    val confidence: Float,
    val analyzing: Boolean,
    val isNew: Boolean,
    val style: NameStyle,
    val caughtAt: Long = System.currentTimeMillis(),
    val alternatives: List<Pair<String, Float>> = emptyList(),
)

class GattoViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repo = CatRepository(app)
    private val classifier = CatClassifier(app)

    val cats: StateFlow<List<CatRecord>> = repo.cats
    val stack = mutableStateListOf<Screen>(Screen.Dex)

    var draft by mutableStateOf<Draft?>(null)
        private set
    var filter by mutableStateOf(DexFilter.ALL)
    var query by mutableStateOf("")
    var update by mutableStateOf<UpdateState>(UpdateState.None)
        private set

    init {
        viewModelScope.launch { repo.load() }
        // Load the model in the background so the first scan is instant.
        viewModelScope.launch(Dispatchers.Default) { classifier.warmUp() }
        // Quietly look for a newer release; the banner only appears if one exists.
        viewModelScope.launch {
            runCatching { Updater.check(app) }.getOrNull()?.let { update = UpdateState.Available(it) }
        }
    }

    fun onUpdateClick() {
        when (val s = update) {
            is UpdateState.Available -> downloadUpdate(s.info)
            is UpdateState.Failed -> downloadUpdate(s.info)
            is UpdateState.Ready -> installUpdate(s)
            else -> Unit
        }
    }

    private fun downloadUpdate(info: UpdateInfo) {
        update = UpdateState.Downloading(info, 0f)
        viewModelScope.launch {
            runCatching { Updater.download(app, info) { p -> update = UpdateState.Downloading(info, p) } }
                .onSuccess { file ->
                    val ready = UpdateState.Ready(info, file)
                    update = ready
                    installUpdate(ready)
                }
                .onFailure { update = UpdateState.Failed(info, it.message ?: "Download failed") }
        }
    }

    private fun installUpdate(s: UpdateState.Ready) {
        if (!Updater.canInstall(app)) {
            Toast.makeText(app, "Allow GattoDex to install updates, then come back and tap Install", Toast.LENGTH_LONG).show()
            Updater.openInstallPermissionSettings(app)
            return
        }
        runCatching { Updater.install(app, s.file) }
            .onFailure { update = UpdateState.Failed(s.info, "Couldn't open the installer") }
    }

    val current: Screen get() = stack.last()

    fun openEntry(entryId: String) {
        stack.add(Screen.Entry(entryId))
    }

    fun back() {
        if (stack.size <= 1) return
        val top = stack.removeAt(stack.lastIndex)
        if (top is Screen.Edit) discardDraft()
    }

    private fun discardDraft() {
        val d = draft ?: return
        draft = null
        if (d.isNew && d.photo != null) {
            viewModelScope.launch(Dispatchers.IO) { File(d.photo).delete() }
        }
    }

    fun onImage(uri: Uri) {
        val style = NameStyle.entries.random()
        val d = Draft(
            catId = null, photo = null, name = NameGenerator.generate(style),
            entryId = Dex.MYSTERY_ID, autoEntryId = null, confidence = 0f,
            analyzing = true, isNew = true, style = style,
        )
        draft = d
        if (current !is Screen.Edit) stack.add(Screen.Edit)

        viewModelScope.launch {
            val imported = runCatching {
                withContext(Dispatchers.IO) { ImageUtils.importImage(app, uri) }
            }.getOrElse {
                if (draft?.key == d.key) back()
                Toast.makeText(app, "Couldn't open that image 😿", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val prediction = withContext(Dispatchers.Default) {
                try { classifier.classify(imported.bitmap) } finally { imported.bitmap.recycle() }
            }
            val now = draft
            if (now == null || now.key != d.key) {
                // User backed out while we were scanning.
                withContext(Dispatchers.IO) { imported.file.delete() }
                return@launch
            }
            draft = now.copy(
                photo = imported.file.absolutePath,
                entryId = prediction?.entryId ?: Dex.MYSTERY_ID,
                autoEntryId = prediction?.entryId,
                confidence = prediction?.confidence ?: 0f,
                alternatives = prediction?.alternatives.orEmpty(),
                analyzing = false,
            )
        }
    }

    fun editCat(cat: CatRecord) {
        draft = Draft(
            catId = cat.id, photo = cat.photo, name = cat.name, entryId = cat.entryId,
            autoEntryId = cat.autoEntryId, confidence = cat.confidence, analyzing = false,
            isNew = false, style = NameStyle.FUNNY, caughtAt = cat.caughtAt,
        )
        stack.add(Screen.Edit)
    }

    fun setName(name: String) { draft = draft?.copy(name = name) }
    fun setEntry(entryId: String) { draft = draft?.copy(entryId = entryId) }
    fun setStyle(style: NameStyle) {
        draft = draft?.copy(style = style, name = NameGenerator.generate(style))
    }
    fun rerollName() {
        val d = draft ?: return
        var next: String
        var tries = 0
        do { next = NameGenerator.generate(d.style); tries++ } while (next == d.name && tries < 5)
        draft = d.copy(name = next)
    }

    fun save() {
        val d = draft ?: return
        val photo = d.photo ?: return
        val cat = CatRecord(
            id = d.catId ?: UUID.randomUUID().toString(),
            name = d.name.trim().ifEmpty { NameGenerator.generate(d.style) },
            entryId = d.entryId,
            photo = photo,
            caughtAt = d.caughtAt,
            autoEntryId = d.autoEntryId,
            confidence = d.confidence,
        )
        viewModelScope.launch { repo.upsert(cat) }
        draft = null
        stack.removeAt(stack.lastIndex) // leave the editor without deleting the photo
        if (d.isNew) {
            val top = current
            if (!(top is Screen.Entry && top.entryId == cat.entryId)) stack.add(Screen.Entry(cat.entryId))
            val e = Dex.get(cat.entryId)
            Toast.makeText(app, "Gotcha! ${cat.name} was added to #%03d ${e.name}".format(e.number), Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteCurrent() {
        val d = draft ?: return
        val id = d.catId ?: return
        val cat = cats.value.firstOrNull { it.id == id } ?: return
        viewModelScope.launch { repo.delete(cat) }
        draft = null
        stack.removeAt(stack.lastIndex)
    }
}
