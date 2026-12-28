package com.starxi.meowledger.data

import android.content.Context
import android.net.Uri
import java.io.File

object LocalAssetStorage {
    private const val DIR_NAME = "custom_assets"

    private fun assetDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun copyUriToPrivateFile(context: Context, uri: Uri, targetFileName: String): String? {
        return try {
            val dir = assetDir(context)
            val target = File(dir, targetFileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun deleteFileIfExists(path: String) {
        if (path.isBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }
}
