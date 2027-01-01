package com.aritxonly.bdfun.core.model.comment

/**
 * 评论作者佩戴的粉丝勋章（接口 member.fans_detail）。
 *
 * 颜色是接口下发的 ARGB 整数：底色取 medal_color，名称/等级文字色取 medal_color_name；
 * 0 表示接口未给颜色，界面回退到主题色。
 */
data class CommentFansMedal(
    val name: String = "",
    val level: Int = 0,
    val color: Int = 0,
    val nameColor: Int = 0,
) {
    val hasMedal: Boolean get() = name.isNotBlank() && level > 0
}
