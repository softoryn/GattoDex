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
    /** Best dex entry, or Dex.MYSTERY_ID if it isn't confidently a cat. */
    val entryId: String,
    /** Probability of the chosen entry (0..1). */
    val confidence: Float,
    /** Total probability that the photo shows any kind of cat. */
    val catScore: Float,
    /** Runner-up entries (id to probability), best first. */
    val alternatives: List<Pair<String, Float>>,
)

/**
 * GattoDex recognizer: MobileCLIP image encoder + a classifier head covering every dex entry
 * (built from text descriptions, fine-tuned on real cat photos) plus "not a cat" classes.
 * Preprocessing and the head are baked into the model, so we only feed raw RGB pixels.
 * Runs fully offline on the phone.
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
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            interpreter = Interpreter(mapModel(), Interpreter.Options().setNumThreads(threads))
            labels = context.assets.open(LABELS).bufferedReader().useLines { lines ->
                lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
        } catch (e: Throwable) {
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
                // Model normalises internally; it expects raw 0..255 values.
                input.putFloat(r.toFloat()); input.putFloat(g.toFloat()); input.putFloat(b.toFloat())
            }
        }
        input.rewind()

        val outT = interp.getOutputTensor(0)
        val output = ByteBuffer.allocateDirect(outT.numBytes()).order(ByteOrder.nativeOrder())
        interp.run(input, output)
        output.rewind()

        val n = outT.shape().last()
        val probs = FloatArray(n)
        if (outT.dataType() == DataType.UINT8) {
            val q = outT.quantizationParams()
            val scale = if (q.scale > 0f) q.scale else 1f / 255f
            for (i in 0 until n) probs[i] = ((output.get().toInt() and 0xFF) - q.zeroPoint) * scale
        } else {
            for (i in 0 until n) probs[i] = output.float
        }

        val ranked = ArrayList<Pair<String, Float>>()
        var catScore = 0f
        var nonCatScore = 0f
        for (i in 0 until min(n, labels.size)) {
            val id = labels[i]
            when {
                id.startsWith("_") -> nonCatScore += probs[i]
                Dex.contains(id) -> { catScore += probs[i]; ranked += id to probs[i] }
            }
        }
        ranked.sortByDescending { it.second }
        val best = ranked.firstOrNull()
        val alternatives = ranked.drop(1).take(3).filter { it.second >= 0.03f }

        return if (best == null || catScore < MIN_CAT_SCORE || nonCatScore > catScore) {
            Prediction(Dex.MYSTERY_ID, catScore, catScore, ranked.take(3).filter { it.second >= 0.05f })
        } else {
            Prediction(best.first, best.second, catScore, alternatives)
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
        private const val MODEL = "gattodex_model.tflite"
        private const val LABELS = "labels.txt"
        private const val MIN_CAT_SCORE = 0.35f
    }
}
