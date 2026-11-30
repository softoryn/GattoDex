package com.gattodex.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sizeBytes: Long,
)

/**
 * Self-updater backed by GitHub Releases. Every CI build publishes tag v1.0.<N> where N is
 * also the app's versionCode, so "newer" is a simple number comparison.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/softoryn/GattoDex/releases/latest"

    fun currentVersionCode(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /** Returns info about a newer release, or null if we're up to date (or offline). */
    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        val body = open(LATEST).run {
            setRequestProperty("Accept", "application/vnd.github+json")
            try {
                if (responseCode != 200) return@withContext null
                inputStream.bufferedReader().use { it.readText() }
            } finally {
                disconnect()
            }
        }
        val json = Json.parseToJsonElement(body).jsonObject
        val tag = json["tag_name"]?.jsonPrimitive?.content ?: return@withContext null
        val code = tag.substringAfterLast('.').toLongOrNull() ?: return@withContext null
        if (code <= currentVersionCode(context)) return@withContext null
        val apk = json["assets"]?.jsonArray
            ?.map { it.jsonObject }
            ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true }
            ?: return@withContext null
        UpdateInfo(
            versionCode = code,
            versionName = tag.removePrefix("v"),
            apkUrl = apk["browser_download_url"]!!.jsonPrimitive.content,
            sizeBytes = apk["size"]?.jsonPrimitive?.longOrNull ?: -1L,
        )
    }

    /** Downloads the APK into the app cache, reporting progress 0..1. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // drop old downloads
            val out = File(dir, "GattoDex-${info.versionName}.apk")
            val tmp = File(dir, "download.part")
            val conn = followRedirects(info.apkUrl)
            try {
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
                conn.inputStream.use { input ->
                    tmp.outputStream().buffered().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastReported = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = ((done * 100) / total).toInt()
                                if (pct != lastReported) {
                                    lastReported = pct
                                    withContext(Dispatchers.Main) { onProgress(done.toFloat() / total) }
                                }
                            }
                        }
                    }
                }
                if (info.sizeBytes > 0 && tmp.length() != info.sizeBytes) {
                    tmp.delete()
                    error("Download incomplete")
                }
                tmp.renameTo(out)
                out
            } finally {
                conn.disconnect()
            }
        }

    /** True if Android lets us launch the installer; otherwise the user must allow it once. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "GattoDex-Android/${Build.VERSION.SDK_INT}")
        }

    /** GitHub release downloads redirect to a CDN host; follow manually to be safe. */
    private fun followRedirects(start: String): HttpURLConnection {
        var url = start
        repeat(6) {
            val c = open(url).apply { instanceFollowRedirects = false }
            when (c.responseCode) {
                in 300..399 -> {
                    val next = c.getHeaderField("Location") ?: error("Bad redirect")
                    c.disconnect()
                    url = URL(URL(url), next).toString()
                }
                200 -> return c
                else -> {
                    val code = c.responseCode
                    c.disconnect()
                    error("HTTP $code")
                }
            }
        }
        error("Too many redirects")
    }
}
