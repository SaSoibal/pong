package com.pixo.companion.privacy

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pixo.companion.core.model.RedactionStats
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class MaskedScreenshot(
    val redactedText: String,
    val maskedBitmap: Bitmap,
    val webpBase64: String,
    val stats: RedactionStats
)

/**
 * Runs on-device ML Kit OCR v2, paints solid black boxes over sensitive text lines
 * BEFORE compressing the bitmap to <=1024px WebP for upload.
 */
class LocalOcrShield(
    private val redactor: PiiRedactor = PiiRedactor()
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun processScreenshot(
        sourceBitmap: Bitmap,
        customKeywords: Set<String> = emptySet(),
        maxLongEdgePx: Int = 1024
    ): MaskedScreenshot {
        val scaled = scaleDownIfNeeded(sourceBitmap, maxLongEdgePx)
        val mutable = scaled.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val maskPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        val visionText = recognizeText(mutable)
        val fullTextBuilder = StringBuilder()
        var totalMasked = 0
        val matchedTypes = mutableSetOf<String>()

        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val lineRedaction = redactor.redact(line.text, customKeywords)
                if (lineRedaction.stats.maskedCount > 0) {
                    totalMasked += lineRedaction.stats.maskedCount
                    matchedTypes.addAll(lineRedaction.stats.types)
                    line.boundingBox?.let { rect ->
                        val padded = Rect(
                            (rect.left - 6).coerceAtLeast(0),
                            (rect.top - 4).coerceAtLeast(0),
                            (rect.right + 6).coerceAtMost(mutable.width),
                            (rect.bottom + 4).coerceAtMost(mutable.height)
                        )
                        canvas.drawRect(padded, maskPaint)
                    }
                }
                fullTextBuilder.appendLine(lineRedaction.redactedText)
            }
        }

        val webpBytes = encodeWebp(mutable, quality = 75)
        val base64 = Base64.encodeToString(webpBytes, Base64.NO_WRAP)

        return MaskedScreenshot(
            redactedText = fullTextBuilder.toString().trim(),
            maskedBitmap = mutable,
            webpBase64 = base64,
            stats = RedactionStats(
                maskedCount = totalMasked,
                types = matchedTypes.sorted()
            )
        )
    }

    private suspend fun recognizeText(bitmap: Bitmap) =
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(input)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }
        }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxLongEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxLongEdge) return bitmap
        val ratio = maxLongEdge.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun encodeWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, quality, out)
        return out.toByteArray()
    }
}
