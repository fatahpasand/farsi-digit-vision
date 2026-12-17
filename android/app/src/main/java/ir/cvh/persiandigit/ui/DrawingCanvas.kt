package ir.cvh.persiandigit.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class StrokeData(val points: List<Offset>)

@Composable
fun DrawingCanvas(
    strokes: List<StrokeData>,
    onAddStroke: (StrokeData) -> Unit,
    onCanvasMeasured: (IntSize) -> Unit,
    modifier: Modifier = Modifier
) {
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF070B16))
            .border(1.5.dp, AiLabColors.Border, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    onCanvasMeasured(size)
                    detectDragGestures(
                        onDragStart = { offset ->
                            activePoints = listOf(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            activePoints = activePoints + change.position
                        },
                        onDragEnd = {
                            if (activePoints.isNotEmpty()) {
                                onAddStroke(StrokeData(activePoints))
                            }
                            activePoints = emptyList()
                        },
                        onDragCancel = {
                            activePoints = emptyList()
                        }
                    )
                }
        ) {
            onCanvasMeasured(IntSize(size.width.toInt(), size.height.toInt()))

            // Subtle 3-column guide lines for visual spacing
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            val oneThird = size.width / 3f
            val twoThird = 2f * oneThird
            drawLine(
                color = AiLabColors.Border.copy(alpha = 0.45f),
                start = Offset(oneThird, 20f),
                end = Offset(oneThird, size.height - 20f),
                strokeWidth = 2f,
                pathEffect = dashEffect
            )
            drawLine(
                color = AiLabColors.Border.copy(alpha = 0.45f),
                start = Offset(twoThird, 20f),
                end = Offset(twoThird, size.height - 20f),
                strokeWidth = 2f,
                pathEffect = dashEffect
            )

            val allStrokes = if (activePoints.isNotEmpty()) {
                strokes + StrokeData(activePoints)
            } else {
                strokes
            }

            for (stroke in allStrokes) {
                if (stroke.points.size == 1) {
                    drawCircle(
                        color = Color.White,
                        radius = 11f,
                        center = stroke.points.first()
                    )
                } else if (stroke.points.size > 1) {
                    val path = Path().apply {
                        moveTo(stroke.points.first().x, stroke.points.first().y)
                        for (i in 1 until stroke.points.size) {
                            lineTo(stroke.points[i].x, stroke.points[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = 22f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }

        if (strokes.isEmpty() && activePoints.isEmpty()) {
            Text(
                text = "یک عدد سه‌رقمی فارسی (مثلاً ۴۲۷) را از چپ به راست بکشید",
                color = AiLabColors.TextMuted.copy(alpha = 0.7f),
                fontSize = 13.sp
            )
        }
    }
}

fun renderStrokesToBitmap(
    strokes: List<StrokeData>,
    canvasSize: IntSize,
    targetWidth: Int = 600,
    targetHeight: Int = 240
): Bitmap {
    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.BLACK)

    val srcW = canvasSize.width.coerceAtLeast(1).toFloat()
    val srcH = canvasSize.height.coerceAtLeast(1).toFloat()
    val scaleX = targetWidth / srcW
    val scaleY = targetHeight / srcH
    val strokeScale = (scaleX + scaleY) * 0.5f

    val paint = Paint().apply {
        color = AndroidColor.WHITE
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 22f * strokeScale
    }

    val dotPaint = Paint().apply {
        color = AndroidColor.WHITE
        isAntiAlias = true
        style = Paint.Style.FILL
    }

    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            canvas.drawCircle(p.x * scaleX, p.y * scaleY, 11f * strokeScale, dotPaint)
        } else {
            val path = AndroidPath()
            path.moveTo(stroke.points.first().x * scaleX, stroke.points.first().y * scaleY)
            for (i in 1 until stroke.points.size) {
                val p = stroke.points[i]
                path.lineTo(p.x * scaleX, p.y * scaleY)
            }
            canvas.drawPath(path, paint)
        }
    }

    return bmp
}
