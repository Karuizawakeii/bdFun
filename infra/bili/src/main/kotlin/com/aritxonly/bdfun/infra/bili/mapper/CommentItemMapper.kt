package com.aritxonly.bdfun.infra.bili.mapper

import com.aritxonly.bdfun.core.model.comment.*
import com.aritxonly.bdfun.infra.bili.biliImage as image
import com.aritxonly.bdfun.infra.bili.biliAvatar as avatar
import org.json.JSONObject

internal fun commentPictures(array: org.json.JSONArray?) = array.objects().mapNotNull { pic ->
    val url = pic.s("img_src").ifBlank { pic.s("url") }
    if (url.isBlank()) null else image(url, 0)
}

internal fun parseComment(
    reply: JSONObject,
    upMid: Long,
    top: Boolean,
    depth: Int = 0,
): CommentItem {
    val member = reply.optJSONObject("member")
    val content = reply.optJSONObject("content")
    val mid = member?.l("mid") ?: 0
    val emotes = mutableMapOf<String, String>()
    content?.optJSONObject("emote")?.let { obj ->
        obj.keys().forEach { rawKey ->
            // 接口里的 key 是 "[doge]"，正文里是 [doge]，统一成不带括号的 "doge"
            val key = rawKey.removeSurrounding("[", "]").trim()
            val url = obj.optJSONObject(rawKey)?.s("url").orEmpty()
            if (key.isNotBlank() && url.isNotBlank()) emotes[key] = url
        }
    }
    val pictures = commentPictures(content?.optJSONArray("pictures"))
    // 正文里 @ 的人；官方接口会在 content.members 里给出 mid。
    val mentions = content?.optJSONArray("members")?.objects()?.mapNotNull { m ->
        val name = m.s("uname").ifBlank { m.s("name") }
        val memberMid = m.l("mid")
        if (name.isBlank() || memberMid <= 0L) null else CommentMention(
            memberMid, name,
            // 和评论作者同一套字段：members[].vip.vipStatus。
            isVip = m.optJSONObject("vip")?.optInt("vipStatus", 0) == 1,
        )
    }.orEmpty()
    return CommentItem(
        rpid = reply.l("rpid"),
        uname = member?.s("uname").orEmpty(),
        avatar = avatar(member?.s("avatar").orEmpty(), 120),
        message = decodeCommentText(content?.s("message").orEmpty()),
        like = reply.optInt("like", 0),
        ctime = reply.l("ctime"),
        level = member?.optJSONObject("level_info")?.optInt("current_level") ?: 0,
        replyCount = reply.optInt("rcount", 0),
        isUp = upMid > 0 && mid == upMid,
        isTop = top,
        liked = reply.optInt("action", 0) == 1,
        extras = CommentExtras(
            mid = mid,
            oid = reply.l("oid"),
            root = reply.l("root"),
            parent = reply.l("parent"),
            emotes = emotes,
            ipLocation = reply.optJSONObject("reply_control")?.s("location").orEmpty(),
            isVip = member?.optJSONObject("vip")?.optInt("vipStatus", 0) == 1,
            pictures = pictures,
            mentions = mentions,
            decoration = parseDecoration(member),
            fansMedal = parseFansMedal(member),
            officialType = member?.optJSONObject("official_verify")?.optInt("type", -1) ?: -1,
            contractDesc = if (member?.optBoolean("is_contractor", false) == true)
                member.s("contract_desc").ifBlank { "原始粉丝" } else "",
            previewReplies = if (depth < 1) {
            reply.optJSONArray("replies")?.objects()
                ?.take(3)
                ?.map { parseComment(it, upMid, false, depth + 1) }
                .orEmpty()
        } else {
            emptyList()
        },
        ),
    )
}

/**
 * 评论装扮：member.user_sailing_v2 里的 pendant（头像框）与 card_bg（评论背景卡）。
 * 旧账号/旧响应可能只在 user_sailing（cardbg）或 member.pendant 里给出，按新版到旧版依次回退；
 * 任一字段都没有或图片为空时返回空装扮，界面照常显示普通评论。
 */
private fun parseDecoration(member: JSONObject?): CommentDecoration {
    if (member == null) return CommentDecoration()
    val sailingV2 = member.optJSONObject("user_sailing_v2")
    val sailing = member.optJSONObject("user_sailing")
    val pendant = listOf(
        sailingV2?.optJSONObject("pendant"),
        sailing?.optJSONObject("pendant"),
        member.optJSONObject("pendant"),
    ).firstOrNull { it != null && (it.s("image").isNotBlank() || it.s("image_enhance").isNotBlank()) }
    val card = listOf(
        sailingV2?.optJSONObject("card_bg"),
        sailing?.optJSONObject("cardbg"),
        sailing?.optJSONObject("cardbg_with_focus"),
    ).firstOrNull { it != null && it.s("image").isNotBlank() }
    val fan = card?.optJSONObject("fan")
    val pendantImage = pendant?.s("image").orEmpty().ifBlank { pendant?.s("image_enhance").orEmpty() }
    return CommentDecoration(
        pendantImage = decorationUrl(pendantImage),
        pendantName = pendant?.s("name").orEmpty(),
        cardImage = decorationUrl(card?.s("image").orEmpty()),
        cardNumber = fan?.s("num_desc").orEmpty(),
        cardNumberPrefix = fan?.s("num_prefix").orEmpty(),
        cardNumberColor = fan?.s("color").orEmpty(),
        cardName = card?.s("name").orEmpty(),
        isFan = fan?.optInt("is_fan", 0) == 1,
    )
}

/** 装扮图只补全协议，不拼 @ 尺寸参数：挂件与背景卡本身带透明通道，缩略参数可能转成有损/不透明格式。 */
internal fun decorationUrl(raw: String): String = when {
    raw.isBlank() -> ""
    raw.startsWith("//") -> "https:$raw"
    raw.startsWith("http://") -> "https://${raw.removePrefix("http://")}"
    else -> raw
}

/**
 * 粉丝勋章：member.fans_detail 的 medal_name / level / medal_color / medal_color_name。
 * 颜色在接口里是十进制 ARGB（可能超出 Int 范围），按 Long 读取后再截成 Int；
 * 未点亮（level <= 0）或没有名称时不显示。
 */
private fun parseFansMedal(member: JSONObject?): CommentFansMedal? {
    val fans = member?.optJSONObject("fans_detail") ?: return null
    val name = fans.s("medal_name").trim()
    val level = fans.optInt("level", 0)
    if (name.isBlank() || level <= 0) return null
    val color = fans.optLong("medal_color", 0L).toInt().let(::normalizeMedalColor)
        .takeIf { it != 0 }
        ?: fans.optLong("medal_color_start", 0L).toInt().let(::normalizeMedalColor)
    val nameColor = fans.optLong("medal_color_name", 0L).toInt().let(::normalizeMedalColor)
        .takeIf { it != 0 } ?: color
    return CommentFansMedal(name = name, level = level, color = color, nameColor = nameColor)
}

private fun normalizeMedalColor(argb: Int): Int =
    if (argb == 0) 0 else if ((argb ushr 24) == 0) argb or 0xFF000000.toInt() else argb
