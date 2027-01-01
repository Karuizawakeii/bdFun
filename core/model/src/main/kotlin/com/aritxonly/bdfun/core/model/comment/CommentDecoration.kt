package com.aritxonly.bdfun.core.model.comment

/**
 * 评论装扮：头像框与评论背景卡。
 *
 * 数据来自评论接口 member 的 user_sailing_v2（旧版回退 user_sailing / pendant）：
 * 头像框是 pendant，评论背景是 card_bg（带 fan 时同时给出编号与编号颜色）。
 * 没有佩戴装扮时各字段为空，界面按普通评论显示。
 */
data class CommentDecoration(
    /** 头像框图片地址；空串表示未佩戴头像框。 */
    val pendantImage: String = "",
    /** 头像框名称，用于无障碍说明。 */
    val pendantName: String = "",
    /** 评论背景卡图片地址；空串表示未佩戴评论背景。 */
    val cardImage: String = "",
    /** 背景卡编号（如 "001095"）。 */
    val cardNumber: String = "",
    /** 背景卡编号前缀（如 "NO."）。 */
    val cardNumberPrefix: String = "",
    /** 背景卡编号颜色，形如 "#B397FF"；空串表示用默认文字颜色。 */
    val cardNumberColor: String = "",
    /** 评论背景名称，用于无障碍说明。 */
    val cardName: String = "",
    /** 是否为粉丝专属编号（is_fan）。 */
    val isFan: Boolean = false,
) {
    val hasPendant: Boolean get() = pendantImage.isNotBlank()
    val hasCard: Boolean get() = cardImage.isNotBlank()

    /** 背景卡上要显示的编号文本（前缀一行、编号一行）；没有编号时为空串。 */
    val cardLabel: String
        get() = when {
            cardNumber.isBlank() -> ""
            cardNumberPrefix.isBlank() -> cardNumber
            else -> "$cardNumberPrefix\n$cardNumber"
        }
}
