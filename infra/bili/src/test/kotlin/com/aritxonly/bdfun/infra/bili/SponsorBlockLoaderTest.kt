package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.SponsorBlockServers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockLoaderTest {
    private val validResponse =
        """[{"cid":"42","category":"sponsor","actionType":"skip","segment":[1.5,4.5],"UUID":"u1"}]"""

    @Test fun fallsBackToNextServerAfterNetworkFailureAndStopsOnSuccess() = runBlocking {
        val calls = mutableListOf<String>()
        val segments = loadSponsorSegments("BV1xx411c7mD", 42, "") { url ->
            calls += url
            when {
                url.startsWith("https://bsb.mugendaimewtype.com/") -> null
                url.startsWith("https://bsb.nkbe.top/") -> validResponse
                else -> error("成功后不应继续请求")
            }
        }
        assertEquals(1, segments?.size)
        assertEquals(1500L, segments?.single()?.startMs)
        assertEquals(2, calls.size)
        assertTrue(calls[0].contains("videoID=BV1xx411c7mD"))
        assertTrue(calls[0].contains("cid=42"))
        assertTrue(calls[1].startsWith("https://bsb.nkbe.top/"))
    }

    @Test fun customServerIsTriedBeforeOfficialNodes() = runBlocking {
        val calls = mutableListOf<String>()
        loadSponsorSegments("BV1xx411c7mD", 42, "https://my.example") { url ->
            calls += url
            if (url.startsWith("https://my.example/")) validResponse else error("不应回退到官方节点")
        }
        assertEquals(1, calls.size)
        assertTrue(calls.single().startsWith("https://my.example/"))
    }

    @Test fun malformedResponseDoesNotStopTheNextServer() = runBlocking {
        val segments = loadSponsorSegments("BV1xx411c7mD", 42, "https://custom.example") { url ->
            when {
                url.startsWith("https://custom.example/") -> "not-json"
                url.startsWith("https://bsb.mugendaimewtype.com/") -> validResponse
                else -> null
            }
        }
        assertEquals(1, segments?.size)
    }

    @Test fun allServersUnavailableReturnsNullSoFailureIsNotCached() = runBlocking {
        assertNull(loadSponsorSegments("BV1xx411c7mD", 42, "") { null })
    }

    @Test fun serverReturningEmptyArrayIsARealEmptyResult() = runBlocking {
        val segments = loadSponsorSegments("BV1xx411c7mD", 42, "") { "[]" }
        assertTrue(segments != null && segments.isEmpty())
    }

    @Test fun urlBuilderKeepsTrailingSlashOutAndEncodesVideoId() {
        val url = buildSponsorSegmentsUrl("https://bsb.example/", "BV1xx411c7mD", 42)
        assertEquals("https://bsb.example/api/skipSegments?videoID=BV1xx411c7mD&cid=42&actionType=skip", url)
    }

    @Test fun officialServersRemainAvailableAsFallback() {
        assertTrue(SponsorBlockServers.all { it.startsWith("https://") })
    }
}
