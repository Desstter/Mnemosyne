package com.mnemosyne.core.data.embedding

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Vectors live as binary files in app-private storage, outside the relational
 * database, exactly as [com.mnemosyne.core.domain.model.EmbeddingReference]
 * promises. One file per (model, owner); the reference row holds the URI.
 */
@Singleton
class FileVectorStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun save(model: String, key: String, vector: FloatArray): String =
        withContext(Dispatchers.IO) {
            val file = fileFor(model, key)
            file.parentFile?.mkdirs()
            DataOutputStream(file.outputStream().buffered()).use { out ->
                out.writeInt(vector.size)
                vector.forEach(out::writeFloat)
            }
            file.absolutePath
        }

    suspend fun load(path: String): FloatArray? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                FloatArray(input.readInt()) { input.readFloat() }
            }
        }.getOrNull()
    }

    private fun fileFor(model: String, key: String): File {
        val safeModel = model.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeKey = key.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(File(context.filesDir, "embeddings/$safeModel"), "$safeKey.vec")
    }
}
