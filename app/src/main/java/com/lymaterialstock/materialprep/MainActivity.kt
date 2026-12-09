package com.lymaterialstock.materialprep

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { ScanApp() } } }
    }
}

@Composable
private fun ScanApp() {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    var recognizedText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("將工作單平放在畫面內，確認文字清楚後拍照。") }
    var busy by remember { mutableStateOf(false) }
    var showResult by remember { mutableStateOf(false) }

    if (!hasPermission) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("需要相機權限才能掃描工作單。")
            Spacer(Modifier.height(12.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("授予相機權限") }
        }
    } else if (showResult) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("辨識結果確認", style = MaterialTheme.typography.headlineSmall)
            Text("請核對工作單編號、日期、料號與數量；辨識文字可直接修改。")
            OutlinedTextField(
                value = recognizedText, onValueChange = { recognizedText = it },
                modifier = Modifier.fillMaxWidth().height(360.dp),
                label = { Text("OCR 辨識文字") }, minLines = 10
            )
            Text("目前是 OCR 與相機測試階段，尚未連接 Google Sheets，按鈕不會送出資料。")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showResult = false; status = "可重新拍攝工作單。" }) { Text("重新掃描") }
                Button(onClick = { status = "文字已保留在確認畫面；待完成欄位拆解及後端串接。" }) { Text("確認文字") }
            }
            Text(status, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        CameraScreen(busy = busy, status = status) { imageCapture, executor ->
            if (busy) return@CameraScreen
            busy = true
            status = "正在拍照與辨識，請保持手機穩定…"
            imageCapture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        busy = false
                        status = "相機沒有提供有效影像，請重新拍攝。"
                        return
                    }
                    val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                    try {
                        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        recognizer.process(inputImage)
                            .addOnSuccessListener { visionText ->
                                recognizedText = visionText.text.replace("\u0000", "").replace("\r\n", "\n").trim()
                                status = if (recognizedText.isBlank()) {
                                    "沒有辨識到文字。請調整光線、對焦及紙張角度後重拍。"
                                } else {
                                    "辨識完成，共取得 ${recognizedText.length} 個字元，請核對內容。"
                                }
                                showResult = true
                            }
                            .addOnFailureListener { error ->
                                status = "OCR 辨識失敗：${error.localizedMessage ?: "請重試"}"
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                                recognizer.close()
                                busy = false
                            }
                    } catch (error: Exception) {
                        imageProxy.close()
                        recognizer.close()
                        busy = false
                        status = "影像處理失敗：${error.localizedMessage ?: "請重新拍攝"}"
                    }
                }
                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    status = "拍照失敗：${exception.localizedMessage ?: "請檢查相機"}"
                }
            })
        }
    }
}

@Composable
private fun CameraScreen(
    busy: Boolean,
    status: String,
    onCapture: (ImageCapture, java.util.concurrent.Executor) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) {
        PreviewView(context).also {
            it.scaleType = PreviewView.ScaleType.FILL_CENTER
            it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var flashEnabled by remember { mutableStateOf(false) }
    var cameraStatus by remember { mutableStateOf("正在啟動相機…") }

    LaunchedEffect(previewView, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                cameraStatus = "相機已就緒。點一下文件可重新對焦。"
            } catch (error: Exception) {
                cameraStatus = "相機啟動失敗：${error.localizedMessage ?: "請檢查相機權限"}"
            }
        }, mainExecutor)
    }
    DisposableEffect(lifecycleOwner) {
        onDispose {
            try { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            catch (_: Exception) { /* Camera provider may still be initializing. */ }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("備料即時掃描", style = MaterialTheme.typography.headlineSmall)
        Text("單次拍照；高畫質模式；照片只在記憶體中處理，不存入相簿或暫存檔。")
        AndroidView(
            factory = { previewView },
            update = { view ->
                view.setOnTouchListener { _, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        camera?.let { activeCamera ->
                            val factory = SurfaceOrientedMeteringPointFactory(view.width.toFloat(), view.height.toFloat())
                            val point = factory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                            activeCamera.cameraControl.startFocusAndMetering(action)
                        }
                    }
                    true
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Text(cameraStatus)
        Text(status)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                flashEnabled = !flashEnabled
                imageCapture.flashMode = if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
            }, enabled = !busy) { Text(if (flashEnabled) "關閉閃光燈" else "開啟閃光燈") }
            Button(
                onClick = { onCapture(imageCapture, mainExecutor) },
                enabled = !busy && camera != null,
                modifier = Modifier.weight(1f)
            ) { Text(if (busy) "辨識中…" else "拍照辨識") }
        }
    }
}
