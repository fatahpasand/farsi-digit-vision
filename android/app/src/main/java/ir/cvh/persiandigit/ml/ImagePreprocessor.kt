package ir.cvh.persiandigit.ml

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SegmentedDigit(
    val index: Int,
    val normalizedRect: RectF,
    val preview28x28: Bitmap,
    val inputTensor: FloatArray
)

data class PreprocessingResult(
    val originalBitmap: Bitmap,
    val blurredBitmap: Bitmap,
    val binaryBitmap: Bitmap,
    val digits: List<SegmentedDigit>
)

private data class Box(
    var minX: Int,
    var minY: Int,
    var maxX: Int,
    var maxY: Int,
    var pixelCount: Int
) {
    val width: Int get() = maxX - minX + 1
    val height: Int get() = maxY - minY + 1
    val area: Int get() = width * height
}

object ImagePreprocessor {

    fun preprocessAndSegment(source: Bitmap, expectedDigits: Int = 3): PreprocessingResult {
        val scaled = scaleDownIfNeeded(source, maxWidth = 600)
        val w = scaled.width
        val h = scaled.height

        val originalCopy = scaled.copy(Bitmap.Config.ARGB_8888, false)
        val gray = toNormalizedGrayscale(scaled, w, h)
        val blurred = gaussianBlur3x3(gray, w, h)
        val threshold = otsuThreshold(blurred)
        val thresholded = IntArray(w * h) { i -> if (blurred[i] >= threshold) 255 else 0 }
        val closed = morphClose3x3(thresholded, w, h)

        val blurredBmp = grayToBitmap(blurred, w, h)
        val binaryBmp = grayToBitmap(closed, w, h)

        val boxes = extractDigitBoxes(closed, w, h, expectedDigits)
        val segmented = boxes.mapIndexed { idx, box ->
            val (tensor, preview) = cropAndNormalize28x28(blurred, closed, w, h, box)
            val normRect = RectF(
                box.minX.toFloat() / w.toFloat(),
                box.minY.toFloat() / h.toFloat(),
                (box.maxX + 1).toFloat() / w.toFloat(),
                (box.maxY + 1).toFloat() / h.toFloat()
            )
            SegmentedDigit(
                index = idx,
                normalizedRect = normRect,
                preview28x28 = preview,
                inputTensor = tensor
            )
        }

        return PreprocessingResult(
            originalBitmap = originalCopy,
            blurredBitmap = blurredBmp,
            binaryBitmap = binaryBmp,
            digits = segmented
        )
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth && src.height <= maxWidth) return src
        val scale = maxWidth.toFloat() / max(src.width, src.height).toFloat()
        val newW = max(28, (src.width * scale).roundToInt())
        val newH = max(28, (src.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(src, newW, newH, true)
    }

    private fun toNormalizedGrayscale(bitmap: Bitmap, w: Int, h: Int): IntArray {
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
        }

        // Auto-detect background polarity using border pixels
        var borderSum = 0L
        var borderCount = 0
        for (x in 0 until w) {
            borderSum += gray[x]
            borderSum += gray[(h - 1) * w + x]
            borderCount += 2
        }
        for (y in 1 until h - 1) {
            borderSum += gray[y * w]
            borderSum += gray[y * w + (w - 1)]
            borderCount += 2
        }
        val borderMean = if (borderCount > 0) borderSum.toFloat() / borderCount else 0f
        if (borderMean > 128f) {
            for (i in gray.indices) {
                gray[i] = 255 - gray[i]
            }
        }
        return gray
    }

