package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorServerPolicyTest {
    @Test fun customServerComesFirstAndOfficialNodesRemainAsFallback() {
        val candidates = sponsorServerCandidates("https://my.example/")
        assertEquals("https://my.example", candidates.first())
        assertEquals("https://my.example", candidates.distinct().first())
        assertTrue(candidates.containsAll(SponsorBlockServers))
    }

    @Test fun blankCustomUsesOnlyOfficialNodes() {
        assertEquals(SponsorBlockServers, sponsorServerCandidates("  "))
    }

    @Test fun normalizesValidServerUrlsAndRejectsUnsafeInput() {
        assertEquals("", normalizeSponsorServer(""))
        assertEquals("https://bsb.example", normalizeSponsorServer(" https://bsb.example/ "))
        assertEquals("http://127.0.0.1:9876", normalizeSponsorServer("http://127.0.0.1:9876"))
        assertNull(normalizeSponsorServer("bsb.example"))
        assertNull(normalizeSponsorServer("ftp://bsb.example"))
        assertNull(normalizeSponsorServer("https://bsb.example/api?x=1"))
        assertNull(normalizeSponsorServer("https://bsb.example/#frag"))
        assertNull(normalizeSponsorServer("https://bsb example"))
    }

    @Test fun officialNodesAreHttpsAndTheNewPrimaryComesFirst() {
        assertTrue(SponsorBlockServers.all { it.startsWith("https://") })
        assertEquals(SponsorBlockServers.size, SponsorBlockServers.distinct().size)
        assertEquals("https://bsb.mugendaimewtype.com", SponsorBlockServers.first())
    }
}
