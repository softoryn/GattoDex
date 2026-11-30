package com.gattodex.app.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import com.gattodex.app.data.Dex
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.min

data class Prediction(
    val entryId: String,
    /** Probability of the chosen entry (0..1). */
    val confidence: Float,
    /** Total probability mass the model put on any kind of cat. */
    val catScore: Float,
)

/**
 * On-device ImageNet MobileNet (quantized). ImageNet contains 13 cat classes —
 * 5 domestic and 8 wild — which we map onto GattoDex entries. Runs in ~20-40ms
 * on a modern phone, fully offline.
 */
class CatClassifier(private val context: Context) {
    private var interpreter: Interpreter? = null
    private var labels: List<String> = emptyList()
    private var triedLoading = false

    @Synchronized
    fun warmUp() {
        ensureLoaded()
    }

    @Synchronized
    private fun ensureLoaded(): Boolean {
        if (triedLoading) return interpreter != null
        triedLoading = true
        try {
            interpreter = Interpreter(mapModel(), Interpreter.Options().setNumThreads(4))
            labels = context.assets.open(LABELS).bufferedReader().useLines { lines ->
                lines.map { it.substringBefore(',').trim().lowercase() }.toList()
            }
        } catch (e: Exception) {
            Log.w("GattoDex", "Cat model unavailable; auto-detect disabled", e)
            interpreter?.close()
            interpreter = null
        }
        return interpreter != null
    }

    private fun mapModel(): MappedByteBuffer =
        context.assets.openFd(MODEL).use { afd ->
            FileInputStream(afd.fileDescriptor).channel.use { ch ->
                ch.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
        }

    @Synchronized
    fun classify(bitmap: Bitmap): Prediction? {
        if (!ensureLoaded()) return null
        val interp = interpreter ?: return null

        val inT = interp.getInputTensor(0)
        val shape = inT.shape() // [1, h, w, 3]
        val h = shape[1]
        val w = shape[2]
        val scaled = centerCropScale(bitmap, w, h)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val quantIn = inT.dataType() == DataType.UINT8
        val input = ByteBuffer.allocateDirect(inT.numBytes()).order(ByteOrder.nativeOrder())
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (quantIn) {
                input.put(r.toByte()); input.put(g.toByte()); input.put(b.toByte())
            } else {
                input.putFloat((r - 127.5f) / 127.5f)
                input.putFloat((g - 127.5f) / 127.5f)
                input.putFloat((b - 127.5f) / 127.5f)
            }
        }
        input.rewind()

        val outT = interp.getOutputTensor(0)
        val output = ByteBuffer.allocateDirect(outT.numBytes()).order(ByteOrder.nativeOrder())
        interp.run(input, output)
        output.rewind()

        val n = outT.shape().last()
        val scores = FloatArray(n)
        if (outT.dataType() == DataType.UINT8) {
            val q = outT.quantizationParams()
            val scale = if (q.scale > 0f) q.scale else 1f / 255f
            for (i in 0 until n) scores[i] = ((output.get().toInt() and 0xFF) - q.zeroPoint) * scale
        } else {
            for (i in 0 until n) scores[i] = output.float
        }

        // Label files sometimes include a "background" class at index 0.
        val offset = n - labels.size
        val perEntry = HashMap<String, Float>()
        var catScore = 0f
        for (i in labels.indices) {
            val entryId = Dex.labelIndex[labels[i]] ?: continue
            val idx = i + offset
            if (idx !in 0 until n) continue
            val s = scores[idx]
            catScore += s
            perEntry[entryId] = (perEntry[entryId] ?: 0f) + s
        }
        val best = perEntry.maxByOrNull { it.value }
        return if (best == null || catScore < MIN_CAT_SCORE) {
            Prediction(Dex.MYSTERY_ID, catScore, catScore)
        } else {
            Prediction(best.key, best.value, catScore)
        }
    }

    private fun centerCropScale(src: Bitmap, w: Int, h: Int): Bitmap {
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val m = Matrix().apply { setScale(w.toFloat() / side, h.toFloat() / side) }
        val out = Bitmap.createBitmap(src, x, y, side, side, m, true)
        return if (out.width == w && out.height == h) out
        else Bitmap.createScaledBitmap(out, w, h, true).also { if (it !== out && out !== src) out.recycle() }
    }

    companion object {
        private const val MODEL = "cat_model.tflite"
        private const val LABELS = "labels.txt"
        private const val MIN_CAT_SCORE = 0.12f
    }
}
