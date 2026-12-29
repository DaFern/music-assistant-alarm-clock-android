package io.music_assistant.client.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

private const val REPOSITORY = "DaFern/music-assistant-alarm-clock-android"
private const val FAMILY_PACKAGE = "io.music_assistant.client.ferny"
private const val MAX_APK_BYTES = 200L * 1024 * 1024
private const val MAX_METADATA_BYTES = 512 * 1024
private val versionPattern = Regex("""v(\d+\.\d+\.\d+-ferny\.([1-9]\d*))""")
private val releaseHosts = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")
private val assets = mapOf(
    "arm64-v8a" to "MA-Family-arm64.apk",
    "armeabi-v7a" to "MA-Family-armeabi-v7a.apk",
)

internal data class FamilyRelease(
    val version: String,
    val code: Long,
    val notes: String,
    val abi: String,
    val bytes: Long,
    val sha256: String,
) {
    // Never accept a download location supplied by release notes or the metadata response.
    val url get() = "https://github.com/$REPOSITORY/releases/download/v$version/${assets.getValue(abi)}"
}

/** Return null for the installed version or an older release, even if it predates ARMv7. */
internal fun latestRelease(json: String, installedCode: Long, supportedAbis: List<String>): FamilyRelease? {
    val data = JSONObject(json)
    require(!data.getBoolean("draft") && !data.getBoolean("prerelease"))
    val match = requireNotNull(versionPattern.matchEntire(data.getString("tag_name")))
    val number = match.groupValues[2].toInt()
    require(number <= 2_099_999_980)
    val code = 20L + number
    if (code <= installedCode) return null
    val abi = supportedAbis.firstOrNull { it in assets }
        ?: throw UnsupportedOperationException("No compatible ARM runtime")
    val files = data.getJSONArray("assets")
    val apk = (0 until files.length()).map { files.getJSONObject(it) }
        .single { it.getString("name") == assets.getValue(abi) }
    val digest = apk.getString("digest")
    require(digest.matches(Regex("sha256:[a-f0-9]{64}")))
    val size = apk.getLong("size")
    require(size in 1..MAX_APK_BYTES)
    return FamilyRelease(
        match.groupValues[1], code, data.optString("body", "").take(4000),
        abi, size, digest.removePrefix("sha256:"),
    )
}

// Use a separate public HTTPS request; never attach a Music Assistant session or server headers.
private suspend fun <T> fetch(url: String, read: suspend (InputStream) -> T): T {
    var target = URL(url)
    repeat(5) {
        currentCoroutineContext().ensureActive()
        val connection = target.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "MA-Family-Android")
            connection.setRequestProperty("Accept-Encoding", "identity")
            when (connection.responseCode) {
                200 -> return connection.inputStream.use { read(it) }
                301, 302, 303, 307, 308 -> {
                    val next = URL(target, requireNotNull(connection.getHeaderField("Location")))
                    require(next.protocol == "https" && next.host in releaseHosts &&
                        next.userInfo == null && next.port in setOf(-1, 443))
                    target = next
                }
                else -> throw IOException("Release request failed: HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw IOException("Too many redirects")
}

internal suspend fun fetchLatestRelease(): String =
    fetch("https://api.github.com/repos/$REPOSITORY/releases/latest") { input ->
        val bytes = ByteArray(MAX_METADATA_BYTES + 1)
        var count = 0
        while (count < bytes.size) {
            val n = input.read(bytes, count, bytes.size - count)
            if (n == -1) break
            count += n
        }
        require(count <= MAX_METADATA_BYTES)
        bytes.decodeToString(endIndex = count)
    }

internal suspend fun FamilyRelease.copyVerified(input: InputStream, output: OutputStream, progress: (Int) -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    var last = -1
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(buffer)
        if (n == -1) break
        total += n
        require(total <= bytes)
        digest.update(buffer, 0, n)
        output.write(buffer, 0, n)
        val percent = (100 * total / bytes).toInt()
        if (percent != last) progress(percent)
        last = percent
    }
    require(total == bytes && digest.digest().toHexString() == sha256)
}

internal fun FamilyRelease.verifyIdentity(
    packageName: String,
    versionName: String?,
    versionCode: Long,
    installedCode: Long,
    installedSigners: List<ByteArray>,
    candidateSigners: List<ByteArray>,
) {
    require(packageName == FAMILY_PACKAGE && versionName == version && versionCode == code && code > installedCode)
    require(installedSigners.size == 1 && candidateSigners.size == 1)
    require(installedSigners.single().contentEquals(candidateSigners.single()))
}

private fun PackageInfo.signers() = signingInfo?.apkContentsSigners.orEmpty().map { it.toByteArray() }

@Suppress("DEPRECATION") // Flag overloads also available on Android 9–12.
internal suspend fun FamilyRelease.download(context: Context, progress: (Int) -> Unit): File {
    require(context.packageName == FAMILY_PACKAGE && abi in Build.SUPPORTED_ABIS)
    val dir = File(context.cacheDir, "family-updates").apply { mkdirs() }
    val apk = File.createTempFile("update-", ".apk", dir)
    try {
        fetch(url) { input -> apk.outputStream().use { copyVerified(input, it, progress) } }
        currentCoroutineContext().ensureActive()
        val pm = context.packageManager
        val current = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val candidate = requireNotNull(pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES))
        verifyIdentity(
            candidate.packageName, candidate.versionName, candidate.longVersionCode, current.longVersionCode,
            current.signers(), candidate.signers(),
        )
        ZipFile(apk).use { zip ->
            require(zip.entries().asSequence().any { it.name.startsWith("lib/$abi/") && it.name.endsWith(".so") })
        }
        return apk
    } catch (failure: Throwable) {
        apk.delete()
        throw failure
    }
}
