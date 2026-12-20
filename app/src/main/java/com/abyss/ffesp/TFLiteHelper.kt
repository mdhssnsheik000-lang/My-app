package com.abyss.ffesp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Detection(val score: Float, val rect: RectF)

class TFLiteHelper(context: Context) : AutoCloseable {

    companion object {
        private const val INPUT_SIZE = 300
        private const val NUM_BOXES = 10
        private const val SCORE_THRESHOLD = 0.45f
    }

    private var interpreter: Interpreter? = null
    private var quantized = false
    private val inputBuffer: ByteBuffer

    private val outputBoxes = Array(1) { Array(NUM_BOXES) { FloatArray(4) } }
    private val outputClasses = Array(1) { FloatArray(NUM_BOXES) }
    private val outputScores = Array(1) { FloatArray(NUM_BOXES) }
    private val outputCount = FloatArray(1)

    private val outputMap = HashMap<Int, Any>().apply {
        put(0, outputBoxes)
        put(1, outputClasses)
        put(2, outputScores)
        put(3, outputCount)
    }

    init {
        var q = false
        try {
            val model = FileUtil.loadMappedFile(context, "ssd_mobilenet.tflite")
            val itp = Interpreter(model, Interpreter.Options().setNumThreads(4))
            q = itp.getInputTensor(0).dataType() == DataType.UINT8
            interpreter = itp
        } catch (t: Throwable) {
            Log.e("TFLite", "model load failed", t)
        }
        quantized = q
        val bytes = if (q) INPUT_SIZE * INPUT_SIZE * 3 else INPUT_SIZE * INPUT_SIZE * 3 * 4
        inputBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    }

    fun detect(bitmap: Bitmap, minScore: Float = SCORE_THRESHOLD): List<Detection> {
        val itp = interpreter ?: return emptyList()

        inputBuffer.rewind()
        val scaled = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (scaled !== bitmap) scaled.recycle()

        for (p in pixels) {
            if (quantized) {
                inputBuffer.put(((p shr 16) and 0xFF).toByte())
                inputBuffer.put(((p shr 8) and 0xFF).toByte())
                inputBuffer.put((p and 0xFF).toByte())
            } else {
                inputBuffer.putFloat(((p shr 16) and 0xFF) / 255f)
                inputBuffer.putFloat(((p shr 8) and 0xFF) / 255f)
                inputBuffer.putFloat((p and 0xFF) / 255f)
            }
        }
        inputBuffer.rewind()

        try {
            itp.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputMap)
        } catch (t: Throwable) {
            Log.e("TFLite", "inference failed", t)
            return emptyList()
        }

        val count = outputCount[0].toInt().coerceIn(0, NUM_BOXES)
        val sw = bitmap.width.toFloat()
        val sh = bitmap.height.toFloat()
        val out = ArrayList<Detection>(count)

        for (i in 0 until count) {
            val score = outputScores[0][i]
            if (score < minScore) continue
            val cls = outputClasses[0][i].toInt()
            if (cls != 0 && cls != 1) continue

            val b = outputBoxes[0][i]
            val top = b[0].coerceIn(0f, 1f)
            val left = b[1].coerceIn(0f, 1f)
            val bottom = b[2].coerceIn(0f, 1f)
            val right = b[3].coerceIn(0f, 1f)
            if (right <= left || bottom <= top) continue

            out.add(Detection(score, RectF(left * sw, top * sh, right * sw, bottom * sh)))
        }
        return out
    }

    override fun close() {
        try { interpreter?.close() } catch (_: Throwable) {}
        interpreter = null
    }
}
