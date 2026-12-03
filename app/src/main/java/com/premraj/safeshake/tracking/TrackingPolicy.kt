package com.premraj.safeshake.tracking

import java.net.URI
import java.security.SecureRandom
import java.util.Base64

object TrackingPolicy {
    const val SESSION_MS = 2 * 60 * 60 * 1000L
    fun endpoint(value: String, debug: Boolean): String? = runCatching {
        val uri = URI(value.trim().trimEnd('/'))
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null)
        require(uri.rawPath.isNullOrEmpty() && uri.host != null && uri.port in -1..65535 && uri.port != 0)
        require(uri.scheme == "https" || (debug && uri.scheme == "http" && uri.host in listOf("localhost", "127.0.0.1", "10.0.2.2")))
        uri.toASCIIString()
    }.getOrNull()
    fun token(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
    fun usableFix(timestamp: Long, now: Long) = timestamp in (now - 900_000L)..(now + 60_000L)
}
