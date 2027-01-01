package com.aritxonly.bdfun.infra.bili

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoMusicMapperTest {
    @Test fun mapsListAndBuildsFallbackDetailLink() {
        val data = JSONObject("""{"list":[{"music_id":"123","music_title":"曲名","actor":"歌手"},{"music_title":"有链接","jump_url":"https://example.com/song"},{"music_id":"2"}]}""")
        val result = mapVideoMusic(data, 4, 5)
        assertEquals(2, result.size)
        assertEquals("曲名", result[0].title)
        assertEquals("歌手", result[0].actor)
        assertEquals("https://music.bilibili.com/h5/music-detail?music_id=123&cid=5&aid=4&na_close_hide=1&isMulti=1", result[0].jumpUrl)
        assertEquals("https://example.com/song", result[1].jumpUrl)
    }
}
