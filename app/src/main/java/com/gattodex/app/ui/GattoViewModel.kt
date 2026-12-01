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
import com.gattodex.app.data.Backup
import com.gattodex.app.data.CatRecord
import com.gattodex.app.data.CatRepository
import com.gattodex.app.data.withAttrs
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
    data object Settings : Screen
    data class Profile(val catId: String, val reveal: Boolean = false) : Screen
}

enum class HomeTab { DEX, MY_CATS }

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
    val favorite: Boolean = false,
    val attrs: com.gattodex.app.data.Attributes? = null,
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
    var tab by mutableStateOf(HomeTab.DEX)
    var catQuery by mutableStateOf("")

    private val prefs = app.getSharedPreferences("gattodex", android.content.Context.MODE_PRIVATE)
    var lastBackupAt by mutableStateOf(prefs.getLong("last_backup", 0L))
        private set
    var backupBusy by mutableStateOf(false)
        private set
    var checkingUpdates by mutableStateOf(false)
        private set
    val versionName: String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull() ?: "?"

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

    fun openSettings() {
        if (current !is Screen.Settings) stack.add(Screen.Settings)
    }

    // ---------------------------------------------------------------- favorites
    fun toggleFavorite(cat: CatRecord) {
        viewModelScope.launch { repo.setFavorite(cat.id, !cat.favorite) }
    }

    fun toggleDraftFavorite() {
        val d = draft ?: return
        draft = d.copy(favorite = !d.favorite)
        // Existing cats update immediately; new ones are saved with the cat.
        if (!d.isNew && d.catId != null) viewModelScope.launch { repo.setFavorite(d.catId, !d.favorite) }
    }

    // ---------------------------------------------------------------- backup
    fun exportBackup(uri: android.net.Uri) {
        if (backupBusy) return
        backupBusy = true
        viewModelScope.launch {
            runCatching { Backup.export(app, cats.value, uri) }
                .onSuccess { n ->
                    lastBackupAt = System.currentTimeMillis()
                    prefs.edit().putLong("last_backup", lastBackupAt).apply()
                    Toast.makeText(app, "Backed up $n cats 🐾", Toast.LENGTH_SHORT).show()
                }
                .onFailure { Toast.makeText(app, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show() }
            backupBusy = false
        }
    }

    fun importBackup(uri: android.net.Uri) {
        if (backupBusy) return
        backupBusy = true
        viewModelScope.launch {
            runCatching { repo.merge(Backup.read(app, uri)) }
                .onSuccess { (added, skipped) ->
                    val extra = if (skipped > 0) " ($skipped already in your dex)" else ""
                    Toast.makeText(app, "Restored $added cats$extra", Toast.LENGTH_LONG).show()
                }
                .onFailure { Toast.makeText(app, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show() }
            backupBusy = false
        }
    }

    // ---------------------------------------------------------------- manual update check
    fun checkForUpdates() {
        if (checkingUpdates) return
        checkingUpdates = true
        viewModelScope.launch {
            val info = runCatching { Updater.check(app) }
            info.onSuccess {
                if (it != null) {
                    update = UpdateState.Available(it)
                    Toast.makeText(app, "Version ${it.versionName} is available — see the banner on the Dex", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(app, "You're up to date (v$versionName)", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { Toast.makeText(app, "Couldn't reach GitHub", Toast.LENGTH_SHORT).show() }
            checkingUpdates = false
        }
    }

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
            isNew = false, style = NameStyle.FUNNY, caughtAt = cat.caughtAt, favorite = cat.favorite,
            attrs = cat.attrs,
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
            favorite = d.favorite,
            attrs = d.attrs,
        ).withAttrs() // new catches roll their attributes here; edits keep the original roll
        viewModelScope.launch { repo.upsert(cat) }
        draft = null
        stack.removeAt(stack.lastIndex) // leave the editor without deleting the photo
        if (d.isNew) {
            // Big reveal: straight to the new cat's profile
            stack.add(Screen.Profile(cat.id, reveal = true))
        }
    }

    fun deleteCurrent() {
        val d = draft ?: return
        val id = d.catId ?: return
        val cat = cats.value.firstOrNull { it.id == id } ?: return
        viewModelScope.launch { repo.delete(cat) }
        draft = null
        stack.removeAt(stack.lastIndex)
        // also leave the deleted cat's profile
        while (stack.size > 1 && (current as? Screen.Profile)?.catId == id) stack.removeAt(stack.lastIndex)
    }

    fun openProfile(cat: CatRecord) {
        stack.add(Screen.Profile(cat.id))
    }
}
