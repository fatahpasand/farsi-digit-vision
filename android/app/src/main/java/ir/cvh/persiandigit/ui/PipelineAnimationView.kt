package ir.cvh.persiandigit.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.cvh.persiandigit.ml.DigitInferenceResult
import ir.cvh.persiandigit.ml.PreprocessingResult
import ir.cvh.persiandigit.ml.SegmentedDigit
import kotlin.math.roundToInt

data class PipelineAnalysis(
    val id: Long,
    val preprocessing: PreprocessingResult,
    val inferences: List<DigitInferenceResult>,
    val combinedNumberPersian: String
)

private val stageTitles = listOf(
    "۱. پیش‌پردازش",
    "۲. جداسازی",
    "۳. شبکه عصبی",
    "۴. نتیجه"
)

@Composable
fun PipelineAnimationView(
    analysis: PipelineAnalysis,
    modifier: Modifier = Modifier
) {
    var currentStage by remember(analysis.id) { mutableIntStateOf(0) }
    var isPlaying by remember(analysis.id) { mutableStateOf(true) }
    var selectedDigitIdx by remember(analysis.id) { mutableIntStateOf(0) }
    var replayToken by remember(analysis.id) { mutableIntStateOf(0) }
    val stageProgress = remember(analysis.id) { Animatable(0f) }

    LaunchedEffect(analysis.id, currentStage, isPlaying, replayToken) {
        if (!isPlaying) return@LaunchedEffect

        when (currentStage) {
            0 -> {
                stageProgress.snapTo(0f)
                stageProgress.animateTo(1f, animationSpec = tween(1500, easing = LinearEasing))
                if (isPlaying) currentStage = 1
            }

            1 -> {
                stageProgress.snapTo(0f)
                stageProgress.animateTo(1f, animationSpec = tween(1400, easing = FastOutSlowInEasing))
                if (isPlaying) {
                    selectedDigitIdx = 0
                    currentStage = 2
                }
            }

            2 -> {
                val count = analysis.inferences.size.coerceAtLeast(1)
                for (d in selectedDigitIdx until count) {
                    if (!isPlaying) break
                    selectedDigitIdx = d
                    stageProgress.snapTo(0f)
                    stageProgress.animateTo(1f, animationSpec = tween(1500, easing = FastOutSlowInEasing))
                }
                if (isPlaying) currentStage = 3
            }

            3 -> {
                stageProgress.snapTo(0f)
                stageProgress.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
                isPlaying = false
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = AiLabColors.Surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, AiLabColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Stage pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                stageTitles.forEachIndexed { index, title ->
                    val active = index == currentStage
                    val completed = index < currentStage
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                isPlaying = false
                                currentStage = index
                                replayToken++
                            },
                        color = when {
                            active -> AiLabColors.Cyan.copy(alpha = 0.22f)
                            completed -> AiLabColors.Emerald.copy(alpha = 0.14f)
                            else -> AiLabColors.SurfaceElevated
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            when {
                                active -> AiLabColors.Cyan
                                completed -> AiLabColors.Emerald.copy(alpha = 0.6f)
                                else -> AiLabColors.Border
                            }
                        )
                    ) {
                        Text(
                            text = title,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                active -> AiLabColors.Cyan
                                completed -> AiLabColors.Emerald
                                else -> AiLabColors.TextMuted
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
                        )
                    }
                }
            }

            // Playback controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            if (currentStage == 3 && !isPlaying && stageProgress.value >= 0.99f) {
                                currentStage = 0
                                selectedDigitIdx = 0
                                isPlaying = true
                                replayToken++
                            } else {
                                isPlaying = !isPlaying
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = AiLabColors.Cyan.copy(alpha = 0.2f),
                            contentColor = AiLabColors.Cyan
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "توقف" else "پخش"
                        )
                    }

                    FilledTonalIconButton(
                        onClick = {
                            isPlaying = false
                            currentStage = (currentStage - 1).coerceAtLeast(0)
                        },
                        enabled = currentStage > 0,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "مرحله قبل")
                    }

                    FilledTonalIconButton(
                        onClick = {
                            isPlaying = false
                            currentStage = (currentStage + 1).coerceAtMost(3)
                        },
                        enabled = currentStage < 3,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "مرحله بعد")
                    }

                    FilledTonalIconButton(
                        onClick = {
                            currentStage = 0
                            selectedDigitIdx = 0
                            isPlaying = true
                            replayToken++
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = "پخش مجدد")
                    }
                }

                OutlinedButton(
                    onClick = {
                        isPlaying = false
                        currentStage = 3
                        replayToken++
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = AiLabColors.Amber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("حالت فوری", fontSize = 12.sp, color = AiLabColors.Amber)
                }
            }

            // Stage body
            val progressValue = if (!isPlaying && currentStage == 3) 1f else stageProgress.value

            AnimatedContent(targetState = currentStage, label = "pipelineStage") { stage ->
                when (stage) {
                    0 -> PreprocessingStage(
                        preprocessing = analysis.preprocessing,
                        progress = if (currentStage == 0) progressValue else 1f
                    )

                    1 -> SegmentationStage(
                        preprocessing = analysis.preprocessing,
                        progress = if (currentStage == 1) progressValue else 1f
                    )

                    2 -> NeuralNetworkStage(
                        digits = analysis.preprocessing.digits,
                        inferences = analysis.inferences,
                        selectedDigitIdx = selectedDigitIdx,
                        onSelectDigit = { idx ->
                            isPlaying = false
                            selectedDigitIdx = idx
                        },
                        progress = if (currentStage == 2 && isPlaying) progressValue else 1f
                    )

                    else -> FinalResultStage(
                        analysis = analysis,
                        progress = if (currentStage == 3 && isPlaying) progressValue else 1f
                    )
                }
            }
        }
    }
}

