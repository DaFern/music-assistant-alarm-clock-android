package io.music_assistant.client.updates

import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyReleaseTest {
    private val hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val json = """{
        "tag_name":"v1.0.0-ferny.12","draft":false,"prerelease":false,"body":"New controls",
        "assets":[
            {"name":"MA-Family-arm64.apk","size":3,"digest":"sha256:$hash"},
            {"name":"MA-Family-armeabi-v7a.apk","size":3,"digest":"sha256:$hash",
             "browser_download_url":"https://example.invalid/wrong.apk"}
        ]
    }"""
    private val tv = listOf("armeabi-v7a", "armeabi")

    @Test
    fun choosesRuntimeAbiAndBuildsTheTrustedUrl() {
        val release = assertNotNull(latestRelease(json, 21, tv))
        assertEquals(32L, release.code)
        assertEquals("New controls", release.notes)
        assertEquals(
            "https://github.com/DaFern/music-assistant-alarm-clock-android/releases/download/" +
                "v1.0.0-ferny.12/MA-Family-armeabi-v7a.apk",
            release.url,
        )
        val phone = assertNotNull(latestRelease(json, 31, listOf("arm64-v8a") + tv))
        assertEquals("MA-Family-arm64.apk", phone.url.substringAfterLast('/'))
        assertFailsWith<UnsupportedOperationException> { latestRelease(json, 21, listOf("x86")) }
    }

    @Test
    fun ignoresSameAndOlderBuildsAndRejectsUnusableReleases() {
        assertNull(latestRelease(json, 32, tv))
        assertNull(latestRelease(json.replace("ferny.12", "ferny.1"), 32, tv))
        for (bad in listOf(
            json.replace("false", "true"),
            json.replace("ferny.12", "ferny.12/other"),
            json.replace(hash, "invalid"),
            json.replace(":3,", ":300000000,"),
        )) {
            assertFailsWith<IllegalArgumentException> { latestRelease(bad, 21, tv) }
        }
        assertFailsWith<NoSuchElementException> { latestRelease(json.replace("armeabi-v7a", "other"), 21, tv) }
    }

    @Test
    fun detectsTamperingAndTruncationDuringDownload() {
        val release = assertNotNull(latestRelease(json, 21, tv))
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        runBlocking { release.copyVerified("abc".byteInputStream(), out) { progress += it } }
        assertEquals("abc", out.toString())
        assertEquals(100, progress.last())
        for (content in listOf("ab", "abcd", "abd")) {
            assertFailsWith<IllegalArgumentException> {
                runBlocking { release.copyVerified(content.byteInputStream(), ByteArrayOutputStream()) {} }
            }
        }
    }

    @Test
    fun requiresExactPackageVersionAndSingleMatchingSigner() {
        val release = assertNotNull(latestRelease(json, 21, tv))
        fun verify(
            pkg: String = "io.music_assistant.client.ferny",
            version: String? = "1.0.0-ferny.12",
            code: Long = 32,
            installed: Long = 31,
            signers: List<ByteArray> = listOf(byteArrayOf(1)),
        ) = release.verifyIdentity(pkg, version, code, installed, listOf(byteArrayOf(1)), signers)
        verify()
        assertFailsWith<IllegalArgumentException> { verify(pkg = "io.music_assistant.client") }
        assertFailsWith<IllegalArgumentException> { verify(version = null) }
        assertFailsWith<IllegalArgumentException> { verify(code = 33) }
        assertFailsWith<IllegalArgumentException> { verify(installed = 32) }
        assertFailsWith<IllegalArgumentException> { verify(signers = emptyList()) }
        assertFailsWith<IllegalArgumentException> { verify(signers = listOf(byteArrayOf(2))) }
        assertFailsWith<IllegalArgumentException> { verify(signers = listOf(byteArrayOf(1), byteArrayOf(2))) }
    }
}
