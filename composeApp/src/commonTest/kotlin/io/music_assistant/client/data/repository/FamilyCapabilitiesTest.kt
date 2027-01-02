package io.music_assistant.client.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.music_assistant.client.api.ConnectionInfo
import io.music_assistant.client.utils.HttpClientFactory
import io.music_assistant.client.webrtc.WebRTCHttpProxy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FamilyCapabilitiesTest {
    private val address = ConnectionInfo("example.test", 8443, true, "/music/")
    private val fork = """[
        {"command":"auth/tv/start","parameters":[]},
        {"command":"auth/tv/poll","parameters":[{"name":"pair_id"}]},
        {"command":"auth/tv/cancel","parameters":[{"name":"pair_id"}]},
        {"command":"player_queues/family_mode","parameters":[{"name":"queue_id"},{"name":"enabled"},{"name":"user","required":false}]},
        {"command":"player_queues/playback_profile","parameters":[{"name":"queue_id"}]},
        {"command":"player_queues/track_ratings","parameters":[{"name":"provider"},{"name":"item_ids"}]},
        {"command":"player_queues/mark_track_explicit","parameters":[{"name":"provider"},{"name":"item_id"},{"name":"revision"},{"name":"enabled"},{"name":"clean"}]},
        {"command":"player_queues/mark_explicit","parameters":[{"name":"queue_id"},{"name":"queue_item_id"},{"name":"enabled"},{"name":"clean"}]}
    ]"""

    private fun factory(body: String, status: HttpStatusCode = HttpStatusCode.OK) = object : HttpClientFactory {
        override fun create(block: HttpClientConfig<*>.() -> Unit) = HttpClient(MockEngine {
            assertEquals(HttpMethod.Get, it.method)
            assertEquals("https://example.test:8443/music/api-docs/commands.json", it.url.toString())
            assertNull(it.headers[HttpHeaders.Authorization])
            respond(body, status)
        }) { block() }
    }

    @Test
    fun directServerSwitchDoesNotCarryFeaturesOverToStock() = runTest {
        val found = discoverFamilyCapabilities(address, null, factory(fork))
        assertTrue(found.tvLogin && found.guard && found.profile && found.ratings && found.editPlaying && found.editTrack)
        val stock = """[{"command":"auth/login"},{"command":"player_queues/play_media","summary":"auth/tv/start"}]"""
        assertEquals(FamilyCapabilities(), discoverFamilyCapabilities(address, null, factory(stock)))
    }

    @Test
    fun missingCommandsAndIncompatibleArgumentsOnlyHideAffectedFeatures() = runTest {
        val mixed = fork.replace("auth/tv/cancel", "auth/tv/other")
            .replace("queue_item_id", "other_id")
            .replace("\"revision\"", "\"revision_v2\"")
            .replace("\"user\",\"required\":false", "\"user\",\"required\":true")
        assertEquals(
            FamilyCapabilities(profile = true, ratings = true),
            discoverFamilyCapabilities(address, null, factory(mixed)),
        )
    }

    @Test
    fun blockedOrMalformedCatalogueFallsBackToStandardMA() = runTest {
        assertEquals(FamilyCapabilities(), discoverFamilyCapabilities(address, null, factory("<html>Sign in</html>")))
        assertEquals(FamilyCapabilities(), discoverFamilyCapabilities(address, null, factory(fork, HttpStatusCode.Forbidden)))
    }

    @Test
    fun remoteUsesTheConnectedProxyAndNeverOffersDirectPairing() = runTest {
        lateinit var proxy: WebRTCHttpProxy
        proxy = WebRTCHttpProxy(sender = { request ->
            assertEquals("\"/api-docs/commands.json\"", request["path"].toString())
            proxy.dispatchRawResponse(
                """{"type":"http-proxy-response","id":${request["id"]},"status":200,"headers":{},"body":"${fork.encodeToByteArray().toHexString()}"}""",
            )
        })
        val found = discoverFamilyCapabilities(null, proxy, factory("[]"))
        assertTrue(found.guard && found.ratings && found.profile)
        assertFalse(found.tvLogin)
    }
}