    private fun gaussianBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - 1)
            val y2 = min(h - 1, y + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - 1)
                val x2 = min(w - 1, x + 1)
                val sum =
                    src[y0 * w + x0] + 2 * src[y0 * w + x] + src[y0 * w + x2] +
                        2 * src[y * w + x0] + 4 * src[y * w + x] + 2 * src[y * w + x2] +
                        src[y2 * w + x0] + 2 * src[y2 * w + x] + src[y2 * w + x2]
                out[y * w + x] = (sum / 16).coerceIn(0, 255)
            }
        }
        return out
    }

    private fun otsuThreshold(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v]++

        val total = gray.size.toDouble()
        var sumTotal = 0.0
        for (t in 0 until 256) sumTotal += t * hist[t]

        var sumB = 0.0
        var wB = 0.0
        var maxBetween = -1.0
        var bestThresh = 128

        for (t in 0 until 256) {
            wB += hist[t]
            if (wB == 0.0) continue
            val wF = total - wB
            if (wF == 0.0) break

            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sumTotal - sumB) / wF
            val between = wB * wF * (mB - mF) * (mB - mF)
            if (between > maxBetween) {
                maxBetween = between
                bestThresh = t
            }
        }
        return bestThresh.coerceIn(20, 235)
    }

    private fun morphClose3x3(binary: IntArray, w: Int, h: Int): IntArray {
        val dilated = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - 1)
            val y2 = min(h - 1, y + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - 1)
                val x2 = min(w - 1, x + 1)
                var hit = 0
                outer@ for (ny in y0..y2) {
                    for (nx in x0..x2) {
                        if (binary[ny * w + nx] > 0) {
                            hit = 255
                            break@outer
                        }
                    }
                }
                dilated[y * w + x] = hit
            }
        }

        val eroded = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - 1)
            val y2 = min(h - 1, y + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - 1)
                val x2 = min(w - 1, x + 1)
                var keep = 255
                outer@ for (ny in y0..y2) {
                    for (nx in x0..x2) {
                        if (dilated[ny * w + nx] == 0) {
                            keep = 0
                            break@outer
                        }
                    }
                }
                eroded[y * w + x] = keep
            }
        }
        return eroded
    }

    private fun extractDigitBoxes(
        binary: IntArray,
        w: Int,
        h: Int,
        expectedDigits: Int
    ): List<Box> {
        val visited = BooleanArray(w * h)
        val components = mutableListOf<Box>()
        val minPixels = max(14, (w * h) / 2500)
        val queue = ArrayDeque<Int>()

        val dx = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        val dy = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                if (binary[idx] == 0 || visited[idx]) continue

                visited[idx] = true
                queue.clear()
                queue.add(idx)

                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                var count = 0

                while (queue.isNotEmpty()) {
                    val curr = queue.removeFirst()
                    val cx = curr % w
                    val cy = curr / w
                    count++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    for (k in 0 until 8) {
                        val nx = cx + dx[k]
                        val ny = cy + dy[k]
                        if (nx in 0 until w && ny in 0 until h) {
                            val nIdx = ny * w + nx
                            if (binary[nIdx] > 0 && !visited[nIdx]) {
                                visited[nIdx] = true
                                queue.add(nIdx)
                            }
                        }
                    }
                }

                if (count >= minPixels) {
                    components.add(Box(minX, minY, maxX, maxY, count))
                }
            }
        }

        if (components.isEmpty()) return emptyList()

        // Merge vertically stacked/overlapping fragments only when we have extra components
        val merged = mergeOverlappingBoxes(components, expectedDigits).toMutableList()

        // Split touching digits using vertical projection profile if fewer than expectedDigits
        var safety = 0
        while (merged.size < expectedDigits && safety < 6) {
            safety++
            val widest = merged.maxByOrNull { it.width } ?: break
            if (widest.width < 16) break
            val splitPair = splitByVerticalProjection(binary, w, widest) ?: break
            merged.remove(widest)
            merged.add(splitPair.first)
            merged.add(splitPair.second)
        }

        val topBoxes = if (merged.size > expectedDigits) {
            merged.sortedByDescending { it.pixelCount }.take(expectedDigits)
        } else {
            merged
        }

        return topBoxes.sortedBy { it.minX }
    }

    private fun mergeOverlappingBoxes(boxes: List<Box>, expectedDigits: Int): List<Box> {
        if (boxes.size <= expectedDigits) return boxes
        val sorted = boxes.sortedBy { it.minX }.toMutableList()
        var changed = true
        while (sorted.size > expectedDigits && changed) {
            changed = false
            outer@ for (i in 0 until sorted.size) {
                for (j in i + 1 until sorted.size) {
                    val a = sorted[i]
                    val b = sorted[j]
                    val overlapX = min(a.maxX, b.maxX) - max(a.minX, b.minX) + 1
                    val minW = min(a.width, b.width)
                    if (overlapX > 0.45f * minW) {
                        sorted[i] = Box(
                            minX = min(a.minX, b.minX),
                            minY = min(a.minY, b.minY),
                            maxX = max(a.maxX, b.maxX),
                            maxY = max(a.maxY, b.maxY),
                            pixelCount = a.pixelCount + b.pixelCount
                        )
                        sorted.removeAt(j)
                        changed = true
                        break@outer
                    }
                }
            }
        }
        return sorted
    }

    private fun splitByVerticalProjection(binary: IntArray, w: Int, box: Box): Pair<Box, Box>? {
        val startX = box.minX + (box.width * 0.28f).roundToInt()
        val endX = box.minX + (box.width * 0.72f).roundToInt()
        if (endX <= startX + 2) return null

        var bestX = (startX + endX) / 2
        var minColSum = Int.MAX_VALUE
        for (x in startX..endX) {
            var colSum = 0
            for (y in box.minY..box.maxY) {
                if (binary[y * w + x] > 0) colSum++
            }
            if (colSum < minColSum) {
                minColSum = colSum
                bestX = x
            }
        }

        val left = tightBox(binary, w, box.minX, box.minY, bestX - 1, box.maxY) ?: return null
        val right = tightBox(binary, w, bestX, box.minY, box.maxX, box.maxY) ?: return null
        return Pair(left, right)
    }

    private fun tightBox(
        binary: IntArray,
        w: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int
    ): Box? {
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        var count = 0
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (binary[y * w + x] > 0) {
                    count++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (count > 5) Box(minX, minY, maxX, maxY, count) else null
    }

    private fun cropAndNormalize28x28(
        blurred: IntArray,
        binary: IntArray,
        w: Int,
        h: Int,
        box: Box
    ): Pair<FloatArray, Bitmap> {
        val bw = box.width
        val bh = box.height
        val scale = 20f / max(bw, bh).toFloat()
        val newW = max(1, min(20, (bw * scale).roundToInt()))
        val newH = max(1, min(20, (bh * scale).roundToInt()))

        // Use masked blurred grayscale so stroke anti-aliasing matches Hoda smoothly
        val cropValues = FloatArray(bw * bh)
        for (cy in 0 until bh) {
            val sy = box.minY + cy
            for (cx in 0 until bw) {
                val sx = box.minX + cx
                val idx = sy * w + sx
                cropValues[cy * bw + cx] = if (binary[idx] > 0) blurred[idx] / 255f else 0f
            }
        }

        val tensor = FloatArray(28 * 28)
        val yOff = (28 - newH) / 2
        val xOff = (28 - newW) / 2

        for (dy in 0 until newH) {
            val srcY = ((dy + 0.5f) * bh / newH.toFloat()) - 0.5f
            val y0 = srcY.toInt().coerceIn(0, bh - 1)
            val y1 = min(bh - 1, y0 + 1)
            val fy = (srcY - y0).coerceIn(0f, 1f)
            for (dx in 0 until newW) {
                val srcX = ((dx + 0.5f) * bw / newW.toFloat()) - 0.5f
                val x0 = srcX.toInt().coerceIn(0, bw - 1)
                val x1 = min(bw - 1, x0 + 1)
                val fx = (srcX - x0).coerceIn(0f, 1f)

                val v00 = cropValues[y0 * bw + x0]
                val v10 = cropValues[y0 * bw + x1]
                val v01 = cropValues[y1 * bw + x0]
                val v11 = cropValues[y1 * bw + x1]

                val top = v00 * (1f - fx) + v10 * fx
                val bot = v01 * (1f - fx) + v11 * fx
                val value = (top * (1f - fy) + bot * fy).coerceIn(0f, 1f)
                tensor[(yOff + dy) * 28 + (xOff + dx)] = value
            }
        }

        val previewPixels = IntArray(28 * 28) { i ->
            val v = (tensor[i] * 255f).roundToInt().coerceIn(0, 255)
            Color.rgb(v, v, v)
        }
        val preview = Bitmap.createBitmap(previewPixels, 28, 28, Bitmap.Config.ARGB_8888)
        return Pair(tensor, preview)
    }

    private fun grayToBitmap(gray: IntArray, w: Int, h: Int): Bitmap {
        val pixels = IntArray(w * h) { i ->
            val v = gray[i].coerceIn(0, 255)
            Color.rgb(v, v, v)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
