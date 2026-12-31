package com.aritxonly.bdfun.infra.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class CachedMp4ExporterTest {
    @Test fun exportNameRemovesPathAndControlCharactersAndAddsMp4Suffix() {
        assertEquals("测试_视频_.mp4", cachedMp4DisplayName("测试/视频?", "BV1test"))
        assertEquals("BV1fallback.mp4", cachedMp4DisplayName("   ", "BV1fallback"))
    }
}
