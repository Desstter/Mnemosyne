package com.mnemosyne.sync.neo4j

import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.domain.sync.GraphSyncClient
import com.mnemosyne.core.domain.sync.GraphSyncPlan
import com.mnemosyne.core.domain.sync.GraphSyncResult
import com.mnemosyne.core.domain.sync.GraphSyncSettings
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Pushes the Cypher plan to Neo4j over HTTP. Two wire formats are supported,
 * chosen by the URI scheme the user pastes:
 *
 *  - `http://` / `https://` (self-hosted, port 7474/7473): the classic
 *    transactional API `POST /db/{database}/tx/commit`, which accepts batches
 *    of statements in a single auto-commit transaction.
 *  - `neo4j://`, `neo4j+s://`, `bolt://`, `bolt+s://` (the driver URIs Aura
 *    hands out): Aura does **not** expose the legacy `/tx/commit` endpoint, only
 *    the newer Query API `POST /db/{database}/query/v2` over HTTPS:443, which
 *    takes a single statement per request. We translate the scheme to https/http
 *    and push the statements one by one.
 *
 * Since every statement is an idempotent MERGE, a re-run after a mid-sync
 * failure converges either way. Only ever called from the explicit, opt-in
 * sync flow.
 */
@Singleton
class Neo4jHttpGraphSyncClient @Inject constructor(
    private val timeProvider: TimeProvider,
) : GraphSyncClient {

    override suspend fun push(plan: GraphSyncPlan, settings: GraphSyncSettings): GraphSyncResult =
        withContext(Dispatchers.IO) {
            val endpoint = resolveEndpoint(settings)
            if (endpoint.useQueryApi) {
                // Query API (Aura): one statement per request.
                plan.statements.forEach { statement ->
                    execute(endpoint.url, settings, Neo4jRequestBodies.buildSingle(statement))
                }
            } else {
                // Transactional API (self-hosted): batched.
                plan.statements.chunked(BATCH_SIZE).forEach { batch ->
                    execute(endpoint.url, settings, Neo4jRequestBodies.build(batch))
                }
            }
            GraphSyncResult(
                statementCount = plan.statements.size,
                nodeCount = plan.nodeCount,
                edgeCount = plan.edgeCount,
                syncedAt = timeProvider.nowMillis(),
            )
        }

    private data class Endpoint(val url: URL, val useQueryApi: Boolean)

    /**
     * Maps the user's URI to a reachable HTTP endpoint. Bolt/neo4j driver URIs
     * (what Aura gives you, e.g. `neo4j+s://7d913ae1.databases.neo4j.io`) speak
     * the Query API over HTTPS:443; explicit `http(s)://` URIs keep the classic
     * transactional endpoint.
     */
    private fun resolveEndpoint(settings: GraphSyncSettings): Endpoint {
        val raw = settings.uri.trim().trimEnd('/')
        require(raw.isNotEmpty()) { "Configura la URI de tu base de datos Neo4j." }
        val database = settings.database.trim().ifBlank { "neo4j" }

        val boltScheme = BOLT_SCHEMES.firstOrNull { raw.startsWith(it, ignoreCase = true) }
        if (boltScheme != null) {
            val host = raw.substring(boltScheme.length)
            // The +s / +ssc variants are TLS; plain neo4j:// and bolt:// are not.
            val httpScheme = if (boltScheme.contains("+s")) "https://" else "http://"
            return Endpoint(URL("$httpScheme$host/db/$database/query/v2"), useQueryApi = true)
        }

        require(raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)) {
            "La URI debe empezar por neo4j+s://, neo4j://, bolt://, http:// o https://"
        }
        return Endpoint(URL("$raw/db/$database/tx/commit"), useQueryApi = false)
    }

    private fun execute(endpoint: URL, settings: GraphSyncSettings, body: String) {
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            if (settings.username.isNotBlank()) {
                val credentials = Base64.getEncoder().encodeToString(
                    "${settings.username}:${settings.password}".toByteArray(Charsets.UTF_8),
                )
                connection.setRequestProperty("Authorization", "Basic $credentials")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val responseText = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                throw IOException("Neo4j respondió HTTP $status: ${responseText.take(300)}")
            }
            val errors = JSONObject(responseText).optJSONArray("errors")
            if (errors != null && errors.length() > 0) {
                val first = errors.getJSONObject(0)
                throw IOException(
                    "Neo4j rechazó la transacción: ${first.optString("code")} — " +
                        first.optString("message").take(300),
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val BATCH_SIZE = 200
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 60_000
        // Longest first so `neo4j+ssc://` matches before `neo4j://`.
        val BOLT_SCHEMES = listOf(
            "neo4j+ssc://", "neo4j+s://", "neo4j://",
            "bolt+ssc://", "bolt+s://", "bolt://",
        )
    }
}

/**
 * Hand-rolled JSON for the request side so the encoding is testable on the
 * JVM (the org.json bundled with unit tests is a stub).
 */
internal object Neo4jRequestBodies {

    /** `{"statements":[{"statement":"MERGE ..."}, ...]}` — without trailing `;`. */
    fun build(statements: List<String>): String =
        statements.joinToString(prefix = "{\"statements\":[", postfix = "]}", separator = ",") {
            "{\"statement\":${encode(it.trim().removeSuffix(";"))}}"
        }

    /** Query API body: a single `{"statement":"MERGE ..."}` — without trailing `;`. */
    fun buildSingle(statement: String): String =
        "{\"statement\":${encode(statement.trim().removeSuffix(";"))}}"

    private fun encode(value: String): String = buildString(value.length + 2) {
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
}
