package io.music_assistant.client.auth

import io.music_assistant.client.api.APICommands
import io.music_assistant.client.api.Request
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.utils.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal enum class TvLoginResult { Submitted, Unavailable, Expired, Failed }

/** Run only while the pairing screen owns the original direct connection. */
internal suspend fun pairTelevision(
    client: ServiceClient,
    manager: AuthenticationManager,
    showCode: (String, String) -> Unit,
): TvLoginResult {
    val session = client.sessionState.value as? SessionState.Connected.Direct
        ?: return TvLoginResult.Unavailable
    fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
    suspend fun call(command: String, id: String? = null): JsonObject? {
        if (client.sessionState.value !== session) return null
        val args = id?.let { buildJsonObject { put("pair_id", it) } }
        return withTimeoutOrNull(10_000) {
            client.sendRequest(Request(command = command, args = args)).getOrNull()?.result as? JsonObject
        }
    }

    var pending: String? = null
    try {
        val start = call(APICommands.TV_START) ?: return TvLoginResult.Unavailable
        val id = start.string("pair_id") ?: return TvLoginResult.Unavailable
        pending = id
        val url = start.string("url") ?: return TvLoginResult.Unavailable
        val pin = start.string("pin") ?: return TvLoginResult.Unavailable
        if (!(url.startsWith("https://") || url.startsWith("http://")) ||
            !pin.matches(Regex("[0-9]{6}"))
        ) return TvLoginResult.Failed
        showCode(url, pin)
        return withTimeoutOrNull(180_000) {
            while (true) {
                delay(2_000)
                val reply = call(APICommands.TV_POLL, id) ?: return@withTimeoutOrNull TvLoginResult.Failed
                when (reply.string("status")) {
                    "pending" -> continue
                    "expired" -> return@withTimeoutOrNull TvLoginResult.Expired
                    "approved" -> {
                        val token = reply.string("access_token")
                        currentCoroutineContext().ensureActive()
                        if (token.isNullOrBlank() || client.sessionState.value !== session) {
                            return@withTimeoutOrNull TvLoginResult.Failed
                        }
                        pending = null
                        if (manager.loginWithToken(token).isFailure) return@withTimeoutOrNull TvLoginResult.Failed
                        break
                    }
                    else -> return@withTimeoutOrNull TvLoginResult.Failed
                }
            }
            TvLoginResult.Submitted
        } ?: TvLoginResult.Expired
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return TvLoginResult.Failed
    } finally {
        pending?.let { id ->
            withContext(NonCancellable) {
                withTimeoutOrNull(2_000) { runCatching { call(APICommands.TV_CANCEL, id) } }
            }
        }
    }
}
