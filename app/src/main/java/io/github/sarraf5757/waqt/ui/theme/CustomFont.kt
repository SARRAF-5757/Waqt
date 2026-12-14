// Stores the user-picked font file in app storage and loads it as a Compose font family

package io.github.sarraf5757.waqt.ui.theme

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import java.io.File

/**
 * `object` = a singleton: one instance, plain functions called as CustomFont.xxx().
 * The stored preference ("fontFile") is just the file name inside fontsDir(); the
 * name is prefixed with the import time so each import gets a unique path.
 */
object CustomFont {

    private const val DIRECTORY_NAME = "fonts"

    /** Directory under the app's private files where imported fonts live */
    fun fontsDir(context: Context): File {
        return File(context.filesDir, DIRECTORY_NAME)
    }

    /** Full path for a stored font name, or null when no custom font is set */
    fun fileFor(context: Context, storedName: String): File? {
        if (storedName.isEmpty()) return null
        return File(fontsDir(context), storedName)
    }

    /** "1731650000000-Inter.ttf" -> "Inter.ttf" for display in Settings */
    fun displayName(storedName: String): String {
        val dash = storedName.indexOf('-')
        if (dash < 0) return storedName
        return storedName.substring(dash + 1)
    }

    /**
     * Copies the picked document into fontsDir(), checks that Android can actually
     * load it as a font, and removes any previously imported font.
     * Returns the stored name on success or null when the file is not a usable font.
     * Call from a background thread (file IO).
     */
    fun importFromUri(context: Context, uri: Uri): String? {
        val directory = fontsDir(context)
        directory.mkdirs()
        val target = File(directory, System.currentTimeMillis().toString() + "-" + safeDisplayName(context, uri))

        try {
            val input = context.contentResolver.openInputStream(uri)
            if (input == null) return null
            // `use` closes the stream when the block ends, like an RAII guard
            input.use { source ->
                target.outputStream().use { sink -> source.copyTo(sink) }
            }
        } catch (e: Exception) {
            target.delete()
            return null
        }

        // Typeface.Builder.build() returns null for anything that is not a valid TTF/OTF
        val typeface = android.graphics.Typeface.Builder(target).build()
        if (typeface == null) {
            target.delete()
            return null
        }

        // Only keep the newest font
        val files = directory.listFiles()
        if (files != null) {
            for (file in files) {
                if (file.name != target.name) file.delete()
            }
        }
        return target.name
    }

    /** Removes every imported font; the caller resets the preference */
    fun deleteAll(context: Context) {
        val files = fontsDir(context).listFiles()
        if (files != null) {
            for (file in files) file.delete()
        }
    }

    /**
     * Loads the stored file as a Compose FontFamily; null when the file is missing or broken
     * so the theme can fall back to the system font instead of crashing.
     */
    fun loadFontFamily(file: File): FontFamily? {
        if (!file.exists()) return null
        val typeface = android.graphics.Typeface.Builder(file).build()
        if (typeface == null) return null
        return FontFamily(Typeface(typeface))
    }

    /** The document's display name with anything that is not a safe file-name character replaced */
    private fun safeDisplayName(context: Context, uri: Uri): String {
        var name = "font.ttf"
        val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null) {
            cursor.use { rows ->
                if (rows.moveToFirst()) {
                    val value = rows.getString(0)
                    if (value != null && value.isNotEmpty()) name = value
                }
            }
        }

        val builder = StringBuilder()
        for (character in name) {
            val allowed = character.isLetterOrDigit() || character == '.' || character == '_' || character == '-'
            builder.append(if (allowed) character else '_')
        }
        return builder.toString()
    }
}
