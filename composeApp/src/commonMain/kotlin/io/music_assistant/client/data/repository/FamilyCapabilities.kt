package io.music_assistant.client.data.repository

import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import io.music_assistant.client.api.APICommands
import io.music_assistant.client.api.ConnectionInfo
import io.music_assistant.client.utils.HttpClientFactory
import io.music_assistant.client.utils.myJson
import io.music_assistant.client.webrtc.WebRTCHttpProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable

private const val COMMANDS_PATH = "/api-docs/commands.json"
private const val MAX_BYTES = 2 * 1024 * 1024

/** Command availability is independent of the viewer's permissions and MA version. */
internal data class FamilyCapabilities(
    val tvLogin: Boolean = false,
    val guard: Boolean = false,
    val profile: Boolean = false,
    val ratings: Boolean = false,
    val editTrack: Boolean = false,
    val editPlaying: Boolean = false,
) {
    val hasQueueFeatures get() = guard || profile || ratings || editPlaying
}

@Serializable
private data class Command(val command: String, val parameters: List<Parameter> = emptyList())

@Serializable
private data class Parameter(val name: String, val required: Boolean = false)

private fun parseCommands(bytes: ByteArray, direct: Boolean): FamilyCapabilities {
    require(bytes.size <= MAX_BYTES)
    val commands = myJson.decodeFromString<List<Command>>(bytes.decodeToString()).associateBy { it.command }
    fun supports(name: String, vararg args: String): Boolean {
        val params = commands[name]?.parameters ?: return false
        return args.all { arg -> params.any { it.name == arg } } &&
            params.none { it.required && (it.name !in args || it.name == "clean") }
    }
    return FamilyCapabilities(
        tvLogin = direct && supports(APICommands.TV_START) &&
            supports(APICommands.TV_POLL, "pair_id") && supports(APICommands.TV_CANCEL, "pair_id"),
        guard = supports("player_queues/family_mode", "queue_id", "enabled"),
        profile = supports("player_queues/playback_profile", "queue_id"),
        ratings = supports("player_queues/track_ratings", "provider", "item_ids"),
        editTrack = supports("player_queues/mark_track_explicit", "provider", "item_id", "revision", "enabled", "clean"),
        editPlaying = supports("player_queues/mark_explicit", "queue_id", "queue_item_id", "enabled", "clean"),
    )
}

/** Read MA's public command catalogue without starting a pairing or probing any writes. */
internal suspend fun discoverFamilyCapabilities(
    direct: ConnectionInfo?,
    proxy: WebRTCHttpProxy?,
    factory: HttpClientFactory,
): FamilyCapabilities = withContext(Dispatchers.Default) {
    try {
        withTimeoutOrNull(5_000) {
            val bytes = if (direct != null) {
                val client = factory.create { followRedirects = false }
                try {
                    client.prepareGet(direct.webUrl + COMMANDS_PATH).execute { response ->
                        check(response.status.isSuccess())
                        response.bodyAsChannel().readRemaining(MAX_BYTES + 1L).readByteArray()
                    }
                } finally {
                    client.close()
                }
            } else {
                val response = checkNotNull(proxy).get(COMMANDS_PATH)
                check(response.status in 200..299)
                response.body
            }
            parseCommands(bytes, direct != null)
        } ?: FamilyCapabilities()
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        // Some reverse proxies don't expose API documentation. Normal MA still works.
        FamilyCapabilities()
    }
}
