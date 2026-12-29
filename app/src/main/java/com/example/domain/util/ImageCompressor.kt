package com.example.domain.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compresses picked gallery photos into compact JPEG Base64 data URLs
 * matching Firestore rules (`^data:image/jpeg;base64,[A-Za-z0-9+/=]+$`, <= 220,000 chars)
 * and safely decodes them back to bytes for Coil rendering.
 */
object ImageCompressor {
    const val MAX_DATA_URL_LENGTH = 220_000
    private const val TARGET_MAX_DATA_URL_LENGTH = 200_000
    private const val DATA_URL_PREFIX = "data:image/jpeg;base64,"
    private val VALID_JPEG_DATA_URL_REGEX = Regex("^data:image/jpeg;base64,[A-Za-z0-9+/=]+$")

    fun isValidJpegDataUrl(value: String?): Boolean {
        if (value.isNullOrBlank() || value.length > MAX_DATA_URL_LENGTH) return false
        return VALID_JPEG_DATA_URL_REGEX.matches(value)
    }

    fun sanitizeJpegDataUrl(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        return if (isValidJpegDataUrl(trimmed)) trimmed else null
    }

    fun decodeJpegDataUrl(dataUrl: String?): ByteArray? {
        val safe = sanitizeJpegDataUrl(dataUrl) ?: return null
        val base64 = safe.removePrefix(DATA_URL_PREFIX)
        return runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
    }

    suspend fun compressUriToJpegDataUrl(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val maxDecodeSide = 1280
            var sampleSize = 1
            while (
                bounds.outWidth / (sampleSize * 2) >= maxDecodeSide ||
                bounds.outHeight / (sampleSize * 2) >= maxDecodeSide
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val original = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@runCatching null

            val attempts = listOf(
                640 to 72,
                560 to 65,
                480 to 58,
                400 to 52,
                320 to 45
            )

            var result: String? = null
            for ((maxDim, quality) in attempts) {
                val scaled = scaleDownIfNeeded(original, maxDim)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (scaled !== original) scaled.recycle()
                val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                val candidate = DATA_URL_PREFIX + encoded
                if (candidate.length <= TARGET_MAX_DATA_URL_LENGTH && isValidJpegDataUrl(candidate)) {
                    result = candidate
                    break
                }
                if (candidate.length <= MAX_DATA_URL_LENGTH && isValidJpegDataUrl(candidate)) {
                    result = candidate
                }
            }
            original.recycle()
            result
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val width = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val matrix = Matrix().apply { postScale(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
