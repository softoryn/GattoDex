package com.gattodex.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {
    class Imported(val file: File, val bitmap: Bitmap)

    /** A fresh content:// Uri the system camera app can write a photo into. */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /**
     * Decodes [uri] already downscaled (never loads a full 50MP image into RAM),
     * applies EXIF rotation, and saves a compact JPEG copy into private storage.
     */
    fun importImage(context: Context, uri: Uri, maxSide: Int = 1600): Imported {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = max(w, h)
            if (longest > maxSide) {
                val s = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    (w * s).roundToInt().coerceAtLeast(1),
                    (h * s).roundToInt().coerceAtLeast(1)
                )
            }
        }
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.jpg")
        file.outputStream().buffered().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return Imported(file, bitmap)
    }
}
