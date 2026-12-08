package com.lymaterialstock.materialprep

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File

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
    var status by remember { mutableStateOf("請將工作單放入畫面，拍照後辨識。") }
    var busy by remember { mutableStateOf(false) }
    var showResult by remember { mutableStateOf(false) }

    if (!hasPermission) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("需要相機權限才能掃描工作單。")
            Spacer(Modifier.height(12.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("開啟相機權限") }
        }
    } else if (showResult) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("辨識結果確認", style = MaterialTheme.typography.headlineSmall)
            Text("請檢查並修改辨識文字，再進行下一步。")
            OutlinedTextField(value = recognizedText, onValueChange = { recognizedText = it }, modifier = Modifier.fillMaxWidth().height(360.dp), label = { Text("工作單辨識文字") }, minLines = 10)
            Text("目前為 OCR 測試版；尚未送出 Google Sheets。")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showResult = false; status = "可重新拍攝工作單。" }) { Text("重新掃描") }
                Button(onClick = { status = "資料已保留在畫面，待串接工作單欄位與送出功能。" }) { Text("確認資料") }
            }
            Text(status, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        CameraScreen(busy = busy, status = status) { imageCapture, executor ->
            if (busy) return@CameraScreen
            busy = true
            status = "正在拍照與辨識…"
            val photoFile = File(context.cacheDir, "scan-${System.currentTimeMillis()}.jpg")
            val output = ImageCapture.OutputFileOptions.Builder(photoFile).build()
            imageCapture.takePicture(output, executor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                    try {
                        val image = InputImage.fromFilePath(context, android.net.Uri.fromFile(photoFile))
                        recognizer.process(image)
                            .addOnSuccessListener { visionText ->
                                recognizedText = visionText.text
                                status = if (recognizedText.isBlank()) "沒有辨識到文字，請重新拍攝。" else "辨識完成，請確認內容。"
                                showResult = true
                            }
                            .addOnFailureListener { error -> status = "辨識失敗：${error.localizedMessage ?: "未知錯誤"}" }
                            .addOnCompleteListener {
                                busy = false
                                recognizer.close()
                                photoFile.delete()
                            }
                    } catch (error: Exception) {
                        busy = false
                        status = "讀取照片失敗：${error.localizedMessage ?: "未知錯誤"}"
                        photoFile.delete()
                        recognizer.close()
                    }
                }
                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    status = "拍照失敗：${exception.message ?: "請檢查相機權限"}"
                    photoFile.delete()
                }
            })
        }
    }
}

@Composable
private fun CameraScreen(busy: Boolean, status: String, onCapture: (ImageCapture, java.util.concurrent.Executor) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val previewView = remember { PreviewView(context).also { it.scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    LaunchedEffect(previewView, lifecycleOwner) {
        val provider = ProcessCameraProvider.getInstance(context).get()
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
    }
    DisposableEffect(lifecycleOwner) {
        onDispose { try { ProcessCameraProvider.getInstance(context).get().unbindAll() } catch (_: Exception) { } }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("備料即時掃描", style = MaterialTheme.typography.headlineSmall)
        Text("單次拍照辨識；完成後自動離開相機，不保留照片。")
        AndroidView(factory = { previewView }, modifier = Modifier.weight(1f).fillMaxWidth())
        Text(status)
        Button(onClick = { onCapture(imageCapture, executor) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "辨識中…" else "拍照辨識")
        }
    }
}
