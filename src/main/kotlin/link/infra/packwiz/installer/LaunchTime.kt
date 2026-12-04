package link.infra.packwiz.installer

import link.infra.packwiz.installer.util.Log
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val MAX_TIME_FILE_BYTES = 16L * 1024
private const val LAST_SUPPORTED_SECOND = 253402300799L // 9999-12-31T23:59:59Z

internal data class LaunchTime(val deadline: Instant, val message: String)

internal fun loadShinkaiLaunchNotice(): LaunchTime? {
	val client = OkHttpClient.Builder()
		.callTimeout(4, TimeUnit.SECONDS)
		.followRedirects(false)
		.build()
	try {
		return fetchLaunchTime(SignedPack.LATEST_URL.toHttpUrl().newBuilder().encodedPath("/time.txt").build(), client)
	} finally {
		client.connectionPool.evictAll()
	}
}

internal fun fetchLaunchTime(url: HttpUrl, client: OkHttpClient): LaunchTime? {
	val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
	return try {
		client.newCall(request).execute().use { response ->
			if (response.code == 404) return null
			if (!response.isSuccessful) {
				Log.warn("Could not load time.txt (HTTP ${response.code})")
				return null
			}
			val source = response.body?.source() ?: return null
			val truncated = source.request(MAX_TIME_FILE_BYTES + 1)
			val text = if (truncated) source.readUtf8(MAX_TIME_FILE_BYTES) else source.readUtf8()
			val time = parseLaunchTime(text)
			if (time == null) Log.warn("Expected Unix seconds on the first line of time.txt")
			if (truncated && time != null) time.copy(message = time.message.trimEnd('\uFFFD') + "\n…") else time
		}
	} catch (e: IOException) {
		Log.warn("Could not load time.txt", e)
		null
	}
}

internal fun parseLaunchTime(text: String): LaunchTime? {
	val lines = text.replace("\r\n", "\n").replace('\r', '\n')
	val value = lines.substringBefore('\n').trim().removePrefix("\uFEFF").trim()
	if (value.isEmpty() || value.any { it !in '0'..'9' }) return null
	val seconds = value.toLongOrNull()?.takeIf { it <= LAST_SUPPORTED_SECOND } ?: return null
	return LaunchTime(Instant.ofEpochSecond(seconds), lines.substringAfter('\n', ""))
}
