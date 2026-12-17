package ir.cvh.persiandigit

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.cvh.persiandigit.ml.ImagePreprocessor
import ir.cvh.persiandigit.ml.PersianDigitClassifier
import ir.cvh.persiandigit.ui.AiLabColors
import ir.cvh.persiandigit.ui.DrawingCanvas
import ir.cvh.persiandigit.ui.PersianDigitTheme
import ir.cvh.persiandigit.ui.PersianFormat
import ir.cvh.persiandigit.ui.PipelineAnalysis
import ir.cvh.persiandigit.ui.PipelineAnimationView
import ir.cvh.persiandigit.ui.StrokeData
import ir.cvh.persiandigit.ui.renderStrokesToBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                PersianDigitTheme {
                    PersianDigitApp()
                }
            }
        }
    }
}

@Composable
private fun PersianDigitApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val classifier = remember {
        runCatching { PersianDigitClassifier(context) }.getOrNull()
    }

    DisposableEffect(classifier) {
        onDispose { classifier?.close() }
    }

    var strokes by remember { mutableStateOf<List<StrokeData>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(600, 240)) }
    var galleryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var analysis by remember { mutableStateOf<PipelineAnalysis?>(null) }
    var runCounter by remember { mutableLongStateOf(0L) }

    fun runRecognition(sourceBitmap: Bitmap) {
        if (classifier == null) {
            errorMessage = "فایل مدل شبکه عصبی بارگذاری نشد."
            return
        }
        isProcessing = true
        errorMessage = null

        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val prep = ImagePreprocessor.preprocessAndSegment(sourceBitmap, expectedDigits = 3)
                if (prep.digits.isEmpty()) {
                    return@withContext null
                }
                val inferences = prep.digits.mapIndexed { idx, seg ->
                    classifier.classify(idx, seg.inputTensor)
                }
                val combined = inferences.joinToString("") {
                    PersianFormat.digitChar(it.predictedDigit)
                }
                runCounter += 1L
                PipelineAnalysis(
                    id = runCounter,
                    preprocessing = prep,
                    inferences = inferences,
                    combinedNumberPersian = combined
                )
            }

            isProcessing = false
            if (result == null) {
                errorMessage = "هیچ رقمی در تصویر شناسایی نشد. لطفاً واضح‌تر بکشید یا تصویر دیگری انتخاب کنید."
            } else {
                analysis = result
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    @Suppress("DEPRECATION")
                    val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                    bmp.copy(Bitmap.Config.ARGB_8888, false)
                }.getOrNull()
            }
            if (loaded != null) {
                galleryBitmap = loaded
                strokes = emptyList()
                runRecognition(loaded)
            } else {
                errorMessage = "خطا در خواندن تصویر از گالری."
            }
        }
    }

    Scaffold(
        containerColor = AiLabColors.Background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "تشخیص عدد سه‌رقمی دست‌نویس",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = AiLabColors.TextPrimary
                    )
                    Text(
                        text = "پردازش تصویر + شبکه عصبی CNN روی دستگاه (دیتاست هدی)",
                        fontSize = 12.sp,
                        color = AiLabColors.Cyan
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AiLabColors.SurfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, AiLabColors.Border)
                ) {
                    Text(
                        text = "TFLite",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AiLabColors.Emerald,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Drawing Canvas or Selected Gallery Image Preview
            if (galleryBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black)
                        .border(1.5.dp, AiLabColors.Violet, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = galleryBitmap!!.asImageBitmap(),
                        contentDescription = "تصویر انتخاب‌شده",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                DrawingCanvas(
                    strokes = strokes,
                    onAddStroke = { newStroke ->
                        strokes = strokes + newStroke
                        errorMessage = null
                    },
                    onCanvasMeasured = { size ->
                        if (size.width > 0 && size.height > 0) {
                            canvasSize = size
                        }
                    }
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val bmp = galleryBitmap ?: run {
                            if (strokes.isEmpty()) {
                                errorMessage = "لطفاً ابتدا یک عدد سه‌رقمی بکشید یا تصویری انتخاب کنید"
                                return@Button
                            }
                            renderStrokesToBitmap(strokes, canvasSize)
                        }
                        runRecognition(bmp)
                    },
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AiLabColors.Cyan,
                        contentColor = Color(0xFF071324)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF071324)
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("تشخیص و نمایش مراحل", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }

                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "گالری", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تصویر", fontSize = 12.5.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            strokes = strokes.dropLast(1)
                        }
                    },
                    enabled = strokes.isNotEmpty() && galleryBitmap == null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("بازگشت خط", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        strokes = emptyList()
                        galleryBitmap = null
                        analysis = null
                        errorMessage = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("پاک کردن بوم", fontSize = 12.sp)
                }
            }

            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AiLabColors.Rose.copy(alpha = 0.16f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AiLabColors.Rose.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = errorMessage!!,
                        color = AiLabColors.Rose,
                        fontSize = 12.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            // Animated 4-Stage Neural Network Pipeline
            if (analysis != null) {
                PipelineAnimationView(analysis = analysis!!)
            }
        }
    }
}
