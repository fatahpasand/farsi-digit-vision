package ir.cvh.persiandigit.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.roundToInt

data class DigitInferenceResult(
    val digitIndex: Int,
    val predictedDigit: Int,
    val confidence: Float,
    val probabilities: FloatArray,
    val conv1Maps: List<Bitmap>,
    val conv2Maps: List<Bitmap>,
    val denseActivations: FloatArray
)

class PersianDigitClassifier(context: Context) : AutoCloseable {

    private val interpreter: Interpreter
    private val pool1Index: Int
    private val pool2Index: Int
    private val denseIndex: Int
    private val probsIndex: Int

    init {
        val modelBuffer = loadModelFile(context, "persian_digit_cnn.tflite")
        interpreter = Interpreter(modelBuffer, Interpreter.Options().apply { numThreads = 2 })

        var p1 = -1
        var p2 = -1
        var dn = -1
        var pr = -1

        for (i in 0 until interpreter.outputTensorCount) {
            val shape = interpreter.getOutputTensor(i).shape()
            when {
                shape.contentEquals(intArrayOf(1, 14, 14, 16)) -> p1 = i
                shape.contentEquals(intArrayOf(1, 7, 7, 32)) -> p2 = i
                shape.contentEquals(intArrayOf(1, 32)) -> dn = i
                shape.contentEquals(intArrayOf(1, 10)) -> pr = i
            }
        }

        require(p1 >= 0 && p2 >= 0 && dn >= 0 && pr >= 0) {
            "Unexpected TFLite output tensor shapes in persian_digit_cnn.tflite"
        }

        pool1Index = p1
        pool2Index = p2
        denseIndex = dn
        probsIndex = pr
    }

    fun classify(digitIndex: Int, inputTensor: FloatArray): DigitInferenceResult {
        val inputBuffer = ByteBuffer.allocateDirect(4 * 28 * 28).apply {
            order(ByteOrder.nativeOrder())
            for (v in inputTensor) putFloat(v)
            rewind()
        }

        val pool1Out = Array(1) { Array(14) { Array(14) { FloatArray(16) } } }
        val pool2Out = Array(1) { Array(7) { Array(7) { FloatArray(32) } } }
        val denseOut = Array(1) { FloatArray(32) }
        val probsOut = Array(1) { FloatArray(10) }

        val outputs = mapOf<Int, Any>(
            pool1Index to pool1Out,
            pool2Index to pool2Out,
            denseIndex to denseOut,
            probsIndex to probsOut
        )

        interpreter.runForMultipleInputsOutputs(arrayOf(inputBuffer), outputs)

        val probs = probsOut[0]
        var bestDigit = 0
        var bestProb = probs[0]
        for (d in 1 until probs.size) {
            if (probs[d] > bestProb) {
                bestProb = probs[d]
                bestDigit = d
            }
        }

        val conv1Bitmaps = topFeatureMapsToBitmaps(pool1Out[0], height = 14, width = 14, channels = 16, topK = 6)
        val conv2Bitmaps = topFeatureMapsToBitmaps(pool2Out[0], height = 7, width = 7, channels = 32, topK = 6)

        val rawDense = denseOut[0]
        val maxDense = max(1e-5f, rawDense.maxOrNull() ?: 1f)
        val normDense = FloatArray(rawDense.size) { idx ->
            (rawDense[idx] / maxDense).coerceIn(0f, 1f)
        }

        return DigitInferenceResult(
            digitIndex = digitIndex,
            predictedDigit = bestDigit,
            confidence = bestProb,
            probabilities = probs,
            conv1Maps = conv1Bitmaps,
            conv2Maps = conv2Bitmaps,
            denseActivations = normDense
        )
    }

    private fun topFeatureMapsToBitmaps(
        tensor: Array<Array<FloatArray>>,
        height: Int,
        width: Int,
        channels: Int,
        topK: Int
    ): List<Bitmap> {
        val energies = (0 until channels).map { ch ->
            var sum = 0f
            var maxVal = 0f
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val v = tensor[y][x][ch]
                    sum += v
                    if (v > maxVal) maxVal = v
                }
            }
            Triple(ch, sum, maxVal)
        }.sortedByDescending { it.second }.take(topK)

        return energies.map { (ch, _, maxVal) ->
            val denom = max(1e-5f, maxVal)
            val pixels = IntArray(height * width)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val t = (tensor[y][x][ch] / denom).coerceIn(0f, 1f)
                    pixels[y * width + x] = heatmapColor(t)
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }
    }

    private fun heatmapColor(t: Float): Int {
        // Dark navy (#0B1020) -> Cyan (#38BDF8) -> Amber/White (#FDE68A)
        return if (t < 0.5f) {
            val k = t * 2f
            val r = (11 + (56 - 11) * k).roundToInt()
            val g = (16 + (189 - 16) * k).roundToInt()
            val b = (32 + (248 - 32) * k).roundToInt()
            Color.rgb(r, g, b)
        } else {
            val k = (t - 0.5f) * 2f
            val r = (56 + (253 - 56) * k).roundToInt()
            val g = (189 + (230 - 189) * k).roundToInt()
            val b = (248 + (138 - 248) * k).roundToInt()
            Color.rgb(r, g, b)
        }
    }

    private fun loadModelFile(context: Context, assetName: String): MappedByteBuffer {
        val fd = context.assets.openFd(assetName)
        FileInputStream(fd.fileDescriptor).use { inputStream ->
            val channel = inputStream.channel
            return channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    override fun close() {
        interpreter.close()
    }
}
