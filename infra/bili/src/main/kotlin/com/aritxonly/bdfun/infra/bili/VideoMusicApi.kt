package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.VideoMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

internal fun mapVideoMusic(data: JSONObject, aid: Long, cid: Long): List<VideoMusic> {
    val list = data.optJSONArray("list") ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        val item = list.optJSONObject(i) ?: return@mapNotNull null
        val title = item.optString("music_title").trim()
        if (title.isEmpty()) return@mapNotNull null
        val id = item.optString("music_id").trim()
        val url = item.optString("jump_url").trim().ifBlank {
            if (id.isEmpty()) "" else "https://music.bilibili.com/h5/music-detail?music_id=${URLEncoder.encode(id, "UTF-8")}&cid=$cid&aid=$aid&na_close_hide=1&isMulti=1"
        }
        VideoMusic(id, title, item.optString("actor").trim(), url)
    }
}

internal suspend fun BiliApiContext.videoMusic(aid: Long, cid: Long): List<VideoMusic> = withContext(Dispatchers.IO) {
    mapVideoMusic(dataRequest("/x/copyright-music-publicity/bgm/multiple/music", mapOf("aid" to aid.toString(), "cid" to cid.toString())), aid, cid)
}
