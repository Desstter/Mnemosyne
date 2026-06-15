package com.mnemosyne.core.data.llm

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.delay

/**
 * HTTP error from an LLM/STT provider carrying the status code, so the retry
 * policy can tell a transient 429/5xx from a permanent 4xx.
 */
internal class LlmHttpException(val status: Int, message: String) : IOException(message) {
    /** Rate limits and server errors are worth retrying; client errors are not. */
    val isRetryable: Boolean get() = status == 408 || status == 409 || status == 429 || status in 500..599
}

/**
 * Minimal HTTP/JSON plumbing shared by the LLM clients. Same dependency-free
 * approach as the Neo4j sync client: HttpURLConnection plus hand-rolled JSON
 * encoding so the request side is testable on the JVM.
 */
internal object LlmHttp {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 120_000

    /**
     * Runs [block] with exponential backoff, retrying only on transient
     * failures: rate limits / server errors ([LlmHttpException.isRetryable])
     * and raw network [IOException]s. Permanent client errors (4xx) and empty
     * responses surfaced as [LlmHttpException] with a non-retryable status
     * fail fast. Shared by every provider so retry behavior is uniform.
     */
    suspend fun <T> withRetry(
        attempts: Int = 3,
        baseDelayMs: Long = 1_500L,
        block: suspend () -> T,
    ): T {
        var lastError: IOException? = null
        repeat(attempts) { attempt ->
            try {
                return block()
            } catch (error: LlmHttpException) {
                if (!error.isRetryable) throw error
                lastError = error
            } catch (error: IOException) {
                lastError = error
            }
            if (attempt < attempts - 1) delay(baseDelayMs * (1L shl attempt))
        }
        throw lastError ?: IOException("El proveedor no respondió tras $attempts intentos")
    }

    fun postJson(endpoint: URL, headers: Map<String, String>, body: String): String {
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val responseText = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                throw LlmHttpException(status, "El proveedor LLM respondió HTTP $status: ${responseText.take(300)}")
            }
            return responseText
        } finally {
            connection.disconnect()
        }
    }

    /**
     * multipart/form-data POST (audio uploads for transcription). Same
     * dependency-free HttpURLConnection approach as [postJson].
     */
    fun postMultipart(
        endpoint: URL,
        headers: Map<String, String>,
        fields: Map<String, String>,
        fileFieldName: String,
        fileName: String,
        fileMimeType: String,
        fileBytes: ByteArray,
    ): String {
        val boundary = "mnemosyne-${System.currentTimeMillis()}"
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { output ->
                fields.forEach { (name, value) ->
                    output.write(
                        (
                            "--$boundary\r\n" +
                                "Content-Disposition: form-data; name=\"$name\"\r\n\r\n" +
                                "$value\r\n"
                            ).toByteArray(Charsets.UTF_8),
                    )
                }
                output.write(
                    (
                        "--$boundary\r\n" +
                            "Content-Disposition: form-data; name=\"$fileFieldName\"; filename=\"$fileName\"\r\n" +
                            "Content-Type: $fileMimeType\r\n\r\n"
                        ).toByteArray(Charsets.UTF_8),
                )
                output.write(fileBytes)
                output.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode
            val responseText = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                throw IOException("El proveedor STT respondió HTTP $status: ${responseText.take(300)}")
            }
            return responseText
        } finally {
            connection.disconnect()
        }
    }

    /** JSON string literal with the required escapes. */
    fun encode(value: String): String = buildString(value.length + 2) {
        append('"')
        value.forEach { char ->
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char == '\n' -> append("\\n")
                char == '\r' -> append("\\r")
                char == '\t' -> append("\\t")
                char < ' ' -> append("\\u%04x".format(char.code))
                else -> append(char)
            }
        }
        append('"')
    }

    /**
     * LLMs often wrap JSON in ```json fences even when asked not to; strip
     * them so org.json can parse the document.
     */
    fun stripCodeFences(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    /**
     * Parses an LLM JSON document tolerating truncation: a completion cut off
     * by max_tokens loses the closing brackets and would otherwise throw the
     * whole result away. Recovers by cutting at the last complete object of
     * the array and closing the document.
     */
    fun parseJsonObjectLenient(raw: String): org.json.JSONObject {
        val cleaned = stripCodeFences(raw)
        try {
            return org.json.JSONObject(cleaned)
        } catch (original: org.json.JSONException) {
            var cut = cleaned.lastIndexOf('}')
            var attempts = 0
            while (cut > 0 && attempts < 40) {
                val candidate = cleaned.substring(0, cut + 1) + "]}"
                try {
                    return org.json.JSONObject(candidate)
                } catch (_: org.json.JSONException) {
                    cut = cleaned.lastIndexOf('}', cut - 1)
                    attempts++
                }
            }
            throw original
        }
    }
}
