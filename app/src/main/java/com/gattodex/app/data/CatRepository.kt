package com.gattodex.app.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CatRecord(
    val id: String,
    val name: String,
    val entryId: String,
    val photo: String,
    val caughtAt: Long,
    val autoEntryId: String? = null,
    val confidence: Float = 0f,
    val favorite: Boolean = false,
    val attrs: Attributes? = null,
)

/** Tiny JSON-file store. Fast to load, zero schema overhead, writes are atomic. */
class CatRepository(context: Context) {
    private val file = File(context.filesDir, "cats.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val _cats = MutableStateFlow<List<CatRecord>>(emptyList())
    val cats: StateFlow<List<CatRecord>> = _cats.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) return@withLock
            runCatching { json.decodeFromString<List<CatRecord>>(file.readText()) }
                .onSuccess { list ->
                    // Cats caught before attributes existed get their (permanent) roll now.
                    val needsRoll = list.any { it.attrs == null || it.attrs.element == null }
                    val filled = list.map { it.withAttrs() }.sortedByDescending { it.caughtAt }
                    _cats.value = filled
                    if (needsRoll) writeLocked(filled)
                }
                .onFailure { Log.e("GattoDex", "Failed to read cats", it) }
        }
    }

    suspend fun upsert(cat: CatRecord) = mutate { list ->
        val i = list.indexOfFirst { it.id == cat.id }
        if (i >= 0) list.toMutableList().also { it[i] = cat } else listOf(cat) + list
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = mutate { list ->
        list.map { if (it.id == id) it.copy(favorite = favorite) else it }
    }

    /** Merges restored cats; skips ones already present. Returns (added, skipped). */
    suspend fun merge(restored: List<CatRecord>): Pair<Int, Int> {
        val existing = _cats.value.map { it.id }.toSet()
        val (dupes, fresh) = restored.partition { it.id in existing }
        withContext(Dispatchers.IO) { dupes.forEach { File(it.photo).delete() } }
        if (fresh.isNotEmpty()) mutate { list -> fresh + list }
        return fresh.size to dupes.size
    }

    suspend fun delete(cat: CatRecord) {
        mutate { list -> list.filterNot { it.id == cat.id } }
        withContext(Dispatchers.IO) { File(cat.photo).delete() }
    }

    private suspend fun mutate(block: (List<CatRecord>) -> List<CatRecord>) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val next = block(_cats.value).map { it.withAttrs() }.sortedByDescending { it.caughtAt }
                _cats.value = next
                writeLocked(next)
            }
        }

    private fun writeLocked(list: List<CatRecord>) {
        val tmp = File(file.parentFile, "cats.json.tmp")
        tmp.writeText(json.encodeToString(list))
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }
}

/** Ensures a cat has its attribute roll (deterministic from its id + catch time). */
fun CatRecord.withAttrs(): CatRecord =
    when {
        attrs == null -> copy(attrs = AttributeRoller.roll(AttributeRoller.seedFor(id, caughtAt)))
        attrs.element == null -> copy(attrs = AttributeRoller.withExtras(attrs, AttributeRoller.seedFor(id, caughtAt)))
        else -> this
    }
