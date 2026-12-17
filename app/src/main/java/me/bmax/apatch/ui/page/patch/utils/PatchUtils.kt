package me.bmax.apatch.ui.page.patch.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.security.SecureRandom

private val SHELL_METACHARACTERS = setOf(
    ' ', '\t', '\n', '\r',
    '"', '\'', '$', '`', '\\',
    ';', '|', '&', '(', ')',
    '<', '>', '*', '?', '[', ']', '{', '}'
)

enum class SuperKeyValidationError {
    TOO_SHORT,
    TOO_LONG,
    NON_ASCII,
    FORBIDDEN_CHAR,
    MISSING_LETTER_OR_DIGIT,
}

/** Strips line breaks and ASCII control characters without altering printable text. */
fun sanitizeSuperKeyInput(raw: String): String {
    if (raw.none { it < ' ' || it == '\u007F' }) return raw
    return buildString(raw.length) {
        for (c in raw) {
            if (c >= ' ' && c != '\u007F') append(c)
        }
    }
}

fun validateSuperKey(superKey: String): SuperKeyValidationError? {
    if (superKey.length < 8) return SuperKeyValidationError.TOO_SHORT
    if (superKey.length > 63) return SuperKeyValidationError.TOO_LONG
    if (superKey.any { it !in '\u0021'..'\u007E' }) return SuperKeyValidationError.NON_ASCII
    if (superKey.any { it in SHELL_METACHARACTERS }) return SuperKeyValidationError.FORBIDDEN_CHAR
    val hasAsciiLetter = superKey.any { it in 'a'..'z' || it in 'A'..'Z' }
    val hasAsciiDigit = superKey.any { it in '0'..'9' }
    if (!hasAsciiLetter || !hasAsciiDigit) return SuperKeyValidationError.MISSING_LETTER_OR_DIGIT
    return null
}

fun checkSuperKeyValidation(superKey: String): Boolean = validateSuperKey(superKey) == null

fun generateRandomSuperKey(length: Int = 16): String {
    val letters = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val digits = "0123456789"
    val pool = letters + digits
    val rng = SecureRandom()
    val chars = CharArray(length)
    chars[0] = letters[rng.nextInt(letters.length)]
    chars[1] = digits[rng.nextInt(digits.length)]
    for (i in 2 until length) {
        chars[i] = pool[rng.nextInt(pool.length)]
    }
    for (i in chars.lastIndex downTo 1) {
        val j = rng.nextInt(i + 1)
        val tmp = chars[i]
        chars[i] = chars[j]
        chars[j] = tmp
    }
    return String(chars)
}

fun resolveDisplayName(context: Context, uri: Uri): String {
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
    return uri.lastPathSegment?.substringAfterLast('/') ?: uri.toString()
}

fun savePatchedBootToDownloads(
    context: Context,
    sourceFile: File,
    outFilename: String
): String? {
    val outDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val displayPath = File(outDir, outFilename).path

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, outFilename)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            ?: return null
        try {
            sourceFile.inputStream().buffered().use { input ->
                resolver.openOutputStream(outUri)?.buffered()?.use { output ->
                    input.copyTo(output)
                } ?: throw IOException("Failed to open output stream for $outUri")
            }
            val doneValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(outUri, doneValues, null, null)
            displayPath
        } catch (e: IOException) {
            resolver.delete(outUri, null, null)
            null
        }
    } else {
        try {
            if (!outDir.exists()) outDir.mkdirs()
            val target = File(outDir, outFilename)
            sourceFile.inputStream().buffered().use { input ->
                target.outputStream().buffered().use { output ->
                    input.copyTo(output)
                }
            }
            target.path
        } catch (_: IOException) {
            null
        }
    }
}
