package com.incomebalance.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object CloudStore {
    const val BLOB_ID = "972f20ae-531c-468a-9b62-c8e441c439fc"
    private const val BASE = "https://superjsonblob.com/api/jsonBlob"

    suspend fun fetch(): CloudState = withContext(Dispatchers.IO) {
        try {
            val text = request("GET", "$BASE/$BLOB_ID", null)
            JsonCodec.cloudFromJson(JSONObject(text))
        } catch (e: Exception) {
            throw IOException(friendlyError(e), e)
        }
    }

    suspend fun update(transform: (CloudState) -> CloudState): CloudState = withContext(Dispatchers.IO) {
        var last: Exception? = null
        repeat(3) { attempt ->
            try {
                val current = fetch()
                val changed = transform(current)
                val next = changed.copy(schema = 1, agency = "Max Advertising", updatedAt = System.currentTimeMillis())
                request("PUT", "$BASE/$BLOB_ID", JsonCodec.cloudToJson(next).toString())
                return@withContext next
            } catch (e: Exception) {
                last = e
                if (attempt < 2) delay(500L * (attempt + 1))
            }
        }
        throw IOException(friendlyError(last ?: IOException("Unknown cloud error")), last)
    }

    fun mergeProjects(local: List<Project>, remote: List<Project>): List<Project> {
        val merged = LinkedHashMap<String, Project>()
        local.forEach { merged[it.id] = it }
        remote.forEach { r ->
            val l = merged[r.id]
            if (l == null || r.updatedAt >= l.updatedAt) merged[r.id] = r
        }
        return merged.values.sortedWith(compareByDescending<Project> { it.date }.thenByDescending { it.createdAt })
    }

    private fun request(method: String, url: String, body: String?): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", "IncomeBalance/1.0 (Android)")
            if (body != null) doOutput = true
        }
        if (body != null) {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = connection.responseCode
        val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        connection.disconnect()
        if (code !in 200..299) throw IOException("Cloud server returned HTTP $code")
        if (text.isBlank()) throw IOException("Cloud server returned an empty response")
        return text
    }

    private fun friendlyError(e: Throwable): String {
        val msg = e.message ?: "Cloud connection failed"
        return if (msg.length > 160) msg.take(160) else msg
    }
}
