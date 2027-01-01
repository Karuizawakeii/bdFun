package com.aritxonly.bdfun.infra.bili.mapper

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CommentDecorationMapperTest {
    private fun replyWith(member: String) = JSONObject("""{"rpid":1,"member":$member,"content":{"message":"hi"}}""")

    @Test fun sailingV2CarriesPendantAndNumberedCardBackground() {
        val item = parseComment(
            replyWith(
                """{"mid":42,"uname":"u","avatar":"a",
                  "user_sailing_v2":{
                    "pendant":{"id":5305,"name":"明日方舟音律系列","image":"https://i0.hdslb.com/bfs/garb/item/p.png"},
                    "card_bg":{"id":1707386731001,"name":"海虎评论背景","image":"https://i0.hdslb.com/bfs/baselabs/op/c.png",
                      "fan":{"is_fan":1,"num_prefix":"NO.","num_desc":"001095","color":"#B397FF"}}
                  }}""",
            ),
            42,
            false,
        )
        val d = item.decoration
        assertTrue(d.hasPendant)
        assertEquals("https://i0.hdslb.com/bfs/garb/item/p.png", d.pendantImage)
        assertEquals("明日方舟音律系列", d.pendantName)
        assertTrue(d.hasCard)
        assertEquals("https://i0.hdslb.com/bfs/baselabs/op/c.png", d.cardImage)
        assertEquals("海虎评论背景", d.cardName)
        assertEquals("NO.\n001095", d.cardLabel)
        assertEquals("#B397FF", d.cardNumberColor)
        assertTrue(d.isFan)
    }

    @Test fun legacySailingAndMemberPendantRemainSupported() {
        val fromSailing = parseComment(
            replyWith(
                """{"mid":1,"user_sailing_v2":{},
                  "user_sailing":{
                    "pendant":{"id":326,"name":"圣诞节快乐","image":"https://i0.hdslb.com/bfs/face/x.png"},
                    "cardbg":{"image":"https://i0.hdslb.com/bfs/garb/item/legacy.png","name":"旧背景"}
                  }}""",
            ),
            0, false,
        )
        assertEquals("https://i0.hdslb.com/bfs/face/x.png", fromSailing.decoration.pendantImage)
        assertEquals("https://i0.hdslb.com/bfs/garb/item/legacy.png", fromSailing.decoration.cardImage)
        assertTrue(fromSailing.decoration.cardNumber.isBlank())
        assertEquals("", fromSailing.decoration.cardLabel)

        val fromPendant = parseComment(
            replyWith("""{"mid":1,"pendant":{"pid":9,"image":"//i1.hdslb.com/bfs/face/p.png"}}"""),
            0, false,
        )
        assertEquals("https://i1.hdslb.com/bfs/face/p.png", fromPendant.decoration.pendantImage)
        assertFalse(fromPendant.decoration.hasCard)
    }

    @Test fun cardWithoutFanKeepsImageButNoNumber() {
        val item = parseComment(
            replyWith(
                """{"mid":1,"user_sailing_v2":{"card_bg":{"name":"无编号","image":"https://i0.hdslb.com/bfs/garb/open/c.png"}}}""",
            ),
            0, false,
        )
        assertTrue(item.decoration.hasCard)
        assertEquals("", item.decoration.cardLabel)
        assertFalse(item.decoration.isFan)
    }

    @Test fun missingOrBlankDecorationDoesNotBreakPlainComments() {
        val item = parseComment(replyWith("""{"mid":1,"uname":"u"}"""), 0, false)
        assertFalse(item.decoration.hasPendant)
        assertFalse(item.decoration.hasCard)
        assertEquals("", item.decoration.cardLabel)
        val blank = parseComment(
            replyWith(
                """{"mid":1,"user_sailing_v2":{"pendant":{"image":""},"card_bg":{"image":"   "}}}""",
            ),
            0, false,
        )
        assertFalse(blank.decoration.hasPendant)
        assertFalse(blank.decoration.hasCard)
        assertFalse(parseComment(JSONObject(), 0, false).decoration.hasPendant)
    }

    @Test
    fun fansMedalAndOfficialVerifyAreParsed() {
        val item = parseComment(
            replyWith(
                """{"mid":7,"uname":"u","official_verify":{"type":0},
                  "fans_detail":{"medal_name":"小闪电","level":21,
                    "medal_color":4294503408,"medal_color_name":4292452534}}""",
            ),
            0,
            false,
        )
        val medal = item.fansMedal!!
        assertEquals("小闪电", medal.name)
        assertEquals(21, medal.level)
        assertEquals(0xFFF8EBF0.toInt(), medal.color)
        assertEquals(0xFFD9A0B6.toInt(), medal.nameColor)
        assertTrue(medal.hasMedal)
        assertEquals(0, item.officialType)

        // 未佩戴 / 未点亮不显示；缺失官方认证为 -1。
        val plain = parseComment(replyWith("""{"mid":1,"uname":"u","official_verify":{"type":1}}"""), 0, false)
        assertNull(plain.fansMedal)
        assertEquals(1, plain.officialType)
        val unlit = parseComment(
            replyWith("""{"mid":1,"fans_detail":{"medal_name":"x","level":0,"medal_color":4292452534}}"""),
            0, false,
        )
        assertNull(unlit.fansMedal)
        assertEquals(-1, unlit.officialType)
    }

    @Test
    fun medalColorWithoutAlphaIsOpaqueAndNameColorFallsBackToMedalColor() {
        val item = parseComment(
            replyWith("""{"mid":1,"fans_detail":{"medal_name":"牌","level":3,"medal_color":16711680}}"""),
            0, false,
        )
        val medal = item.fansMedal!!
        assertEquals(0xFFFF0000.toInt(), medal.color)
        assertEquals(medal.color, medal.nameColor)
    }
}
