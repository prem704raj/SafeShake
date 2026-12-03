package com.premraj.safeshake.recording

import com.premraj.safeshake.BuildConfig
import com.premraj.safeshake.tracking.TrackingHttpError
import com.premraj.safeshake.tracking.TrackingPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class RecordingBackupApi {
    suspend fun upload(item: SavedRecording, audio: ByteArray) = request(item, "PUT", audio)
    suspend fun delete(item: SavedRecording) = request(item, "DELETE", null)
    private suspend fun request(item: SavedRecording, method: String, audio: ByteArray?) = withContext(Dispatchers.IO) {
        val session = requireNotNull(item.backup)
        require(TrackingPolicy.endpoint(session.endpoint, BuildConfig.DEBUG) != null && RecordingPolicy.validId(item.id))
        val connection = URL("${session.endpoint}/v1/audio/${item.id}").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false; connection.connectTimeout = 10_000; connection.readTimeout = 10_000
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer ${session.writer}")
            if (audio != null) {
                require(audio.size <= RecordingPolicy.MAX_CLIP_BYTES)
                connection.doOutput = true; connection.setRequestProperty("Content-Type", "audio/mp4")
                connection.setRequestProperty("X-Clip-Duration-Ms", item.durationMs.toString())
                connection.setRequestProperty("X-Clip-Created-At", item.createdAt.toString())
                connection.setFixedLengthStreamingMode(audio.size)
                connection.outputStream.use { it.write(audio) }
            }
            if (connection.responseCode !in 200..299) throw TrackingHttpError(connection.responseCode)
        } finally { connection.disconnect() }
    }
}
