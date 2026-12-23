package com.metawiz.securedot.ml

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

// Bundled models: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
// https://developers.google.com/ml-kit/vision/barcode-scanning/android
class MlKitExtractor(private val context: Context) {
    suspend fun read(uri: Uri): String = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val image = InputImage.fromFilePath(context, uri)
        val codes = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).use { scanner ->
            scanner.process(image).await().mapNotNull { it.rawValue }.distinct()
        }
        val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use {
            it.process(image).await().text
        }
        val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()).use {
            it.process(image).await().text
        }
        (codes + listOf(latin, devanagari)).filter { it.isNotBlank() }.distinct().joinToString("\n")
    }
}
