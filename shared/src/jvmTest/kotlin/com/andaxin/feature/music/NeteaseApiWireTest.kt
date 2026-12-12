package com.andaxin.feature.music

import com.andaxin.core.net.HttpBody
import com.andaxin.core.net.NeteaseWireCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NeteaseApiWireTest {

    @Test
    fun dailySongsCallIsWeapi() {
        val call = neteaseDailySongsCall(musicU = "U123")
        assertEquals("POST", call.method)
        assertEquals("https://music.163.com/weapi/v3/discovery/recommend/songs", call.url)
        val header = call.headers.toMap()
        assertTrue(header.getValue("User-Agent").contains("Edg/"))
        assertEquals("https://music.163.com", header["Referer"])
        assertTrue(header.getValue("Cookie").contains("__csrf=40ab38f0a305fc4c7ff68e636bcf34aa"))
        assertTrue(header.getValue("Cookie").contains("MUSIC_U=U123"))
        val form = call.body as HttpBody.Form
        val keys = form.fields.map { it.first }
        assertEquals(listOf("params", "encSecKey"), keys)
    }

    @Test
    fun songWikiCallIsEapi() {
        val call = neteaseSongWikiCall(songId = 42)
        assertEquals("https://interface3.music.163.com/eapi/song/play/about/block/page", call.url)
        val header = call.headers.toMap()
        assertTrue(header.getValue("User-Agent").contains("NeteaseMusicDesktop"))
        assertNull(header["Referer"])
        assertFalse(header.getValue("Cookie").contains("MUSIC_U"))
        val form = call.body as HttpBody.Form
        assertEquals(listOf("params"), form.fields.map { it.first })
    }

    @Test
    fun officialCallCarriesAggregationMeta() {
        val call = neteaseOfficialConversationsCall(before = 5, limit = 20)
        assertEquals("https://interface3.music.163.com/eapi/communication/aggregation/dialogue/list", call.url)
    }

    @Test
    fun replyTextPassesPlainJson() {
        val reply = com.andaxin.core.net.HttpReply(200, emptyList(), """{"code":200}""")
        assertEquals("""{"code":200}""", neteaseReplyText(reply, NeteaseWireCodec.MODE_WEAPI))
        assertEquals("""{"code":200}""", neteaseReplyText(reply, NeteaseWireCodec.MODE_EAPI))
    }

    @Test
    fun dailySongsParsed() {
        val json = """
            {"data":{"dailySongs":[
                {"id":11,"name":"晴天","ar":[{"id":1,"name":"周杰伦"}],"al":{"id":2,"name":"叶惠美","picUrl":"http://p/1.jpg"},"dt":269000},
                {"id":22,"name":"雨天","artists":[{"id":3,"name":"甲"}],"album":{"title":"乙","picUrl":"https://p/2.jpg"},"duration":100}
             ],
             "recommendReasons":[{"songId":11,"reason":"喜欢的歌手"},{"songId":99,"reason":"无关"}]}}
        """.trimIndent()
        val d = parseDailySongs(json)
        assertEquals("每日推荐", d.title)
        assertEquals(2, d.songs.size)
        assertEquals("晴天", d.songs[0].name)
        assertEquals("周杰伦", d.songs[0].artist)
        assertEquals("叶惠美", d.songs[0].album)
        assertEquals("https://p/1.jpg", d.songs[0].cover)
        assertEquals(269000L, d.songs[0].duration)
        assertEquals("乙", d.songs[1].album)
        assertEquals(100L, d.songs[1].duration)
        assertEquals(1, d.recommendations.size)
        assertEquals(11L, d.recommendations[0].songId)
        assertEquals("喜欢的歌手", d.recommendations[0].reason)
        assertTrue(d.updatedAtMs > 0)
    }

    @Test
    fun dailySongsFallbackOnGarbage() {
        val d = parseDailySongs("not json")
        assertEquals("每日推荐", d.title)
        assertTrue(d.songs.isEmpty())
    }

    @Test
    fun songWikiParsed() {
        val json = """
            {"data":{"blocks":[
              {"code":"SONG_PLAY_ABOUT_MUSIC_MEMORY","creatives":[{"resources":[
                {"resourceType":"FIRST_LISTEN","resourceExt":{"musicFirstListenDto":{"date":"2026-01-02"}}},
                {"resourceType":"TOTAL_PLAY","resourceExtInfo":{"musicTotalPlayDto":{"playCount":88,"duration":"120","text":"总时长两小时"}}}
              ]}]},
              {"code":"SONG_PLAY_ABOUT_SONG_BASIC","uiElement":{"textLinks":[{"url":"https://act/1"}]},"creatives":[
                {"creativeType":"songtag","uiElement":{"mainTitle":{"title":"流派"},"textLinks":[{"text":"流行"}]},"resources":[{"uiElement":{"mainTitle":{"title":"摇滚"}}}]},
                {"creativeType":"songcomment","resources":[{"uiElement":{"mainTitle":{"title":"乐评人"},"descriptions":[{"description":"好听"}]}}]},
                {"creativeType":"sheet","uiElement":{"mainTitle":{"title":"曲谱"},"buttons":[{"text":"G调"}]},"resources":[{},{}]},
                {"creativeType":"other","uiElement":{"mainTitle":{"title":"相关"},"buttons":[{"text":"3个"}],"textLinks":[{"text":"A"}]},"resources":[
                  {"uiElement":{"mainTitle":{"title":"推荐1"},"subTitles":[{"title":"副题"}],"descriptions":[{"description":"说明"}]}}
                ]}
              ]},
              {"code":"SONG_PLAY_ABOUT_SIMILAR_SONG","creatives":[{"resources":[
                {"resourceType":"song","resourceId":"55","uiElement":{"mainTitle":{"title":"相似曲"},"subTitles":[{"title":"歌手A"}],"descriptions":[{"note":"x"}],"images":[{"imageUrl":"http://s/1.png"}]}},
                {"resourceType":"song","resourceId":"55","uiElement":{"mainTitle":{"title":"相似曲重复"}}}
              ]}]},
              {"code":"SONG_PLAY_ABOUT_RELATED_PLAYLIST","creatives":[{"resources":[
                {"resourceType":"playlist","resourceId":"66","uiElement":{"mainTitle":{"title":"歌单"}},"resourceExt":{"playCount":7}}
              ]}]}
            ]}}
        """.trimIndent()
        val w = parseSongWiki(json)
        assertEquals(2, w.memories.size)
        assertEquals("FirstListen", w.memories[0].kind)
        assertEquals("2026-01-02", w.memories[0].date)
        assertEquals("TotalPlay", w.memories[1].kind)
        assertEquals(88L, w.memories[1].playCount)
        assertEquals(120L, w.memories[1].durationMinutes)
        assertEquals("总时长两小时", w.memories[1].text)
        assertEquals(1, w.tagGroups.size)
        assertEquals(listOf("摇滚", "流行"), w.tagGroups[0].values)
        assertEquals(1, w.reviews.size)
        assertEquals("好听", w.reviews[0].body)
        assertEquals("乐评人", w.reviews[0].attribution)
        val sheetAttr = w.attributes.first { it.title == "曲谱" }
        assertEquals("G调", sheetAttr.value)
        val assoc = w.associationGroups.single()
        assertEquals("3个", assoc.countText)
        assertEquals("推荐1", assoc.details[0].title)
        assertEquals("副题", assoc.details[0].subtitle)
        assertEquals("说明", assoc.details[0].body)
        assertEquals(1, w.similarSongs.size)
        assertEquals("55", w.similarSongs[0].id)
        assertEquals("歌手A", w.similarSongs[0].artist)
        assertEquals("https://s/1.png", w.similarSongs[0].artworkUrl)
        assertEquals(1, w.relatedPlaylists.size)
        assertEquals(7L, w.relatedPlaylists[0].playCount)
        assertEquals("https://act/1", w.contributionUrl)
    }

    @Test
    fun privateConversationsParsed() {
        val json = """
            {"msgs":[
              {"fromUser":{"userId":100,"nickname":"张三","avatarUrl":"http://a/1.png"},"toUser":{"userId":200,"nickname":"李四"},
               "lastMsg":"{\"msg\":\"在吗\"}",
               "lastMsgTime":500,"newMsgCount":2},
              {"fromUser":{"userId":8888,"nickname":"官方号消息"},"toUser":{"userId":200},
               "lastMsg":{"msg":"公告"},"lastMsgTime":600,"newMsgCount":0,"aggregationType":1}
            ]}
        """.trimIndent()
        val list = parsePrivateConversations(json)
        assertEquals(2, list.size)
        assertEquals("100-200", list[0].id)
        assertEquals("在吗", list[0].summary)
        assertEquals(500L, list[0].lastMessageTime)
        assertEquals(2, list[0].unreadCount)
        assertEquals("张三", list[0].fromUser?.nickname)
        assertEquals("https://a/1.png", list[0].fromUser?.avatarUrl)
        assertEquals("李四", list[0].toUser?.nickname)
        assertTrue(list[1].isOfficialGroup)
        assertEquals("公告", list[1].summary)
    }

    fun privateMessagesSorted() {
        val json = """
            {"msgs":[
              {"id":"b","time":30,"fromUser":{"userId":1},"toUser":{"userId":2},"msg":"{\"msg\":\"晚\"}"},
              {"id":"a","time":10,"fromUser":{"userId":2},"toUser":{"userId":1},"msg":"{\"msg\":\"早\"}"}
            ]}
        """.trimIndent()
        val rows = parsePrivateMessages(json)
        assertEquals(listOf("a", "b"), rows.map { it.id })
        assertEquals(10L, rows[0].time)
        assertEquals("早", rows[0].payload.text)
    }

    @Test
    fun officialConversationsParsed() {
        val inner = """[{"userInfoVO":{"userInfoDetailList":[{"userId":777,"nickname":"教务","avatarUrl":"http://o/1.png"}]},"lastMsg":{"time":42,"briefText":"考试安排","noticeAccountFlag":true,"noticeAccount":{"name":"教务处","avatarUrl":"http://o/2.png"}},"msgCountVO":{"unreadCount":3}}]"""
        val json = """{"data":{"records":""" + "\"" + inner.replace("\"", "\\\"") + "\"" + ""","more":true}}"""
        val page = parseOfficialConversations(json)
        assertTrue(page.hasMore)
        assertEquals(42L, page.nextTime)
        val c = page.conversations.single()
        assertEquals("777", c.id)
        assertEquals("教务处", c.fromUser?.nickname)
        assertEquals("https://o/2.png", c.fromUser?.avatarUrl)
        assertNull(c.fromUser?.remarkName)
        assertEquals("考试安排", c.summary)
        assertEquals(3, c.unreadCount)
        assertFalse(c.isOfficialGroup)
    }

    @Test
    fun messageContactsDedupeAndPage() {
        val json = """
            {"follow":[
              {"userId":1,"nickname":"A"},
              {"userId":1,"nickname":"A重复"},
              {"userId":2,"nickname":"B","avatarDetail":{"identityIconUrl":"http://b/1.png"}}
            ]}
        """.trimIndent()
        val page = parseMessageContacts(json, offset = 10, limit = 2)
        assertEquals(2, page.contacts.size)
        assertEquals("A", page.contacts[0].nickname)
        assertEquals("https://b/1.png", page.contacts[1].avatarBadgeUrl)
        assertEquals(13, page.nextOffset)
        assertTrue(page.hasMore) // rows=3 >= limit=2
    }

    @Test
    fun contactRejectsBadId() {
        val json = """{"follow":[{"userId":0,"nickname":"x"},{"userId":"abc","nickname":"y"}],"more":false}"""
        val page = parseMessageContacts(json)
        assertTrue(page.contacts.isEmpty())
    }
}
