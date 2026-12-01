package com.gattodex.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupFile(
    val format: Int = 1,
    val createdAt: Long,
    val cats: List<CatRecord>,
)

/**
 * A GattoDex backup is a .zip containing:
 *   cats.json          -> BackupFile (photo paths are relative: "photos/<id>.jpg")
 *   photos/<id>.jpg    -> each cat's photo
 */
object Backup {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val SAFE_NAME = Regex("[A-Za-z0-9._-]{1,120}")
    private const val MAX_ENTRY_BYTES = 40L * 1024 * 1024
    private const val MAX_JSON_BYTES = 20L * 1024 * 1024

    fun suggestedFileName(now: Long = System.currentTimeMillis()): String {
        val d = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now))
        return "GattoDex-backup-$d.zip"
    }

    /** Writes all cats + photos to [uri]. Returns the number of cats written. */
    suspend fun export(context: Context, cats: List<CatRecord>, uri: Uri): Int = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "w") ?: error("Can't write to that location")
        out.use { os ->
            ZipOutputStream(os.buffered()).use { zip ->
                val portable = cats.map { cat ->
                    val src = File(cat.photo)
                    val name = "photos/${cat.id}.jpg"
                    if (src.exists()) {
                        zip.putNextEntry(ZipEntry(name))
                        src.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    cat.copy(photo = name)
                }
                zip.putNextEntry(ZipEntry("cats.json"))
                zip.write(json.encodeToString(BackupFile(createdAt = System.currentTimeMillis(), cats = portable)).toByteArray())
                zip.closeEntry()
            }
        }
        cats.size
    }

    /**
     * Reads a backup and extracts its photos into private storage.
     * Returns cats with absolute photo paths, ready to merge.
     */
    suspend fun read(context: Context, uri: Uri): List<CatRecord> = withContext(Dispatchers.IO) {
        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
        val extracted = HashMap<String, File>()
        var backup: BackupFile? = null
        val input = context.contentResolver.openInputStream(uri) ?: error("Can't open that file")
        try {
            ZipInputStream(input.buffered()).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val name = e.name
                    when {
                        e.isDirectory -> Unit
                        name == "cats.json" -> {
                            val bytes = zin.readCapped(MAX_JSON_BYTES)
                            backup = json.decodeFromString<BackupFile>(bytes.decodeToString())
                        }
                        name.startsWith("photos/") && SAFE_NAME.matches(name.removePrefix("photos/")) -> {
                            val dest = File(photosDir, "restored-${UUID.randomUUID()}.jpg")
                            dest.outputStream().buffered().use { out -> zin.copyCapped(out, MAX_ENTRY_BYTES) }
                            extracted[name] = dest
                        }
                        // anything else (unexpected paths) is ignored
                    }
                    zin.closeEntry()
                }
            }
        } catch (e: Exception) {
            extracted.values.forEach { it.delete() }
            throw e
        }
        val b = backup ?: run {
            extracted.values.forEach { it.delete() }
            error("That file isn't a GattoDex backup")
        }
        val restored = b.cats.mapNotNull { cat ->
            val f = extracted.remove(cat.photo) ?: return@mapNotNull null
            cat.copy(photo = f.absolutePath)
        }
        extracted.values.forEach { it.delete() } // photos with no matching cat
        restored
    }

    private fun ZipInputStream.readCapped(max: Long): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        copyCapped(bos, max)
        return bos.toByteArray()
    }

    private fun ZipInputStream.copyCapped(out: java.io.OutputStream, max: Long) {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > max) error("Backup entry too large")
            out.write(buf, 0, n)
        }
    }
}
