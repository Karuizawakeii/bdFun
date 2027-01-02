package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class VideoCommentLinkTest {
    @Test fun sharedCommentLinkKeepsRootAndFragmentReply() {
        val link = "https://www.bilibili.com/video/BV1XH21zmEMi?comment_on=1&comment_root_id=328616933920#reply328616933920"
        assertEquals(VideoCommentLink(328616933920L, 328616933920L), videoCommentLink(link))
    }
    @Test fun rootOnlyPointsTargetAtRoot() {
        assertEquals(VideoCommentLink(45L, 45L), videoCommentLink("https://www.bilibili.com/video/av123?comment_root_id=45"))
    }
    @Test fun secondaryReplyBecomesTargetWithinRootThread() {
        val link = "https://www.bilibili.com/video/BV1orW46aEba?comment_root_id=45&comment_secondary_id=67#reply67"
        assertEquals(VideoCommentLink(45L, 67L), videoCommentLink(link))
    }
    @Test fun fragmentOnlyFallsBackToItselfAsRoot() {
        assertEquals(VideoCommentLink(88L, 88L), videoCommentLink("https://www.bilibili.com/video/BV1orW46aEba#reply88"))
    }
    @Test fun secondaryWithoutRootUsesItselfAsRoot() {
        assertEquals(VideoCommentLink(67L, 67L), videoCommentLink("bilibili://video/123/?comment_secondary_id=67"))
    }
    @Test fun withoutCommentParametersReturnsNull() {
        assertNull(videoCommentLink("https://www.bilibili.com/video/BV1orW46aEba?p=2&t=10"))
        assertNull(videoCommentLink("https://www.bilibili.com/video/BV1orW46aEba?comment_on=1"))
        assertNull(videoCommentLink("https://www.bilibili.com/video/BV1orW46aEba#reply"))
        assertNull(videoCommentLink("BV1orW46aEba"))
    }
    @Test fun sharedTextWrappingTheLinkStillParses() {
        val text = "【标题】 https://www.bilibili.com/video/BV1orW46aEba?comment_on=1&comment_root_id=9&comment_secondary_id=10#reply10 来自分享"
        assertEquals(VideoCommentLink(9L, 10L), videoCommentLink(text))
    }
    @Test fun shareUrlForRootCommentMatchesOfficialFormat() {
        val url = videoCommentShareUrl("BV1XH21zmEMi", 328616933920L, rootRpid = 0L)
        assertEquals("https://www.bilibili.com/video/BV1XH21zmEMi?comment_on=1&comment_root_id=328616933920#reply328616933920", url)
        assertEquals(VideoCommentLink(328616933920L, 328616933920L), videoCommentLink(url))
        // root 传自身 rpid 也按主评论处理，不生成 secondary 参数。
        assertEquals(url, videoCommentShareUrl("BV1XH21zmEMi", 328616933920L, rootRpid = 328616933920L))
    }
    @Test fun shareUrlForSubReplyCarriesRootAndSecondary() {
        val url = videoCommentShareUrl("BV1orW46aEba", 67L, rootRpid = 45L)
        assertEquals("https://www.bilibili.com/video/BV1orW46aEba?comment_on=1&comment_root_id=45&comment_secondary_id=67#reply67", url)
        assertEquals(VideoCommentLink(45L, 67L), videoCommentLink(url))
    }
    @Test fun shareUrlRoundTripsWhenParsedBack() {
        val root = videoCommentShareUrl("BV1orW46aEba", 45L, rootRpid = 0L)
        val reply = videoCommentShareUrl("BV1orW46aEba", 67L, rootRpid = 45L)
        assertEquals(VideoCommentLink(45L, 45L), videoCommentLink(root))
        assertEquals(VideoCommentLink(45L, 67L), videoCommentLink(reply))
    }
}
