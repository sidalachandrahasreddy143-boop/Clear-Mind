package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.config.BridgeConfig
import com.example.model.AudioAttachment
import com.example.model.DocumentAttachment
import com.example.model.ImageAttachment
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.max

sealed class AttachmentValidationResult<out T> {
    data class Valid<T>(val value: T) : AttachmentValidationResult<T>()
    data class Invalid(val message: String) : AttachmentValidationResult<Nothing>()
}

object AttachmentValidator {

    fun validateTextInput(
        text: String,
        hasImage: Boolean,
        hasAudio: Boolean,
        hasDocument: Boolean = false
    ): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && !hasImage && !hasAudio && !hasDocument) {
            return "Please describe what\u2019s going on, add a photo or document, or record a voice note first."
        }
        if (text.length > BridgeConfig.MAX_TEXT_LENGTH) {
            return "Your message is longer than the ${BridgeConfig.MAX_TEXT_LENGTH}-character limit."
        }
        return null
    }

    fun validateImageMetadata(mimeType: String?, sizeBytes: Long): String? {
        val normalizedMime = mimeType?.trim()?.lowercase().orEmpty()
        if (normalizedMime !in BridgeConfig.ALLOWED_IMAGE_MIME_TYPES) {
            return "Unsupported image format. Please choose a JPEG, PNG, or WebP image."
        }
        if (sizeBytes <= 0L) {
            return "The selected image appears to be empty."
        }
        if (sizeBytes > BridgeConfig.MAX_IMAGE_BYTES) {
            return "That image is larger than the 10 MB limit. Please choose a smaller photo."
        }
        return null
    }

    fun validateAudioMetadata(mimeType: String?, sizeBytes: Long): String? {
        val normalizedMime = mimeType?.trim()?.lowercase().orEmpty()
        if (normalizedMime !in BridgeConfig.ALLOWED_AUDIO_MIME_TYPES) {
            return "Unsupported audio format. Please choose an M4A, MP3, WAV, OGG, or AAC audio file."
        }
        if (sizeBytes <= 0L) {
            return "The audio file appears to be empty. Please try again."
        }
        if (sizeBytes > BridgeConfig.MAX_AUDIO_BYTES) {
            return "The audio file exceeds the 10 MB size limit."
        }
        return null
    }

    fun validateDocumentMetadata(mimeType: String?, fileName: String?, sizeBytes: Long): String? {
        val effectiveMime = normalizeDocumentMime(mimeType, fileName)
        if (effectiveMime !in BridgeConfig.ALLOWED_DOC_MIME_TYPES) {
            return "Unsupported file type. Please choose a PDF, DOCX, XLSX, PPTX, TXT, or CSV file."
        }
        if (sizeBytes <= 0L) {
            return "The selected document appears to be empty."
        }
        if (sizeBytes > BridgeConfig.MAX_DOC_BYTES) {
            return "That document exceeds the 15 MB size limit."
        }
        return null
    }

    fun loadAndValidateImage(context: Context, uri: Uri): AttachmentValidationResult<ImageAttachment> {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri) ?: inferMimeFromUri(uri)
        val fileInfo = queryDisplayNameAndSize(context, uri)
        val fileName = fileInfo.first ?: "photo_${System.currentTimeMillis()}.jpg"

        val rawBytes = readBoundedBytes(context, uri, BridgeConfig.MAX_IMAGE_BYTES)
            ?: return AttachmentValidationResult.Invalid(
                "Could not read the selected photo, or it exceeded the 10 MB limit."
            )

        val effectiveSize = if (fileInfo.second > 0L) fileInfo.second else rawBytes.size.toLong()
        validateImageMetadata(rawMime, effectiveSize)?.let { error ->
            return AttachmentValidationResult.Invalid(error)
        }

        val bitmap = decodeScaledBitmap(rawBytes, BridgeConfig.MAX_IMAGE_DIMENSION_PX)
            ?: return AttachmentValidationResult.Invalid(
                "Could not decode this image. Please try another JPEG, PNG, or WebP photo."
            )

        return AttachmentValidationResult.Valid(
            ImageAttachment(
                uriString = uri.toString(),
                fileName = fileName,
                mimeType = rawMime.orEmpty().ifBlank { "image/jpeg" },
                sizeBytes = rawBytes.size.toLong(),
                bitmap = bitmap
            )
        )
    }

    fun loadAndValidateAudioUri(context: Context, uri: Uri): AttachmentValidationResult<AudioAttachment> {
        val resolver = context.contentResolver
        val fileInfo = queryDisplayNameAndSize(context, uri)
        val fileName = fileInfo.first ?: "audio_${System.currentTimeMillis()}.m4a"
        val rawMime = resolver.getType(uri) ?: inferAudioMime(fileName, uri)

        val rawBytes = readBoundedBytes(context, uri, BridgeConfig.MAX_AUDIO_BYTES)
            ?: return AttachmentValidationResult.Invalid(
                "Could not read the selected audio file, or it exceeded the 10 MB limit."
            )

        val effectiveSize = if (fileInfo.second > 0L) fileInfo.second else rawBytes.size.toLong()
        validateAudioMetadata(rawMime, effectiveSize)?.let { error ->
            return AttachmentValidationResult.Invalid(error)
        }

        val ext = fileName.substringAfterLast('.', "m4a").lowercase().take(5)
        val cacheDir = File(context.cacheDir, "imported_audio").apply { mkdirs() }
        val localFile = File(cacheDir, "imported_${System.currentTimeMillis()}.$ext")
        localFile.writeBytes(rawBytes)

        return AttachmentValidationResult.Valid(
            AudioAttachment(
                filePath = localFile.absolutePath,
                fileName = fileName,
                mimeType = rawMime.orEmpty().ifBlank { "audio/mp4" },
                sizeBytes = rawBytes.size.toLong(),
                durationMs = 0L
            )
        )
    }

    fun loadAndValidateDocument(context: Context, uri: Uri): AttachmentValidationResult<DocumentAttachment> {
        val resolver = context.contentResolver
        val fileInfo = queryDisplayNameAndSize(context, uri)
        val fileName = fileInfo.first ?: "document_${System.currentTimeMillis()}"
        val rawMime = resolver.getType(uri) ?: inferMimeFromUri(uri)
        val normalizedMime = normalizeDocumentMime(rawMime, fileName)

        val rawBytes = readBoundedBytes(context, uri, BridgeConfig.MAX_DOC_BYTES)
            ?: return AttachmentValidationResult.Invalid(
                "Could not read that document, or it exceeded the 15 MB limit."
            )

        val effectiveSize = if (fileInfo.second > 0L) fileInfo.second else rawBytes.size.toLong()
        validateDocumentMetadata(normalizedMime, fileName, effectiveSize)?.let { error ->
            return AttachmentValidationResult.Invalid(error)
        }

        return when (normalizedMime) {
            "application/pdf" -> AttachmentValidationResult.Valid(
                DocumentAttachment(
                    uriString = uri.toString(),
                    fileName = fileName,
                    mimeType = "application/pdf",
                    sizeBytes = rawBytes.size.toLong(),
                    pdfBytes = rawBytes
                )
            )
            "text/plain", "text/csv", "text/markdown" -> {
                val text = rawBytes.toString(Charsets.UTF_8).trim().take(BridgeConfig.MAX_EXTRACTED_DOC_CHARS)
                if (text.isEmpty()) {
                    AttachmentValidationResult.Invalid("That text file appears to be empty.")
                } else {
                    AttachmentValidationResult.Valid(
                        DocumentAttachment(
                            uriString = uri.toString(),
                            fileName = fileName,
                            mimeType = normalizedMime,
                            sizeBytes = rawBytes.size.toLong(),
                            extractedText = text
                        )
                    )
                }
            }
            else -> {
                val extracted = extractOfficeOpenXmlText(rawBytes, normalizedMime)
                if (extracted.isBlank()) {
                    AttachmentValidationResult.Invalid(
                        "Could not extract readable text from $fileName. Try saving it as PDF or TXT."
                    )
                } else {
                    AttachmentValidationResult.Valid(
                        DocumentAttachment(
                            uriString = uri.toString(),
                            fileName = fileName,
                            mimeType = normalizedMime,
                            sizeBytes = rawBytes.size.toLong(),
                            extractedText = extracted.take(BridgeConfig.MAX_EXTRACTED_DOC_CHARS)
                        )
                    )
                }
            }
        }
    }

    internal fun extractOfficeOpenXmlText(bytes: ByteArray, mimeType: String): String {
        val sb = StringBuilder()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && sb.length < BridgeConfig.MAX_EXTRACTED_DOC_CHARS) {
                    val name = entry.name.lowercase()
                    val isInterestingXml = when {
                        mimeType.contains("wordprocessingml") -> name == "word/document.xml" || name.startsWith("word/header") || name.startsWith("word/footer")
                        mimeType.contains("spreadsheetml") -> name == "xl/sharedstrings.xml" || (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                        mimeType.contains("presentationml") -> name.startsWith("ppt/slides/slide") && name.endsWith(".xml")
                        else -> name.endsWith(".xml")
                    }
                    if (!entry.isDirectory && isInterestingXml) {
                        val xmlText = zis.readBytes().toString(Charsets.UTF_8)
                        val stripped = stripXmlTags(xmlText)
                        if (stripped.isNotBlank()) {
                            sb.append(stripped).append("\n\n")
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {
            return ""
        }
        return sb.toString().trim()
    }

    internal fun stripXmlTags(xml: String): String {
        return xml
            .replace(Regex("</w:p>|</w:tr>|</si>|</a:p>|<row[^>]*>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private fun normalizeDocumentMime(mimeType: String?, fileName: String?): String {
        val raw = mimeType?.trim()?.lowercase().orEmpty()
        if (raw in BridgeConfig.ALLOWED_DOC_MIME_TYPES) return raw
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (ext) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "md" -> "text/markdown"
            else -> raw
        }
    }

    private fun inferAudioMime(fileName: String, uri: Uri): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "m4a", "mp4" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "webm" -> "audio/webm"
            else -> inferMimeFromUri(uri)
        }
    }

    private fun readBoundedBytes(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        var sampleSize = 1
        val largest = max(boundsOptions.outWidth, boundsOptions.outHeight)
        while (largest / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val currentLargest = max(decoded.width, decoded.height)
        val scale = if (currentLargest > maxDimension) {
            maxDimension.toFloat() / currentLargest.toFloat()
        } else {
            1f
        }

        val matrix = Matrix()
        if (scale < 1f) {
            matrix.postScale(scale, scale)
        }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }

        if (matrix.isIdentity) return decoded
        val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (transformed != decoded) {
            decoded.recycle()
        }
        return transformed
    }

    private fun inferMimeFromUri(uri: Uri): String? {
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString())?.lowercase()
        return if (!ext.isNullOrBlank()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } else {
            null
        }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
            return Pair(file?.name, file?.length() ?: -1L)
        }
        var name: String? = null
        var size = -1L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
            // Best-effort metadata lookup
        }
        return Pair(name, size)
    }
}