@Composable
private fun PreprocessingStage(
    preprocessing: PreprocessingResult,
    progress: Float
) {
    val origBmp = remember(preprocessing.originalBitmap) { preprocessing.originalBitmap.asImageBitmap() }
    val blurBmp = remember(preprocessing.blurredBitmap) { preprocessing.blurredBitmap.asImageBitmap() }
    val binBmp = remember(preprocessing.binaryBitmap) { preprocessing.binaryBitmap.asImageBitmap() }

    val activeFilterLabel = when {
        progress < 0.34f -> "۱) تصویر ورودی خاکستری‌شده"
        progress < 0.68f -> "۲) اعمال فیلتر گوسی (حذف نویز)"
        else -> "۳) آستانه‌گذاری اوتسو + مورفولوژی بستن"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "مرحله پیش‌پردازش تصویر: $activeFilterLabel",
            color = AiLabColors.Cyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        val aspect = (preprocessing.originalBitmap.width.toFloat() /
            preprocessing.originalBitmap.height.coerceAtLeast(1).toFloat()).coerceIn(1.2f, 3.2f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(1.dp, AiLabColors.Border, RoundedCornerShape(14.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                // Base: original
                drawImage(image = origBmp, dstSize = dstSize)

                val scanX = (progress * size.width).coerceIn(0f, size.width)
                val blurEnd = (scanX * 1.15f).coerceAtMost(size.width).roundToInt()

                if (blurEnd > 0) {
                    val srcBlurW = ((blurEnd / size.width) * blurBmp.width).roundToInt().coerceIn(1, blurBmp.width)
                    drawImage(
                        image = blurBmp,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(srcBlurW, blurBmp.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(blurEnd, dstSize.height)
                    )
                }

                val binEnd = ((progress - 0.18f).coerceAtLeast(0f) / 0.82f * size.width).roundToInt()
                if (binEnd > 0) {
                    val srcBinW = ((binEnd / size.width) * binBmp.width).roundToInt().coerceIn(1, binBmp.width)
                    drawImage(
                        image = binBmp,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(srcBinW, binBmp.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(binEnd, dstSize.height)
                    )
                }

                // Glowing vertical scanner beam
                if (progress < 0.99f) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, AiLabColors.Cyan.copy(alpha = 0.65f), Color.Transparent),
                            startX = scanX - 24f,
                            endX = scanX + 24f
                        ),
                        topLeft = Offset((scanX - 24f).coerceAtLeast(0f), 0f),
                        size = Size(48f, size.height)
                    )
                    drawLine(
                        color = AiLabColors.Cyan,
                        start = Offset(scanX, 0f),
                        end = Offset(scanX, size.height),
                        strokeWidth = 3f
                    )
                }
            }
        }

        // Mini step previews
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniStageThumbnail("ورودی", preprocessing.originalBitmap, progress >= 0.05f, Modifier.weight(1f))
            MiniStageThumbnail("فیلتر گوسی", preprocessing.blurredBitmap, progress >= 0.34f, Modifier.weight(1f))
            MiniStageThumbnail("باینری اوتسو", preprocessing.binaryBitmap, progress >= 0.68f, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniStageThumbnail(
    label: String,
    bitmap: Bitmap,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AiLabColors.SurfaceElevated)
            .border(
                1.dp,
                if (highlighted) AiLabColors.Cyan else AiLabColors.Border,
                RoundedCornerShape(10.dp)
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (highlighted) AiLabColors.Cyan else AiLabColors.TextMuted
        )
    }
}

