package com.drhany.smilecamera.models

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads a model only from its pinned URL and only keeps it if the SHA-256 matches, so the app
 * never loads an untrusted file. The build normally bundles the model, and this is the fallback
 * when it is missing.
 */
class ModelDownloadManager(private val context: Context) {

    fun modelFile(spec: ModelVersionManager.ModelSpec): File = File(context.filesDir, spec.name)

    fun isInstalled(spec: ModelVersionManager.ModelSpec): Boolean {
        val file = modelFile(spec)
        if (!file.exists() || file.length() != spec.bytes) return false
        return sha256(file) == spec.sha256
    }

    /** Blocking download; call from a background dispatcher. */
    fun download(spec: ModelVersionManager.ModelSpec): Result<File> {
        return try {
            val connection = URL(spec.url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.requestMethod = "GET"
            connection.inputStream.use { input ->
                val temp = File(context.filesDir, spec.name + ".part")
                temp.outputStream().use { output -> input.copyTo(output) }
                if (sha256(temp) != spec.sha256) {
                    temp.delete()
                    return Result.failure(IllegalStateException("Checksum mismatch, file discarded"))
                }
                val target = modelFile(spec)
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return Result.failure(IllegalStateException("Could not store the model"))
                }
                Result.success(target)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
