package com.yalkongs.ktx2cal.service

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ML Kit 기반 이미지 OCR (iOS Vision 프레임워크 포팅)
 * 한국어 우선 텍스트 인식
 */
class OCRService {

    private val recognizer = TextRecognition.getClient(
        KoreanTextRecognizerOptions.Builder().build()
    )

    /** Bitmap에서 텍스트 인식 */
    suspend fun recognizeText(bitmap: Bitmap): Result<List<String>> {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val lines = suspendCancellableCoroutine<List<String>> { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        // 위→아래 순 (boundingBox.top 기준)
                        val sortedLines = visionText.textBlocks
                            .flatMap { block -> block.lines }
                            .sortedBy { line -> line.boundingBox?.top ?: 0 }
                            .map { it.text }
                        continuation.resume(sortedLines)
                    }
                    .addOnFailureListener { e ->
                        continuation.resumeWithException(e)
                    }
            }
            Result.success(lines)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** URI에서 Bitmap 로드 후 텍스트 인식 (공유된 이미지 처리) */
    suspend fun recognizeTextFromUri(context: Context, uri: Uri): Result<List<String>> {
        val bitmap = try {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return Result.failure(Exception("이미지를 불러올 수 없습니다."))
        } catch (e: Exception) {
            return Result.failure(Exception("이미지 로드 실패: ${e.message}"))
        }
        return recognizeText(bitmap)
    }
}
