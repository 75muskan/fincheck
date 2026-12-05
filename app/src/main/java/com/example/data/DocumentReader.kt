package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.AttachedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "DocumentReader"
private const val MAX_INLINE_BYTES = 15 * 1024 * 1024 // 15 MB safe limit below 20 MB Gemini ceiling
private const val MAX_IMAGE_DIMENSION = 1280

sealed interface DocumentLoadResult {
    data class LoadedAttachment(val attachment: AttachedDocument) : DocumentLoadResult
    data class LoadedText(val fileName: String, val text: String) : DocumentLoadResult
    data class Failure(val message: String) : DocumentLoadResult
}

object DocumentReader {

    suspend fun loadFromUri(context: Context, uri: Uri): DocumentLoadResult =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri).orEmpty().lowercase()
                val fileName = resolveFileName(context, uri)
                val lowerName = fileName.lowercase()

                // Read stream bytes ONCE so single-shot ContentProviders never fail on re-open
                val bytes = readStreamWithLimit(context, uri)
                    ?: return@withContext DocumentLoadResult.Failure(
                        "Unable to open the selected file. Please try picking it again."
                    )

                if (bytes.isEmpty()) {
                    return@withContext DocumentLoadResult.Failure(
                        "The selected file appears to be empty."
                    )
                }

                val isImageByExt = lowerName.endsWith(".jpg") ||
                    lowerName.endsWith(".jpeg") ||
                    lowerName.endsWith(".png") ||
                    lowerName.endsWith(".webp") ||
                    lowerName.endsWith(".bmp") ||
                    lowerName.endsWith(".heic") ||
                    lowerName.endsWith(".heif")

                val isPdf = mimeType == "application/pdf" || lowerName.endsWith(".pdf")
                val isText = mimeType.startsWith("text/") || lowerName.endsWith(".txt")

                when {
                    mimeType.startsWith("image/") || isImageByExt -> decodeImageBytes(uri, fileName, bytes)
                    isPdf -> DocumentLoadResult.LoadedAttachment(
                        AttachedDocument.PdfAttachment(
                            uri = uri,
                            fileName = fileName,
                            bytes = bytes
                        )
                    )
                    isText -> {
                        val text = bytes.toString(Charsets.UTF_8)
                        if (text.isBlank()) {
                            DocumentLoadResult.Failure("The selected text file is empty.")
                        } else {
                            DocumentLoadResult.LoadedText(fileName = fileName, text = text.take(60_000))
                        }
                    }
                    else -> {
                        // Fallback: check PDF magic header or try decoding as image
                        if (bytes.size >= 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
                            bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte()
                        ) {
                            DocumentLoadResult.LoadedAttachment(
                                AttachedDocument.PdfAttachment(uri = uri, fileName = fileName, bytes = bytes)
                            )
                        } else {
                            decodeImageBytes(uri, fileName, bytes)
                        }
                    }
                }
            } catch (e: TooLargeException) {
                DocumentLoadResult.Failure(
                    "File is larger than 15 MB. Please upload a smaller image or PDF."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed loading URI: $uri", e)
                DocumentLoadResult.Failure(
                    e.localizedMessage ?: "Unable to read the selected document."
                )
            }
        }

    private class TooLargeException : Exception()

    private fun readStreamWithLimit(context: Context, uri: Uri): ByteArray? {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        return stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_INLINE_BYTES) {
                    throw TooLargeException()
                }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    private fun decodeImageBytes(uri: Uri, fileName: String, bytes: ByteArray): DocumentLoadResult {
        val rawBitmap = decodeSoftwareBitmap(bytes)
            ?: return DocumentLoadResult.Failure(
                "Could not read this image. Please choose a valid JPG, PNG, or WEBP image."
            )

        val normalized = normalizeForOcr(rawBitmap)
        return DocumentLoadResult.LoadedAttachment(
            AttachedDocument.ImageAttachment(
                uri = uri,
                fileName = fileName,
                bitmap = normalized
            )
        )
    }

    private fun decodeSoftwareBitmap(bytes: ByteArray): Bitmap? {
        // First try standard BitmapFactory with downsampling
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxSide / sample > MAX_IMAGE_DIMENSION * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (decoded != null) return decoded
        }

        // Fallback to ImageDecoder on API 28+ (supports HEIC/AVIF/EXIF rotation cleanly)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return try {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > MAX_IMAGE_DIMENSION) {
                        val scale = MAX_IMAGE_DIMENSION.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder fallback failed", e)
                null
            }
        }
        return null
    }

    /**
     * Scales large images to <= MAX_IMAGE_DIMENSION and flattens alpha onto a crisp white
     * background so transparent PNG documents stay readable when encoded for OCR.
     */
    private fun normalizeForOcr(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        val scaled = if (longest > MAX_IMAGE_DIMENSION) {
            val ratio = MAX_IMAGE_DIMENSION.toFloat() / longest.toFloat()
            val targetW = (source.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }

        val flattened = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flattened)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        return flattened
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Could not query display name for $uri", e)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Uploaded Image"
    }
}
