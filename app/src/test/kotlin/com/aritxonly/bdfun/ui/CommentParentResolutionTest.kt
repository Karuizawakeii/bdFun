package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentParentResolutionTest {
    private fun comment(
        rpid: Long,
        root: Long = 0L,
        parent: Long = 0L,
        previewReplies: List<CommentItem> = emptyList(),
    ) = CommentItem(
        rpid = rpid,
        uname = "u$rpid",
        avatar = "",
        message = "c$rpid",
        like = 0,
        ctime = 0L,
        level = 0,
        replyCount = previewReplies.size,
        isUp = false,
        isTop = false,
        extras = CommentExtras(root = root, parent = parent, previewReplies = previewReplies),
    )

    @Test
    fun resolvesRootWhenReplyTargetsRoot() {
        val root = comment(100)
        val reply = comment(200, root = 100, parent = 100)
        assertEquals(listOf(root), findCommentChain(reply, listOf(root), null, emptyList()))
    }

    @Test
    fun resolvesImmediateParentReplyFromLoadedThread() {
        val root = comment(100)
        val parentReply = comment(200, root = 100, parent = 100)
        val reply = comment(300, root = 100, parent = 200)
        assertEquals(
            listOf(root, parentReply),
            findCommentChain(reply, listOf(root), root, listOf(parentReply, reply)),
        )
    }

    @Test
    fun buildsFullChainWithRootFirstFromDeepNestedReplies() {
        val root = comment(100)
        val firstReply = comment(200, root = 100, parent = 100)
        val secondReply = comment(300, root = 100, parent = 200)
        val thirdReply = comment(400, root = 100, parent = 300)
        val target = comment(500, root = 100, parent = 400)
        // 列表顺序与链路顺序无关，仍应从根评论依次排到直接上级。
        val thread = listOf(target, thirdReply, firstReply, secondReply)
        val chain = findCommentChain(target, listOf(root), root, thread)
        assertEquals(listOf(root, firstReply, secondReply, thirdReply), chain)
        assertEquals(100L, chain.first().rpid)
        assertTrue("当前回复不应出现在祖先链里", chain.none { it.rpid == target.rpid })
    }

    @Test
    fun resolvesParentFromMainPreviewReplies() {
        val parentReply = comment(200, root = 100, parent = 100)
        val root = comment(100, previewReplies = listOf(parentReply))
        val reply = comment(300, root = 100, parent = 200)
        assertEquals(listOf(root, parentReply), findCommentChain(reply, listOf(root), null, emptyList()))
    }

    @Test
    fun resolvesThreadRootFromThreadStateWhenMainListScrolledAway() {
        val root = comment(100)
        val reply = comment(200, root = 100, parent = 0)
        assertEquals(listOf(root), findCommentChain(reply, emptyList(), root, listOf(reply)))
    }

    @Test
    fun keepsRootAtTopWhenIntermediateParentIsMissing() {
        val root = comment(100)
        val unknownParent = comment(300, root = 100, parent = 999)
        assertEquals(listOf(root), findCommentChain(unknownParent, listOf(root), root, emptyList()))
        // 直接上级缺失但更上层可达时，仍保留 root 在最前。
        val grandParent = comment(200, root = 100, parent = 100)
        val missingMiddle = comment(400, root = 100, parent = 300)
        assertEquals(listOf(root), findCommentChain(missingMiddle, listOf(root), root, listOf(grandParent)))
    }

    @Test
    fun returnsEmptyWhenRootUnknownOrItemIsNotReply() {
        val root = comment(100)
        val unknownRoot = comment(300, root = 999, parent = 999)
        assertTrue(findCommentChain(unknownRoot, listOf(root), root, emptyList()).isEmpty())
        assertTrue(findCommentChain(root, listOf(root), root, emptyList()).isEmpty())
        val threadRootItem = comment(500, root = 500, parent = 500)
        assertTrue(findCommentChain(threadRootItem, listOf(threadRootItem), null, emptyList()).isEmpty())
    }

    @Test
    fun stopsAtCycleAndNeverDuplicatesAncestors() {
        val root = comment(100)
        val first = comment(200, root = 100, parent = 300)
        val second = comment(300, root = 100, parent = 200)
        val target = comment(400, root = 100, parent = 200)
        val chain = findCommentChain(target, listOf(root), root, listOf(first, second, target))
        assertEquals(listOf(root, second, first), chain)
        assertEquals(chain.size, chain.map { it.rpid }.toSet().size)
        assertTrue(chain.none { it.rpid == target.rpid })
    }
}
