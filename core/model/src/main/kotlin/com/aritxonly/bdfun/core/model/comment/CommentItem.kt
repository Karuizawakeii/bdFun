package com.aritxonly.bdfun.core.model.comment

data class CommentItem(
    val rpid: Long,
    val uname: String,
    val avatar: String,
    val message: String,
    val like: Int,
    val ctime: Long,
    val level: Int,
    val replyCount: Int,
    val isUp: Boolean,
    val isTop: Boolean,
    val liked: Boolean = false,
    val extras: CommentExtras = CommentExtras(),
) {
    val mid get() = extras.mid
    val oid get() = extras.oid
    val root get() = extras.root
    val parent get() = extras.parent
    val previewReplies get() = extras.previewReplies
    val emotes get() = extras.emotes
    val ipLocation get() = extras.ipLocation
    val isVip get() = extras.isVip
    val pictures get() = extras.pictures
    val mentions get() = extras.mentions
    val decoration get() = extras.decoration
    val fansMedal get() = extras.fansMedal
    /** 官方认证类型：0 个人、1 机构、-1 无认证（Lv6 / up 等认证不在头像角标显示）。 */
    val officialType get() = extras.officialType
    val contractDesc get() = extras.contractDesc
}

data class CommentExtras(
    val mid: Long = 0L,
    val oid: Long = 0L,
    val root: Long = 0L,
    val parent: Long = 0L,
    /** 官方接口随主评论一起返回的前几条回复（不用额外请求）。 */
    val previewReplies: List<CommentItem> = emptyList(),
    /** 该评论正文里用到的表情：code -> 图片地址（来自 content.emote，不需要额外请求）。 */
    val emotes: Map<String, String> = emptyMap(),
    /** 评论 IP 属地（reply_control.location）。 */
    val ipLocation: String = "",
    /** 大会员（评论名称显示主题色）。 */
    val isVip: Boolean = false,
    /** 评论附图（content.pictures，已转成可直接加载的地址）。 */
    val pictures: List<String> = emptyList(),
    /** 评论里 @ 到的人（content.members），用来染色并跳到对方主页。 */
    val mentions: List<CommentMention> = emptyList(),
    /** 评论装扮：头像框与评论背景（member.user_sailing_v2 等字段）。 */
    val decoration: CommentDecoration = CommentDecoration(),
    /** 粉丝勋章：member.fans_detail；未佩戴或未点亮为 null。 */
    val fansMedal: CommentFansMedal? = null,
    /** 官方认证类型：member.official_verify.type（0 个人、1 机构、-1 无）。 */
    val officialType: Int = -1,
    /** 原始粉丝 / 老粉铭牌文案（member.is_contractor 时的 contract_desc）。 */
    val contractDesc: String = "",
)
