package io.sonora.feature.connect.cast

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import projectcommon.error.TechnicalException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * The YouTube app's remote-control ("lounge") API, as YouTube's own senders use it: trade the TV's screen id for a
 * lounge token, bind a remote session, then set its playlist to one video.
 */
internal object YoutubeLounge {
    private const val BASE = "https://www.youtube.com/api/lounge"

    fun play(screenId: String, videoId: String, startMs: Long) {
        val token = post("$BASE/pairing/get_lounge_token_batch", mapOf("screen_ids" to screenId), loungeToken = null)
            .let { Json.parseToJsonElement(it) as? JsonObject }
            ?.let { (it["screens"] as? JsonArray)?.firstOrNull() as? JsonObject }
            ?.string("loungeToken")
            ?: throw TechnicalException("E96008", "YouTube gave no lounge token for the cast device")
        val rid = AtomicInteger(Random.nextInt(10_000, 80_000))
        val bound = post(
            "$BASE/bc/bind?" + query(mapOf("RID" to rid.getAndIncrement().toString(), "VER" to "8", "CVER" to "1")),
            mapOf(
                "device" to "REMOTE_CONTROL",
                "id" to UUID.randomUUID().toString(),
                "name" to "Sonora",
                "mdx-version" to "3",
                "pairing_type" to "cast",
                "app" to "android-phone-13.14.55",
            ),
            token,
        )
        val sid = Regex(""""c","(.*?)",""").find(bound)?.groupValues?.get(1)
        val gsession = Regex(""""S","(.*?)"]""").find(bound)?.groupValues?.get(1)
        if (sid == null || gsession == null) throw TechnicalException("E96009", "YouTube's lounge bind gave no session")
        post(
            "$BASE/bc/bind?" + query(mapOf("SID" to sid, "gsessionid" to gsession, "RID" to rid.getAndIncrement().toString(), "VER" to "8", "CVER" to "1")),
            mapOf(
                "count" to "1",
                "req0__sc" to "setPlaylist",
                "req0_videoId" to videoId,
                "req0_listId" to "",
                "req0_currentTime" to (startMs / 1000).toString(),
                "req0_currentIndex" to "-1",
                "req0_audioOnly" to "false",
            ),
            token,
        )
    }

    private fun post(url: String, form: Map<String, String>, loungeToken: String?): String {
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.doOutput = true
            c.setRequestProperty("Origin", "https://www.youtube.com")
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            loungeToken?.let { c.setRequestProperty("X-YouTube-LoungeId-Token", it) }
            c.outputStream.use { it.write(query(form).toByteArray()) }
            val status = c.responseCode
            if (status !in 200..299) throw TechnicalException("E96010", "YouTube's lounge answered HTTP $status")
            return c.inputStream.use { String(it.readBytes()) }
        } finally {
            c.disconnect()
        }
    }

    private fun query(params: Map<String, String>) =
        params.entries.joinToString("&") { (k, v) -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }
}
