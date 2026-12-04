package link.infra.packwiz.installer

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class LaunchTimeTest {
	private val endpoint = "https://mc.yunagi.uk/time.txt".toHttpUrl()

	@Test fun acceptsUnixSecondsWithNewlinesOrBom() {
		val expected = LaunchTime(Instant.ofEpochSecond(1796376000), "")
		assertEquals(expected, parseLaunchTime("\uFEFF1796376000\r\n"))
		assertEquals(expected, fetchLaunchTime(endpoint, responding(200, "1796376000\n")))
	}

	@Test fun usesEveryLineAfterTheTimestampAsPlainText() {
		val body = "開始は正午です。\n\n  <html> 補足のお知らせ\n"
		val expected = LaunchTime(Instant.ofEpochSecond(1796376000), body)
		val text = "\uFEFF1796376000\r\n" + body.replace("\n", "\r\n")
		assertEquals(expected, parseLaunchTime(text))
		assertEquals(expected, fetchLaunchTime(endpoint, responding(200, text)))
	}

	@Test fun aLongNoticeDoesNotDiscardTheDeadline() {
		val time = requireNotNull(fetchLaunchTime(endpoint, responding(200, "1796376000\n" + "あ".repeat(6000))))
		assertEquals(Instant.ofEpochSecond(1796376000), time.deadline)
		assertTrue(time.message.endsWith("あ\n…"))
	}

	@Test fun missingOrUnusableTimeDoesNotSetALaunchDeadline() {
		assertNull(fetchLaunchTime(endpoint, responding(404, "1796376000")))
		assertNull(fetchLaunchTime(endpoint, responding(503, "1796376000")))
		assertNull(fetchLaunchTime(endpoint, responding(200, "1796376000000")))
		assertNull(fetchLaunchTime(endpoint, responding(200, "\n1796376000")))
		assertNull(fetchLaunchTime(endpoint, responding(200, "開始は正午です。\n1796376000")))
		assertNull(fetchLaunchTime(endpoint, OkHttpClient.Builder().addInterceptor { throw IOException("offline") }.build()))
	}

	private fun responding(code: Int, body: String) = OkHttpClient.Builder().addInterceptor { chain ->
		val request = chain.request()
		assertEquals(endpoint, request.url)
		assertEquals("no-cache", request.header("Cache-Control"))
		Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("Test")
			.body(body.toResponseBody()).build()
	}.build()
}