@Composable
private fun SegmentationStage(
    preprocessing: PreprocessingResult,
    progress: Float
) {
    val binBmp = remember(preprocessing.binaryBitmap) { preprocessing.binaryBitmap.asImageBitmap() }
    val digits = preprocessing.digits

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "جداسازی و نرمال‌سازی ${PersianFormat.toPersianDigits(digits.size.toString())} رقم به ابعاد ۲۸×۲۸",
            color = AiLabColors.Violet,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        val aspect = (preprocessing.binaryBitmap.width.toFloat() /
            preprocessing.binaryBitmap.height.coerceAtLeast(1).toFloat()).coerceIn(1.2f, 3.2f)

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(1.dp, AiLabColors.Border, RoundedCornerShape(14.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawImage(
                        image = binBmp,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    )

                    digits.forEachIndexed { idx, digit ->
                        val appearStart = idx * 0.22f
                        val boxAlpha = ((progress - appearStart) / 0.25f).coerceIn(0f, 1f)
                        if (boxAlpha > 0f) {
                            val r = digit.normalizedRect
                            val left = r.left * size.width
                            val top = r.top * size.height
                            val boxW = (r.right - r.left) * size.width
                            val boxH = (r.bottom - r.top) * size.height
                            val boxColor = when (idx) {
                                0 -> AiLabColors.Cyan
                                1 -> AiLabColors.Violet
                                else -> AiLabColors.Emerald
                            }
                            drawRoundRect(
                                color = boxColor.copy(alpha = 0.14f * boxAlpha),
                                topLeft = Offset(left, top),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                            drawRoundRect(
                                color = boxColor.copy(alpha = boxAlpha),
                                topLeft = Offset(left, top),
                                size = Size(boxW, boxH),
                                cornerRadius = CornerRadius(8f, 8f),
                                style = Stroke(width = 4f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                digits.forEachIndexed { idx, digit ->
                    val cardScale = ((progress - (0.35f + idx * 0.15f)) / 0.3f).coerceIn(0f, 1f)
                    val animatedScale by animateFloatAsState(
                        targetValue = cardScale,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "segCard$idx"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = 0.7f + 0.3f * animatedScale
                                scaleY = 0.7f + 0.3f * animatedScale
                                alpha = animatedScale
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(AiLabColors.SurfaceElevated)
                            .border(1.dp, AiLabColors.Violet.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Image(
                            bitmap = digit.preview28x28.asImageBitmap(),
                            contentDescription = "رقم ${idx + 1}",
                            filterQuality = FilterQuality.None,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                                .border(1.dp, AiLabColors.Border, RoundedCornerShape(8.dp))
                        )
                        Text(
                            text = "رقم ${PersianFormat.digitChar(idx + 1)} (۲۸×۲۸)",
                            fontSize = 11.sp,
                            color = AiLabColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NeuralNetworkStage(
    digits: List<SegmentedDigit>,
    inferences: List<DigitInferenceResult>,
    selectedDigitIdx: Int,
    onSelectDigit: (Int) -> Unit,
    progress: Float
) {
    val safeIdx = selectedDigitIdx.coerceIn(0, (inferences.size - 1).coerceAtLeast(0))
    val digit = digits.getOrNull(safeIdx)
    val inf = inferences.getOrNull(safeIdx)

    if (digit == null || inf == null) {
        Text("رقمی برای نمایش یافت نشد.", color = AiLabColors.Rose)
        return
    }

    val conv1Alpha = ((progress - 0.08f) / 0.25f).coerceIn(0f, 1f)
    val conv2Alpha = ((progress - 0.32f) / 0.25f).coerceIn(0f, 1f)
    val denseAlpha = ((progress - 0.56f) / 0.22f).coerceIn(0f, 1f)
    val outputAlpha = ((progress - 0.74f) / 0.26f).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Digit selector tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "مسیر عصبی:",
                fontSize = 12.sp,
                color = AiLabColors.TextMuted
            )
            inferences.forEachIndexed { idx, item ->
                val selected = idx == safeIdx
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectDigit(idx) },
                    color = if (selected) AiLabColors.Cyan.copy(alpha = 0.22f) else AiLabColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (selected) AiLabColors.Cyan else AiLabColors.Border
                    )
                ) {
                    Text(
                        text = "رقم ${PersianFormat.digitChar(idx + 1)} (${PersianFormat.digitChar(item.predictedDigit)})",
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) AiLabColors.Cyan else AiLabColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Animated signal flow header
        NeuralSignalBar(progress = progress)

        // Input + Conv1 + Conv2 real feature maps
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Input 28x28
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AiLabColors.SurfaceElevated)
                        .border(1.dp, AiLabColors.Cyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("ورودی", fontSize = 10.sp, color = AiLabColors.Cyan)
                    Image(
                        bitmap = digit.preview28x28.asImageBitmap(),
                        contentDescription = "ورودی ۲۸×۲۸",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black)
                    )
                    Text("28×28", fontSize = 9.sp, color = AiLabColors.TextMuted)
                }

                // Conv1 real 14x14 feature maps
                FeatureMapGridCard(
                    title = "Conv1 (14×14)",
                    maps = inf.conv1Maps,
                    accent = AiLabColors.Cyan,
                    revealAlpha = conv1Alpha,
                    modifier = Modifier.weight(1.2f)
                )

                // Conv2 real 7x7 feature maps
                FeatureMapGridCard(
                    title = "Conv2 (7×7)",
                    maps = inf.conv2Maps,
                    accent = AiLabColors.Violet,
                    revealAlpha = conv2Alpha,
                    modifier = Modifier.weight(1.2f)
                )
            }
        }

        // Dense 32 real activations (glowing neurons)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiLabColors.SurfaceElevated)
                .border(1.dp, AiLabColors.Border, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("لایه پنهان (Dense ۳۲ نورون واقعی)", fontSize = 11.5.sp, color = AiLabColors.Violet)
                Text(
                    text = if (denseAlpha > 0.5f) "فعال" else "در انتظار سیگنال...",
                    fontSize = 10.5.sp,
                    color = AiLabColors.TextMuted
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                val acts = inf.denseActivations
                val cols = 16
                val rows = 2
                val cellW = size.width / cols
                val cellH = size.height / rows

                for (i in acts.indices) {
                    val row = i / cols
                    val col = i % cols
                    val cx = col * cellW + cellW / 2f
                    val cy = row * cellH + cellH / 2f
                    val act = (acts[i] * denseAlpha).coerceIn(0f, 1f)

                    if (act > 0.1f) {
                        drawCircle(
                            color = AiLabColors.Violet.copy(alpha = 0.25f * act),
                            radius = 12f * act + 4f,
                            center = Offset(cx, cy)
                        )
                    }
                    drawCircle(
                        color = lerpColor(Color(0xFF233056), AiLabColors.Amber, act),
                        radius = 5.5f + 2.5f * act,
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        // Output 10 softmax probability bars
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiLabColors.SurfaceElevated)
                .border(1.dp, AiLabColors.Border, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("لایه خروجی (احتمال ارقام ۰ تا ۹)", fontSize = 11.5.sp, color = AiLabColors.Emerald)
                if (outputAlpha > 0.8f) {
                    Text(
                        text = "تشخیص: ${PersianFormat.digitChar(inf.predictedDigit)} (${PersianFormat.percent(inf.confidence)})",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AiLabColors.Emerald
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    for (d in 0..9) {
                        val prob = (inf.probabilities[d] * outputAlpha).coerceIn(0f, 1f)
                        val isWinner = d == inf.predictedDigit && outputAlpha > 0.7f
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 3.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(prob.coerceAtLeast(0.06f))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(
                                            if (isWinner) AiLabColors.Emerald
                                            else AiLabColors.Cyan.copy(alpha = 0.45f)
                                        )
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = PersianFormat.digitChar(d),
                                fontSize = 11.sp,
                                fontWeight = if (isWinner) FontWeight.Bold else FontWeight.Normal,
                                color = if (isWinner) AiLabColors.Emerald else AiLabColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeuralSignalBar(progress: Float) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF090E1D))
    ) {
        val nodes = listOf(0.08f, 0.30f, 0.54f, 0.76f, 0.94f)
        val y = size.height / 2f
        drawLine(
            color = AiLabColors.Border,
            start = Offset(nodes.first() * size.width, y),
            end = Offset(nodes.last() * size.width, y),
            strokeWidth = 3f
        )

        val pulseX = (nodes.first() + (nodes.last() - nodes.first()) * progress) * size.width
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(AiLabColors.Cyan, AiLabColors.Violet, AiLabColors.Emerald)
            ),
            start = Offset(nodes.first() * size.width, y),
            end = Offset(pulseX, y),
            strokeWidth = 4f
        )

        nodes.forEach { nx ->
            val x = nx * size.width
            val lit = pulseX >= x - 6f
            drawCircle(
                color = if (lit) AiLabColors.Amber else AiLabColors.SurfaceElevated,
                radius = if (lit) 6.5f else 5f,
                center = Offset(x, y)
            )
        }

        drawCircle(
            color = Color.White,
            radius = 5f,
            center = Offset(pulseX, y)
        )
    }
}

@Composable
private fun FeatureMapGridCard(
    title: String,
    maps: List<Bitmap>,
    accent: Color,
    revealAlpha: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .graphicsLayer { alpha = 0.25f + 0.75f * revealAlpha }
            .clip(RoundedCornerShape(12.dp))
            .background(AiLabColors.SurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.3f + 0.6f * revealAlpha), RoundedCornerShape(12.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, fontSize = 10.sp, color = accent)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0 until 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0 until 3) {
                        val bmp = maps.getOrNull(row * 3 + col)
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinalResultStage(
    analysis: PipelineAnalysis,
    progress: Float
) {
    val springScale by animateFloatAsState(
        targetValue = if (progress > 0.05f) 1f else 0.6f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "finalScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF10203A), Color(0xFF0D172B))
                )
            )
            .border(1.5.dp, AiLabColors.Emerald.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "عدد سه‌رقمی تشخیص‌داده‌شده",
            fontSize = 14.sp,
            color = AiLabColors.TextMuted
        )

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = analysis.combinedNumberPersian,
                fontSize = 54.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AiLabColors.Emerald,
                modifier = Modifier.graphicsLayer {
                    scaleX = springScale
                    scaleY = springScale
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                analysis.inferences.forEachIndexed { idx, inf ->
                    val seg = analysis.preprocessing.digits.getOrNull(idx)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AiLabColors.Surface)
                            .border(1.dp, AiLabColors.Border, RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (seg != null) {
                            Image(
                                bitmap = seg.preview28x28.asImageBitmap(),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black)
                            )
                        }
                        Column {
                            Text(
                                text = PersianFormat.digitChar(inf.predictedDigit),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = AiLabColors.TextPrimary
                            )
                            Text(
                                text = PersianFormat.percent(inf.confidence),
                                fontSize = 11.sp,
                                color = AiLabColors.Cyan
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun lerpColor(start: Color, end: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * k,
        green = start.green + (end.green - start.green) * k,
        blue = start.blue + (end.blue - start.blue) * k,
        alpha = 1f
    )
}
