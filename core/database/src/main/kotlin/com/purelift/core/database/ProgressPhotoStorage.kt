package com.purelift.core.database

import android.content.Context
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Stores progress photos exclusively in app-private internal storage with a .nomedia marker
 * so they remain hidden from Samsung Gallery and other media scanners.
 */
class ProgressPhotoStorage(context: Context) {
    val photosDir: File = File(context.applicationContext.filesDir, "progress_photos").apply {
        mkdirs()
        File(this, ".nomedia").apply {
            if (!exists()) runCatching { createNewFile() }
        }
    }

    fun createTargetFile(extension: String = "jpg"): File {
        val safeExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "jpg" }
        return File(photosDir, "${UUID.randomUUID()}.$safeExt")
    }

    fun saveFromStream(inputStream: InputStream, extension: String = "jpg"): String {
        val target = createTargetFile(extension)
        target.outputStream().use { out ->
            inputStream.copyTo(out)
        }
        return target.name
    }

    fun resolveFile(relativeFileName: String): File {
        val sanitized = File(relativeFileName).name
        return File(photosDir, sanitized)
    }

    fun deleteFile(relativeFileName: String): Boolean {
        val f = resolveFile(relativeFileName)
        return if (f.exists()) f.delete() else false
    }
}
