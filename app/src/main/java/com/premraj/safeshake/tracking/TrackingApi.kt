package com.premraj.safeshake.tracking

import com.premraj.safeshake.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class TrackingHttpError(val status: Int) : Exception("Tracking request failed ($status)")

class TrackingApi {
    suspend fun create(session: TrackingSession): JSONObject = request(session, "/v1/sessions", "POST", null,
        JSONObject().put("readerToken", session.reader).put("writerToken", session.writer).put("expiresAt", session.expiresAt))
    suspend fun update(session: TrackingSession): JSONObject = request(session, "/v1/session", "PUT", session.writer,
        JSONObject().put("state", session.state).also { if (session.state == "active" && session.point != null) {
            it.put("sequence", session.sequence).put("point", session.point.json())
        } })
    suspend fun view(session: TrackingSession): JSONObject = request(session, "/v1/view", "GET", session.reader, null)
    suspend fun acknowledge(session: TrackingSession): JSONObject = request(session, "/v1/ack", "POST", session.reader, JSONObject())
    private suspend fun request(session: TrackingSession, path: String, method: String, token: String?, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        require(TrackingPolicy.endpoint(session.endpoint, BuildConfig.DEBUG) != null)
        val connection = URL(session.endpoint + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000; connection.readTimeout = 10_000
            connection.requestMethod = method
            connection.setRequestProperty("Accept", "application/json")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw TrackingHttpError(status)
            val text = connection.inputStream.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= 8192)
                    output.write(buffer, 0, count)
                }
                String(output.toByteArray(), Charsets.UTF_8)
            }
            JSONObject(text)
        } finally { connection.disconnect() }
    }
}
