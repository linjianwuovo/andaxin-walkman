package com.andaxin.feature.music

import com.andaxin.core.net.HttpBody
import com.andaxin.core.net.HttpCall
import com.andaxin.core.net.formUrlEncode
import com.andaxin.core.net.HttpReply
import com.andaxin.core.net.NeteaseWireCodec
import com.andaxin.core.concurrency.nowMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/*
 * 网易云协议层：只拼 URL 和拆 JSON，不碰网络也不碰 UI。
 * 只用匿名老接口（搜索、取直链、歌词），不引签名也不碰 Apple Music 官方 API。
 */

private const val UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
private const val ANON_COOKIE = "os=pc; appver=8.9.70; __csrf="

private fun baseHeaders(musicU: String?): List<Pair<String, String>> {
    val cookie = if (musicU.isNullOrBlank()) ANON_COOKIE else "$ANON_COOKIE; MUSIC_U=$musicU"
    return listOf(
        "User-Agent" to UA,
        "Referer" to "https://music.163.com/",
        "Cookie" to cookie,
    )
}

data class MusicSong(
    val id: Long,
    val name: String,
    val artist: String,
    val album: String,
    val cover: String = "",
    val duration: Long = 0L,
    val artistId: Long = 0L,
    val albumId: Long = 0L,
)

fun neteaseSearchCall(query: String, limit: Int = 20, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/search/get/?s=" + formUrlEncode(query) +
        "&type=1&limit=" + limit.coerceIn(1, 50) + "&offset=0",
    headers = baseHeaders(musicU),
)

fun neteaseSongUrlCall(id: Long, br: Int = 128000, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/song/enhance/player/url?ids=%5B" + id + "%5D&br=" + br,
    headers = baseHeaders(musicU),
)

fun neteaseOuterUrl(id: Long): String = "https://music.163.com/song/media/outer/url?id=" + id + ".mp3"

fun neteaseTopListCall(musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/toplist/detail",
    headers = baseHeaders(musicU),
)

fun neteasePlaylistDetailCall(id: Long, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/playlist/detail?id=" + id,
    headers = baseHeaders(musicU),
)

fun neteaseAlbumCall(id: Long, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/album/" + id,
    headers = baseHeaders(musicU),
)

fun neteaseArtistCall(id: Long, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/artist/" + id,
    headers = baseHeaders(musicU),
)

fun neteaseArtistAlbumsCall(id: Long, limit: Int = 30, offset: Int = 0, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/artist/albums/" + id + "?limit=" + limit + "&offset=" + offset,
    headers = baseHeaders(musicU),
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val wordTimes: List<Long> = emptyList(),
    val translation: String = "",
    val phonetic: String = "",
)

data class MusicCatalogItem(val id: Long, val name: String, val cover: String, val count: Int = 0)
data class MusicArtistDetail(val id: Long, val name: String, val cover: String, val description: String)
data class MusicAlbumDetail(val id: Long, val name: String, val cover: String, val artist: String, val description: String, val songs: List<MusicSong>)
data class MusicPlaylistDetail(val id: Long, val name: String, val cover: String, val description: String, val playCount: Long, val songs: List<MusicSong>)

fun neteaseLyricCall(id: Long, musicU: String? = null): HttpCall = HttpCall(
    method = "POST",
    url = "https://music.163.com/api/song/lyric/v1",
    headers = baseHeaders(musicU) + listOf("Content-Type" to "application/x-www-form-urlencoded"),
    body = HttpBody.Form(listOf("id" to id.toString(), "lv" to "-1", "kv" to "-1", "tv" to "-1", "rv" to "-1")),
)

fun neteaseTopListByIdCall(id: Long, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/toplist?id=" + id,
    headers = baseHeaders(musicU),
)

fun neteaseSearchSuggestCall(keyword: String, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/search/suggest/web?s=" + formUrlEncode(keyword),
    headers = baseHeaders(musicU),
)

fun neteasePlaylistCatalogueCall(musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/playlist/catalogue",
    headers = baseHeaders(musicU),
)

fun neteasePlaylistByCategoryCall(category: String, limit: Int = 30, offset: Int = 0, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/playlist/list?cat=" + formUrlEncode(category) + "&limit=" + limit + "&offset=" + offset,
    headers = baseHeaders(musicU),
)

fun neteasePodcastCategoryCall(musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/djradio/category/get",
    headers = baseHeaders(musicU),
)

fun neteaseSongDetailCall(ids: List<Long>, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/song/detail?ids=[" + ids.joinToString(",") + "]",
    headers = baseHeaders(musicU),
)

data class MusicComment(
    val commentId: Long,
    val user: String,
    val avatar: String,
    val content: String,
    val likedCount: Int,
    val timeMs: Long,
    val replyCount: Int,
)

data class MusicCommentPage(val comments: List<MusicComment>, val total: Int, val more: Boolean)

/** 歌曲评论：匿名老接口 /api/comment/music，cookie 头与其余调用同一套。 */
fun neteaseSongCommentsCall(id: Long, limit: Int = 20, offset: Int = 0, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/comment/music?id=" + id +
        "&limit=" + limit.coerceIn(1, 50) + "&offset=" + offset.coerceAtLeast(0),
    headers = baseHeaders(musicU),
)

fun parseSongComments(json: String): MusicCommentPage = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val comments = arrayOrEmpty(root, "comments").mapNotNull { el ->
        val user = runCatching { el.jsonObject["user"]?.jsonObject }.getOrNull()
        MusicComment(
            commentId = longOrNull(el, "commentId") ?: 0L,
            user = contentOrNull(user, "nickname").orEmpty(),
            avatar = firstCover(user),
            content = contentOrNull(el, "content").orEmpty(),
            likedCount = intOrNull(el, "likedCount") ?: 0,
            timeMs = longOrNull(el, "time") ?: 0L,
            replyCount = intOrNull(el, "replyCount") ?: 0,
        )
    }
    MusicCommentPage(
        comments = comments,
        total = intOrNull(root, "total") ?: comments.size,
        more = runCatching { root["more"]?.jsonPrimitive?.booleanOrNull == true }.getOrNull() ?: comments.isNotEmpty(),
    )
}.getOrElse { MusicCommentPage(emptyList(), 0, false) }

private fun contentOrNull(obj: JsonElement?, key: String): String? = runCatching { obj?.jsonObject?.get(key)?.jsonPrimitive?.contentOrNull }.getOrNull()
private fun longOrNull(obj: JsonElement?, key: String): Long? = runCatching { obj?.jsonObject?.get(key)?.jsonPrimitive?.longOrNull }.getOrNull()
private fun intOrNull(obj: JsonElement?, key: String): Int? = runCatching { obj?.jsonObject?.get(key)?.jsonPrimitive?.intOrNull }.getOrNull()
private fun arrayOrEmpty(obj: JsonElement?, key: String): List<JsonElement> = runCatching { obj?.jsonObject?.get(key)?.jsonArray?.toList() }.getOrNull().orEmpty()
private fun firstCover(obj: JsonElement?): String = listOf("coverImgUrl", "picUrl", "pic56x56Url", "cover", "img1v1Url").mapNotNull { contentOrNull(obj, it) }.firstOrNull().orEmpty()
private fun parseSongElement(obj: JsonElement): MusicSong {
    val artists = arrayOrEmpty(obj, "artists").ifEmpty { arrayOrEmpty(obj, "ar") }
    val album = obj.jsonObject["album"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
        ?: obj.jsonObject["al"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
    return MusicSong(
        id = longOrNull(obj, "id") ?: 0L,
        name = contentOrNull(obj, "name").orEmpty(),
        artist = artists.mapNotNull { contentOrNull(it, "name") }.joinToString(" / "),
        album = contentOrNull(album, "name") ?: contentOrNull(album, "title").orEmpty(),
        cover = firstCover(album),
        duration = longOrNull(obj, "duration") ?: longOrNull(obj, "dt") ?: 0L,
        artistId = artists.firstOrNull()?.let { longOrNull(it, "id") } ?: 0L,
        albumId = longOrNull(album, "id") ?: 0L,
    )
}

fun parseSearchSongs(json: String): List<MusicSong> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val result = root["result"]?.jsonObject ?: root
    val array = result["songs"]?.jsonArray.orEmpty()
    array.map(::parseSongElement)
}.getOrElse { emptyList() }

fun parseSongUrl(json: String): String = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val data = root["data"]?.jsonArray ?: return@runCatching ""
    data.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
}.getOrElse { "" }
fun parseSongArray(json: String): List<MusicSong> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val array = root["songs"]?.jsonArray ?: root["tracks"]?.jsonArray ?: root["data"]?.jsonArray ?: return@runCatching emptyList()
    array.map(::parseSongElement)
}.getOrElse { emptyList() }

fun parseRankings(json: String): List<MusicCatalogItem> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val list = root["list"]?.jsonArray.orEmpty()
    list.mapNotNull { item ->
        val id = longOrNull(item, "id") ?: return@mapNotNull null
        MusicCatalogItem(id, contentOrNull(item, "name").orEmpty(), firstCover(item), intOrNull(item, "updateFrequency") ?: 0)
    }
}.getOrElse { emptyList() }

fun parseCatalogItems(json: String, key: String): List<MusicCatalogItem> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val data = root["result"]?.jsonObject ?: root
    val list = data[key]?.jsonArray.orEmpty()
    list.mapNotNull { item ->
        val name = contentOrNull(item, "name").orEmpty()
        if (name.isEmpty()) return@mapNotNull null
        MusicCatalogItem(longOrNull(item, "id") ?: 0L, name, firstCover(item), intOrNull(item, "resourceCount") ?: 0)
    }
}.getOrElse { emptyList() }

fun parseSearchSuggestions(json: String): List<MusicSong> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val result = root["result"]?.jsonObject ?: root
    arrayOrEmpty(result, "songs").map(::parseSongElement)
}.getOrElse { emptyList() }

fun parseAlbumDetail(json: String): MusicAlbumDetail? = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val album = root["album"]?.jsonObject ?: root
    val id = longOrNull(album, "id") ?: return@runCatching null
    val artist = arrayOrEmpty(album, "artists").firstOrNull()?.let { contentOrNull(it, "name") } ?: contentOrNull(album, "artist").orEmpty()
    val songs = arrayOrEmpty(album, "songs").map(::parseSongElement)
    MusicAlbumDetail(id, contentOrNull(album, "name").orEmpty(), firstCover(album), artist, contentOrNull(album, "description").orEmpty(), songs)
}.getOrNull()

fun parseArtistDetail(json: String): MusicArtistDetail? = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val artist = root["artist"]?.jsonObject ?: root
    val id = longOrNull(artist, "id") ?: return@runCatching null
    MusicArtistDetail(id, contentOrNull(artist, "name").orEmpty(), firstCover(artist), contentOrNull(artist, "briefDesc").orEmpty())
}.getOrNull()

fun parseArtistAlbums(json: String): List<MusicCatalogItem> = parseCatalogItems(json, "hotAlbums")

fun parsePlaylistDetail(json: String): MusicPlaylistDetail? = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val playlist = root["playlist"]?.jsonObject ?: return@runCatching null
    val id = longOrNull(playlist, "id") ?: return@runCatching null
    val songs = arrayOrEmpty(playlist, "tracks").map(::parseSongElement)
    MusicPlaylistDetail(id, contentOrNull(playlist, "name").orEmpty(), firstCover(playlist), contentOrNull(playlist, "description").orEmpty(), longOrNull(playlist, "playCount") ?: 0L, songs)
}.getOrNull()

private val classicTimeRegex = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")
private val richChunkRegex = Regex("<cy([^>]*)>(.*?)</cy>", RegexOption.DOT_MATCHES_ALL)
private val richTimeRegex = Regex("(?:timestamp|t|d)=\\s*['\"]?([^'\"\\s>]+)['\"]?")
private val ttmlLineRegex = Regex("<p([^>]*)>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
private val ttmlSpanRegex = Regex("<span([^>]*)>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)
private fun stripTags(value: String): String = value.replace(Regex("<[^>]*>"), "")
private fun timeMs(raw: String): Long {
    val value = raw.trim()
    if (value.isEmpty()) return 0L
    if (value.all { it.isDigit() }) return value.toLongOrNull() ?: 0L
    if (value.endsWith("ms")) return (value.removeSuffix("ms").toLongOrNull() ?: 0L)
    if (value.endsWith('m')) return (value.removeSuffix("m").toLongOrNull() ?: 0L) * 60000L
    if (value.endsWith('h')) return (value.removeSuffix("h").toLongOrNull() ?: 0L) * 3600000L
    if (value.endsWith('s')) return parseClockTime(value.dropLast(1))
    return parseClockTime(value)
}
private fun parseClockTime(value: String): Long {
    val parts = value.split(':')
    val secondsPart = parts.last()
    val decimal = secondsPart.split('.', limit = 2)
    val seconds = (decimal[0].toLongOrNull() ?: 0L)
    val millis = decimal.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
    var minutes = 0L
    for (index in 0 until parts.size - 1) minutes = minutes * 60L + (parts[index].toLongOrNull() ?: 0L)
    return minutes * 60000L + seconds * 1000L + millis
}
private fun classicLrcTimeMs(line: String): Long? {
    val match = classicTimeRegex.find(line) ?: return null
    val minute = match.groupValues[1].toLongOrNull() ?: 0L
    val second = match.groupValues[2].toLongOrNull() ?: 0L
    val fraction = match.groupValues[3]
    val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
    return minute * 60000L + second * 1000L + millis
}
private fun parseClassicLrc(raw: String): List<LyricLine> {
    val result = mutableListOf<LyricLine>()
    raw.lineSequence().forEach { line ->
        val text = line.replace(classicTimeRegex, "").trim()
        classicTimeRegex.findAll(line).forEach { match ->
            classicLrcTimeMs(match.value)?.let { time ->
                result.add(LyricLine(time, text.ifEmpty { "♪" }))
            }
        }
    }
    return result.sortedBy { it.timeMs }
}
private fun parseRichLyrics(raw: String): List<LyricLine> {
    val result = mutableListOf<LyricLine>()
    richChunkRegex.findAll(raw).forEach { chunk ->
        val attrs = chunk.groupValues[1]
        val times = richTimeRegex.findAll(attrs).map { timeMs(it.groupValues[1].trim('"', '\'')) }.toList()
        val start = times.firstOrNull() ?: return@forEach
        val text = stripTags(chunk.groupValues[2]).trim()
        if (text.isNotEmpty()) result.add(LyricLine(start, text))
    }
    if (result.isNotEmpty()) return result.sortedBy { it.timeMs }
    return parseClassicLrc(stripTags(raw))
}
private fun parseTtmlLyrics(raw: String): List<LyricLine> {
    val result = mutableListOf<LyricLine>()
    ttmlLineRegex.findAll(raw).forEach { line ->
        val beginAttr = line.groupValues[1]
        val begin = Regex("begin\\s*=\\s*['\"]?([^'\"\\s>]+)['\"]?").find(beginAttr)?.groupValues?.get(1) ?: "0"
        val start = timeMs(begin)
        val inner = line.groupValues[2]
        val spans = ttmlSpanRegex.findAll(inner).toList()
        if (spans.isEmpty()) {
            val text = stripTags(inner).trim()
            if (text.isNotEmpty()) result.add(LyricLine(start, text))
        } else spans.forEach { span ->
            val spanAttr = span.groupValues[1]
            val spanBegin = Regex("begin\\s*=\\s*['\"]?([^'\"\\s>]+)['\"]?").find(spanAttr)?.groupValues?.get(1) ?: begin
            val text = stripTags(span.groupValues[2]).trim()
            if (text.isNotEmpty()) result.add(LyricLine(timeMs(spanBegin), text))
        }
    }
    if (result.isNotEmpty()) return result.sortedBy { it.timeMs }
    return parseClassicLrc(stripTags(raw))
}
private val yrcLineRegex = Regex("""^\[(\d+),(\d+)\](.*)$""")
private val yrcWordRegex = Regex("""\((\d+),(\d+),\d+\)""")

private fun parseYrcLyrics(raw: String): List<LyricLine> = raw.lineSequence().mapNotNull { row ->
    val line = yrcLineRegex.matchEntire(row.trim()) ?: return@mapNotNull null
    val start = line.groupValues[1].toLongOrNull() ?: return@mapNotNull null
    val content = line.groupValues[3]
    val words = yrcWordRegex.findAll(content).toList()
    if (words.isEmpty()) return@mapNotNull null
    val text = StringBuilder()
    val times = mutableListOf<Long>()
    words.forEachIndexed { index, word ->
        val wordStart = word.groupValues[1].toLongOrNull() ?: return@forEachIndexed
        val end = words.getOrNull(index + 1)?.range?.first ?: content.length
        val chunk = content.substring(word.range.last + 1, end)
        text.append(chunk)
        repeat(chunk.length) { times.add((wordStart - start).coerceAtLeast(0L)) }
    }
    text.toString().takeIf { it.isNotBlank() }?.let { LyricLine(start, it, times) }
}.sortedBy { it.timeMs }.toList()

private fun parseLyricPayload(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    if (raw.trimStart().startsWith("{")) return runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        val translated = arrayOrEmpty(obj, "translatedLyric").flatMap { e ->
            parseClassicLrc(contentOrNull(e, "lineLyric").orEmpty())
        }
        if (translated.isNotEmpty()) translated else parseClassicLrc(contentOrNull(obj, "lyric").orEmpty())
    }.getOrElse { parseClassicLrc(raw) }
    if (raw.contains("<p") && raw.contains("</p>")) return parseTtmlLyrics(raw)
    if (raw.contains("<cy")) return parseRichLyrics(raw)
    val yrc = parseYrcLyrics(raw)
    return yrc.ifEmpty { parseClassicLrc(raw) }
}

private fun lyricPayload(value: JsonElement?): String = when (value) {
    is JsonPrimitive -> value.contentOrNull
    is JsonObject -> contentOrNull(value, "lyric") ?: contentOrNull(value, "content")
    else -> null
}.orEmpty()

private fun mergeLyricTranslations(original: List<LyricLine>, translations: List<LyricLine>): List<LyricLine> {
    if (translations.isEmpty()) return original
    val attached = mutableMapOf<Int, String>()
    if (original.any { it.wordTimes.isNotEmpty() }) {
        for (translation in translations) {
            val nearest = original.indices.filter { it !in attached }
                .minWithOrNull(compareBy<Int> { kotlin.math.abs(original[it].timeMs - translation.timeMs) }
                    .thenByDescending { original[it].text.length }) ?: continue
            if (kotlin.math.abs(original[nearest].timeMs - translation.timeMs) <= 3000L) {
                attached[nearest] = translation.text
            }
        }
    } else {
        var nearest = 0
        for ((index, line) in original.withIndex()) {
            while (nearest < translations.lastIndex &&
                kotlin.math.abs(translations[nearest].timeMs - line.timeMs) >
                kotlin.math.abs(translations[nearest + 1].timeMs - line.timeMs)) nearest++
            attached[index] = translations[nearest].text
        }
    }
    return original.mapIndexed { index, line ->
        line.copy(translation = attached[index].orEmpty().takeUnless { it == line.text }.orEmpty())
    }
}

internal fun attachMusicPhonetics(original: List<LyricLine>, phonetics: List<LyricLine>): List<LyricLine> {
    if (phonetics.isEmpty()) return original
    data class Match(val lineIndex: Int, val phoneticIndex: Int, val distance: Long)
    val candidates = buildList {
        original.forEachIndexed { lineIndex, line ->
            phonetics.forEachIndexed { phoneticIndex, phonetic ->
                val distance = kotlin.math.abs(line.timeMs - phonetic.timeMs)
                if (distance in 0L..1_000L && phonetic.text.isNotBlank() && phonetic.text != "♪" &&
                    !phonetic.text.startsWith("//")) add(Match(lineIndex, phoneticIndex, distance))
            }
        }
    }.sortedBy { it.distance }
    val matches = mutableMapOf<Int, Int>()
    val used = mutableSetOf<Int>()
    for (match in candidates) {
        if (match.lineIndex !in matches && match.phoneticIndex !in used) {
            matches[match.lineIndex] = match.phoneticIndex
            used += match.phoneticIndex
        }
    }
    return original.mapIndexed { index, line ->
        val phonetic = matches[index]?.let { phonetics[it].text }
        if (line.phonetic.isNotBlank() || phonetic == null) line else line.copy(phonetic = phonetic)
    }
}

fun parseLyrics(json: String): List<LyricLine> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val lrcObject = root["lrc"] as? JsonObject ?: root
    val original = sequenceOf("ttml", "yrc", "qrc", "lrc", "translatedLrc")
        .map { key -> parseLyricPayload(lyricPayload(lrcObject[key] ?: root[key])) }
        .firstOrNull { it.isNotEmpty() }.orEmpty()
    val translations = sequenceOf("ytlrc", "tlyric", "translatedLrc").map { key ->
        parseLyricPayload(lyricPayload(root[key] ?: lrcObject[key]))
            .filter { it.text != "♪" && it.text.isNotBlank() && !it.text.startsWith("//") }
    }.firstOrNull { it.isNotEmpty() }.orEmpty()
    val phonetics = runCatching {
        parseLyricPayload(lyricPayload(root["romalrc"] ?: lrcObject["romalrc"]))
    }.getOrDefault(emptyList())
    attachMusicPhonetics(mergeLyricTranslations(original, translations), phonetics)
}.getOrElse { emptyList() }

internal fun displayedLyricTranslation(line: LyricLine, enabled: Boolean): String? =
    line.translation.takeIf { enabled && it.isNotBlank() && it != line.text }

internal fun displayedLyricPhonetic(line: LyricLine, enabled: Boolean): String? =
    line.phonetic.takeIf { enabled && it.isNotBlank() && it != line.text }

data class MusicSongPage(val songs: List<MusicSong>, val more: Boolean, val total: Int)

data class MusicHistoryEntry(val song: MusicSong, val playedAt: Long?)

data class MusicHistoryPage(val entries: List<MusicHistoryEntry>, val remoteEnabled: Boolean)

/** Device-local history transition. A resumed/restarted current item must not be recorded again. */
fun recordLocalPlayback(
    existing: List<MusicHistoryEntry>,
    song: MusicSong,
    playedAt: Long,
    isNewTrack: Boolean,
    maximum: Int = 100,
): List<MusicHistoryEntry> {
    if (!isNewTrack || song.id <= 0L || maximum <= 0) return existing
    return (listOf(MusicHistoryEntry(song, playedAt)) + existing.filterNot { it.song.id == song.id })
        .take(maximum)
}

fun neteaseRecentSongsCall(musicU: String, limit: Int = 100): HttpCall {
    require(musicU.isNotBlank()) { "请先登录网易云" }
    return HttpCall(
        method = "POST",
        url = "https://music.163.com/api/play-record/song/list",
        headers = baseHeaders(musicU),
        body = HttpBody.Form(listOf("limit" to limit.coerceIn(1, 100).toString())),
    )
}

fun parseRecentSongs(json: String): MusicHistoryPage {
    val root = checkedMusicRoot(json)
    val data = root["data"]?.jsonObject ?: return MusicHistoryPage(emptyList(), remoteEnabled = false)
    val entries = data["list"]?.jsonArray.orEmpty().mapNotNull { item ->
        val entry = item.jsonObject
        val songObject = entry["song"] ?: entry["simpleSong"] ?: return@mapNotNull null
        val song = parseSongElement(songObject)
        if (song.id <= 0L) return@mapNotNull null
        val time = longOrNull(item, "playTime") ?: longOrNull(item, "playedAt")
        MusicHistoryEntry(song, time)
    }
    return MusicHistoryPage(entries, remoteEnabled = true)
}

fun mergeRecentSongs(
    local: List<MusicHistoryEntry>,
    remote: List<MusicHistoryEntry>?,
    maximum: Int = 100,
): List<MusicHistoryEntry> {
    data class Candidate(val entry: MusicHistoryEntry, val order: Int)
    val chosen = linkedMapOf<Long, Candidate>()
    (local + remote.orEmpty()).forEachIndexed { index, entry ->
        val prior = chosen[entry.song.id]
        val newer = prior == null || when {
            entry.playedAt == null -> false
            prior.entry.playedAt == null -> true
            else -> entry.playedAt > prior.entry.playedAt
        }
        if (newer) chosen[entry.song.id] = Candidate(entry, prior?.order ?: index)
    }
    return chosen.values.sortedWith { left, right ->
        when {
            left.entry.playedAt == null && right.entry.playedAt == null -> left.order.compareTo(right.order)
            left.entry.playedAt == null -> 1
            right.entry.playedAt == null -> -1
            left.entry.playedAt != right.entry.playedAt -> right.entry.playedAt.compareTo(left.entry.playedAt)
            else -> left.order.compareTo(right.order)
        }
    }.take(maximum.coerceAtLeast(0)).map { it.entry }
}

fun neteasePodcastRadiosCall(categoryId: Long = 0L, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = if (categoryId > 0L) "https://music.163.com/api/djradio/recommend?cateId=$categoryId"
          else "https://music.163.com/api/djradio/recommend/v1",
    headers = baseHeaders(musicU),
)

fun neteasePodcastProgramsCall(radioId: Long, limit: Int = 30, offset: Int = 0, musicU: String? = null): HttpCall = HttpCall(
    method = "GET",
    url = "https://music.163.com/api/dj/program/byradio?radioId=$radioId&limit=${limit.coerceIn(1, 100)}&offset=${offset.coerceAtLeast(0)}&asc=false",
    headers = baseHeaders(musicU),
)

fun neteaseCloudSongsCall(musicU: String, limit: Int = 50, offset: Int = 0): HttpCall {
    require(musicU.isNotBlank()) { "请先登录网易云" }
    return HttpCall(
        method = "GET",
        url = "https://music.163.com/api/v1/cloud/get?limit=${limit.coerceIn(1, 100)}&offset=${offset.coerceAtLeast(0)}",
        headers = baseHeaders(musicU),
    )
}

private fun checkedMusicRoot(json: String): JsonObject {
    val root = Json.parseToJsonElement(json).jsonObject
    val code = root["code"]?.jsonPrimitive?.intOrNull
    check(code == null || code == 200) {
        if (code == 301 || code == 302) "登录已失效，请重新登录网易云"
        else contentOrNull(root, "message") ?: contentOrNull(root, "msg") ?: "音乐服务暂不可用（$code）"
    }
    return root
}

fun parsePodcastRadios(json: String): List<MusicCatalogItem> =
    checkedMusicRoot(json)["djRadios"]?.jsonArray.orEmpty().mapNotNull { item ->
        val id = longOrNull(item, "id") ?: return@mapNotNull null
        val name = contentOrNull(item, "name") ?: return@mapNotNull null
        MusicCatalogItem(id, name, firstCover(item), intOrNull(item, "programCount") ?: 0)
    }

fun parsePodcastPrograms(json: String): MusicSongPage {
    val root = checkedMusicRoot(json)
    val songs = root["programs"]?.jsonArray.orEmpty().mapNotNull { program ->
        val main = program.jsonObject["mainSong"] ?: return@mapNotNull null
        val parsed = parseSongElement(main)
        if (parsed.id <= 0L) return@mapNotNull null
        parsed.copy(
            name = contentOrNull(program, "name") ?: parsed.name,
            cover = contentOrNull(program, "coverUrl") ?: parsed.cover,
            duration = longOrNull(program, "duration") ?: parsed.duration,
        )
    }
    return MusicSongPage(songs, root["more"]?.jsonPrimitive?.booleanOrNull ?: false, intOrNull(root, "count") ?: songs.size)
}

fun parseCloudSongs(json: String): MusicSongPage {
    val root = checkedMusicRoot(json)
    val songs = root["data"]?.jsonArray.orEmpty().mapNotNull { entry ->
        val simple = entry.jsonObject["simpleSong"]
        val parsed = simple?.let(::parseSongElement)
        val id = longOrNull(entry, "songId") ?: parsed?.id ?: return@mapNotNull null
        if (id <= 0L) return@mapNotNull null
        MusicSong(
            id = id,
            name = contentOrNull(entry, "songName") ?: parsed?.name.orEmpty(),
            artist = parsed?.artist?.takeIf { it.isNotBlank() } ?: contentOrNull(entry, "artist").orEmpty(),
            album = parsed?.album?.takeIf { it.isNotBlank() } ?: contentOrNull(entry, "album").orEmpty(),
            cover = parsed?.cover.orEmpty(), duration = parsed?.duration ?: 0L,
            artistId = parsed?.artistId ?: 0L, albumId = parsed?.albumId ?: 0L,
        )
    }
    return MusicSongPage(songs, root["hasMore"]?.jsonPrimitive?.booleanOrNull ?: false, intOrNull(root, "count") ?: songs.size)
}


// ==== 网易云 weapi/eapi 线路：每日推荐 / 歌曲百科 / 消息族 ====
// 请求真形对齐 .local/meisource/index.js（wireRequest/wirePayload/respondFeature）：
// weapi = POST https://music.163.com/weapi/<rest>；eapi = POST https://interface3.music.163.com/eapi/<rest>。

private const val WIRE_WEB = "https://music.163.com"
private const val WIRE_EAPI_HOST = "https://interface3.music.163.com"
private const val WIRE_CSRF = "40ab38f0a305fc4c7ff68e636bcf34aa"
private const val WIRE_UA_WEAPI =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0"
private const val WIRE_UA_EAPI =
    "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Safari/537.36 Chrome/91.0.4472.164 NeteaseMusicDesktop/3.0.18.203152"
private const val WIRE_OSVER = "Microsoft-Windows-10-Professional-build-22631-64bit"
private const val WIRE_APPVER = "3.0.18.203152"
private const val WIRE_VERSIONCODE = "6006066"
private const val WIRE_BUILDVER = "1768990079"
private const val WIRE_RESOLUTION = "2268x1080"

private val WIRE_ID_RE = Regex("^[1-9][0-9]{0,18}$")

private fun wireRandomHex(length: Int): String {
    val digits = "0123456789abcdef"
    return (1..length).map { digits[kotlin.random.Random.nextInt(16)] }.joinToString("")
}

private val wireDeviceId: String = wireRandomHex(32)
private val wireNuid: String = wireRandomHex(32)

private fun jsonEscape(value: String): String = buildString {
    append('"')
    for (c in value) when (c) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> if (c.code < 0x20) append("\\u").append(c.code.toString(16).padStart(4, '0')) else append(c)
    }
    append('"')
}

private fun jsonValue(value: Any?): String = when (value) {
    null -> "null"
    is Boolean, is Int, is Long, is Double -> value.toString()
    else -> jsonEscape(value.toString())
}

private fun wireJson(vararg fields: Pair<String, Any?>): String =
    fields.joinToString(",", "{", "}") { (k, v) -> jsonEscape(k) + ":" + jsonValue(v) }

private fun eapiHeader(musicU: String?): String {
    val fields = mutableListOf<Pair<String, Any?>>(
        "osver" to WIRE_OSVER,
        "deviceId" to wireDeviceId,
        "os" to "pc",
        "appver" to WIRE_APPVER,
        "versioncode" to WIRE_VERSIONCODE,
        "mobilename" to "Mi+A3",
        "buildver" to WIRE_BUILDVER,
        "resolution" to WIRE_RESOLUTION,
        "__csrf" to WIRE_CSRF,
        "channel" to "netease",
        "requestId" to (nowMillis().toString() + "-" + wireRandomHex(8)),
    )
    if (!musicU.isNullOrBlank()) fields += "MUSIC_U" to musicU
    return fields.joinToString(",", "{", "}") { (k, v) -> jsonEscape(k) + ":" + jsonValue(v) }
}

private fun eapiData(fields: List<Pair<String, Any?>>, musicU: String?): String {
    val parts = fields.map { (k, v) -> jsonEscape(k) + ":" + jsonValue(v) }.toMutableList()
    parts += jsonEscape("header") + ":" + eapiHeader(musicU)
    parts += jsonEscape("e_r") + ":false"
    return parts.joinToString(",", "{", "}")
}

private fun wireCookie(musicU: String?): String = buildString {
    append("os=pc; appver=").append(WIRE_APPVER)
    append("; osver=").append(WIRE_OSVER)
    append("; channel=netease; versioncode=").append(WIRE_VERSIONCODE)
    append("; mobilename=Mi+A3; buildver=").append(WIRE_BUILDVER)
    append("; resolution=").append(WIRE_RESOLUTION)
    append("; deviceId=").append(wireDeviceId)
    append("; brand=Android; packageType=release; ntes_kaola_ad=1")
    append("; _ntes_nuid=").append(wireNuid)
    append("; WNMCID=").append(wireNuid)
    append("; WEVNSM=1.0.0; __csrf=").append(WIRE_CSRF)
    if (!musicU.isNullOrBlank()) append("; MUSIC_U=").append(musicU)
}

private fun wireCall(mode: String, rest: String, data: String, musicU: String?): HttpCall {
    val weapi = mode == NeteaseWireCodec.MODE_WEAPI
    val url = (if (weapi) WIRE_WEB else WIRE_EAPI_HOST) + (if (weapi) "/weapi/" else "/eapi/") + rest
    val headers = buildList {
        add("User-Agent" to if (weapi) WIRE_UA_WEAPI else WIRE_UA_EAPI)
        add("Content-Type" to "application/x-www-form-urlencoded")
        add("Cookie" to wireCookie(musicU))
        if (weapi) add("Referer" to WIRE_WEB)
    }
    return HttpCall(
        method = "POST",
        url = url,
        headers = headers,
        body = HttpBody.Form(NeteaseWireCodec.encodeForm(mode, "/api/" + rest, data)),
    )
}

/** eapi 回包可能是 AES-ECB 密文（解密后还可能套 gzip），统一走 codec 解回文本。 */
fun neteaseReplyText(reply: HttpReply, mode: String): String = NeteaseWireCodec.decodeText(reply.bodyBytes, mode)

// ---- 归一化模型（对齐 index.js respondFeature 的输出形状）----

data class MusicDailyRecommendation(val songId: Long, val reason: String)

data class MusicDailySongs(
    val title: String,
    val description: String,
    val creatorName: String,
    val updatedAtMs: Long,
    val songs: List<MusicSong>,
    val recommendations: List<MusicDailyRecommendation>,
)

data class WikiMemory(
    val id: String,
    val kind: String,
    val date: String?,
    val playCount: Long?,
    val durationMinutes: Long?,
    val text: String?,
)

data class WikiTagGroup(val id: String, val title: String, val values: List<String>)
data class WikiAttribute(val id: String, val title: String, val value: String)
data class WikiDetail(val id: String, val title: String, val subtitle: String?, val body: String?)
data class WikiAssociationGroup(val id: String, val title: String, val countText: String?, val details: List<WikiDetail>)
data class WikiReview(val id: String, val attribution: String, val body: String)
data class WikiSimilarSong(val id: String, val title: String, val artist: String?, val note: String?, val artworkUrl: String?)
data class WikiRelatedPlaylist(val id: String, val title: String, val artworkUrl: String?, val playCount: Long?)

data class MusicSongWiki(
    val memories: List<WikiMemory> = emptyList(),
    val tagGroups: List<WikiTagGroup> = emptyList(),
    val attributes: List<WikiAttribute> = emptyList(),
    val associationGroups: List<WikiAssociationGroup> = emptyList(),
    val reviews: List<WikiReview> = emptyList(),
    val similarSongs: List<WikiSimilarSong> = emptyList(),
    val relatedPlaylists: List<WikiRelatedPlaylist> = emptyList(),
    val contributionUrl: String? = null,
)

data class MessageUser(
    val id: String,
    val nickname: String,
    val avatarUrl: String?,
    val signature: String?,
    val remarkName: String?,
    val avatarBadgeUrl: String?,
)

data class MessageResource(val kind: String, val id: String, val title: String, val subtitle: String?, val artworkUrl: String?)
data class MessagePayload(val text: String, val resource: MessageResource?)

data class MessageConversation(
    val id: String,
    val fromUser: MessageUser?,
    val toUser: MessageUser?,
    val lastMessageTime: Long,
    val summary: String,
    val unreadCount: Int,
    val isOfficialGroup: Boolean,
)

data class MessageRow(val id: String, val fromUser: MessageUser?, val toUser: MessageUser?, val time: Long, val payload: MessagePayload)
data class MessageConversationsPage(val conversations: List<MessageConversation>, val hasMore: Boolean, val nextTime: Long)
data class MessageContactsPage(val contacts: List<MessageUser>, val hasMore: Boolean, val nextOffset: Int)

// ---- ui helper（songWikiData 的 ui* 家族）----

private fun nullableText(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }
private fun textMax(value: String?, max: Int): String = (value ?: "").let { if (it.length > max) it.substring(0, max) else it }
private fun uniqueText(values: List<String?>): List<String> = values.mapNotNull { nullableText(it) }.distinct()

private fun artwork(url: String?): String? {
    val v = textMax(url, 8192).trim()
    return when {
        v.isEmpty() -> null
        v.startsWith("http://") -> "https://" + v.substring(7)
        v.startsWith("https://") -> v
        else -> null
    }
}

private fun uiMain(ui: JsonElement?): String? = nullableText(contentOrNull(ui?.jsonObject?.get("mainTitle"), "title"))

private fun uiSubs(ui: JsonElement?): List<String> {
    val many = uniqueText(arrayOrEmpty(ui, "subTitles").map { contentOrNull(it, "title") })
    return if (many.isNotEmpty()) many
    else listOfNotNull(nullableText(contentOrNull(ui?.jsonObject?.get("subTitle"), "title")))
}

private fun uiTexts(ui: JsonElement?): List<String> = uniqueText(arrayOrEmpty(ui, "textLinks").map { contentOrNull(it, "text") })
private fun uiDescriptions(ui: JsonElement?): List<String> = uniqueText(arrayOrEmpty(ui, "descriptions").map { contentOrNull(it, "description") })
private fun uiButtons(ui: JsonElement?): List<String> = uniqueText(arrayOrEmpty(ui, "buttons").map { contentOrNull(it, "text") })
private fun uiImage(ui: JsonElement?): String? = artwork(contentOrNull(arrayOrEmpty(ui, "images").firstOrNull(), "imageUrl"))
private fun blockResources(block: JsonElement?): List<JsonElement> = arrayOrEmpty(block, "creatives").flatMap { arrayOrEmpty(it, "resources") }

// ---- 端点调用 ----

/** 每日推荐（weapi /api/v3/discovery/recommend/songs，body {}）。 */
fun neteaseDailySongsCall(musicU: String? = null): HttpCall =
    wireCall(NeteaseWireCodec.MODE_WEAPI, "v3/discovery/recommend/songs", "{}", musicU)

/** 歌曲百科（eapi /api/song/play/about/block/page，字段 songId）。 */
fun neteaseSongWikiCall(songId: Long, musicU: String? = null): HttpCall =
    wireCall(NeteaseWireCodec.MODE_EAPI, "song/play/about/block/page", eapiData(listOf("songId" to songId), musicU), musicU)

/** 私信会话列表（weapi /api/msg/private/users）。 */
fun neteasePrivateConversationsCall(offset: Int = 0, limit: Int = 50, musicU: String? = null): HttpCall =
    wireCall(
        NeteaseWireCodec.MODE_WEAPI, "msg/private/users",
        wireJson("offset" to offset, "limit" to limit.coerceIn(1, 100), "total" to "true"), musicU,
    )

/** 私信历史（weapi /api/msg/private/history；before=-1 表示最新）。 */
fun neteasePrivateMessagesCall(userId: Long, before: Long = -1L, limit: Int = 100, musicU: String? = null): HttpCall =
    wireCall(
        NeteaseWireCodec.MODE_WEAPI, "msg/private/history",
        wireJson("userId" to userId, "time" to before, "limit" to limit.coerceIn(1, 100), "total" to "true"), musicU,
    )

/** 私信发送纯文本（eapi /api/msg/private/send；userIds 去重排序，msg ≤5000 字）。 */
fun neteaseSendPrivateTextCall(userIds: List<Long>, message: String, musicU: String? = null): HttpCall {
    val recipients = userIds.filter { it > 0 }.distinct().sorted()
    require(recipients.isNotEmpty()) { "userIds empty" }
    val text = message.trim()
    require(text.isNotEmpty() && text.length <= 5000) { "message" }
    return wireCall(
        NeteaseWireCodec.MODE_EAPI, "msg/private/send",
        eapiData(
            listOf(
                "type" to "text",
                "msg" to text,
                "userIds" to recipients.joinToString(",", "[", "]") { it.toString() },
            ),
            musicU,
        ),
        musicU,
    )
}

/** 发送结果：code == 200 视为成功。 */
fun neteaseSendOk(json: String): Boolean = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    root["code"]?.jsonPrimitive?.intOrNull == 200
}.getOrDefault(false)

/** 官方会话聚合（eapi /api/communication/aggregation/dialogue/list，records 是 JSON 字符串）。 */
fun neteaseOfficialConversationsCall(before: Long = -1L, limit: Int = 20, musicU: String? = null): HttpCall {
    val meta = wireJson("aggregationType" to 1, "relatedId" to 8888, "time" to before, "limit" to limit.coerceIn(1, 100))
    return wireCall(
        NeteaseWireCodec.MODE_EAPI, "communication/aggregation/dialogue/list",
        eapiData(listOf("dialogueAggregationQueryMeta" to meta), musicU), musicU,
    )
}

/** 联系人（关注列表，weapi /api/user/getfollows/<userId>）。 */
fun neteaseMessageContactsCall(userId: Long, offset: Int = 0, limit: Int = 100, musicU: String? = null): HttpCall =
    wireCall(
        NeteaseWireCodec.MODE_WEAPI, "user/getfollows/" + userId,
        wireJson("offset" to offset, "limit" to limit.coerceIn(1, 100), "order" to true), musicU,
    )

// ---- 解析 ----

private fun parseDailyTrack(obj: JsonElement): MusicSong {
    val album = obj.jsonObject["al"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
        ?: obj.jsonObject["album"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
    val artists = arrayOrEmpty(obj, "ar").ifEmpty { arrayOrEmpty(obj, "artists") }
    return MusicSong(
        id = longOrNull(obj, "id") ?: longOrNull(obj, "songId") ?: 0L,
        name = contentOrNull(obj, "name") ?: contentOrNull(obj, "title").orEmpty(),
        artist = artists.mapNotNull { contentOrNull(it, "name") }.joinToString(" / "),
        album = contentOrNull(album, "name") ?: contentOrNull(album, "title").orEmpty(),
        cover = artwork(contentOrNull(album, "picUrl") ?: contentOrNull(obj, "picUrl") ?: contentOrNull(obj, "coverUrl")).orEmpty(),
        duration = longOrNull(obj, "dt") ?: longOrNull(obj, "duration") ?: longOrNull(obj, "durationMs") ?: 0L,
        artistId = artists.firstOrNull()?.let { longOrNull(it, "id") } ?: 0L,
        albumId = album?.let { longOrNull(it, "id") } ?: 0L,
    )
}

/** 每日推荐：data.dailySongs + data.recommendReasons（只保留有对应曲目的理由）。 */
fun parseDailySongs(json: String): MusicDailySongs = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val data = root["data"] as? JsonObject ?: JsonObject(emptyMap())
    val songs = arrayOrEmpty(data, "dailySongs").map { parseDailyTrack(it) }
    val ids = songs.map { it.id }.toSet()
    val recommendations = arrayOrEmpty(data, "recommendReasons").mapNotNull { r ->
        val sid = longOrNull(r, "songId") ?: return@mapNotNull null
        MusicDailyRecommendation(sid, textMax(contentOrNull(r, "reason"), 1000))
    }.filter { it.songId in ids }
    MusicDailySongs("每日推荐", "根据你的音乐口味生成，每日更新", "网易云音乐", nowMillis(), songs, recommendations)
}.getOrElse {
    MusicDailySongs("每日推荐", "根据你的音乐口味生成，每日更新", "网易云音乐", nowMillis(), emptyList(), emptyList())
}

/** 歌曲百科：blocks -> memories/tagGroups/attributes/associationGroups/reviews/similarSongs/relatedPlaylists。 */
fun parseSongWiki(json: String): MusicSongWiki = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val data = root["data"]?.takeIf { it is JsonObject }
    val blocks = arrayOrEmpty(data, "blocks")
    val memories = mutableListOf<WikiMemory>()
    val tagGroups = mutableListOf<WikiTagGroup>()
    val attributes = mutableListOf<WikiAttribute>()
    val associationGroups = mutableListOf<WikiAssociationGroup>()
    val reviews = mutableListOf<WikiReview>()
    var contributionUrl: String? = null

    blocks.filter { contentOrNull(it, "code") == "SONG_PLAY_ABOUT_MUSIC_MEMORY" }
        .flatMap { blockResources(it) }
        .forEachIndexed { index, resource ->
            val ext = resource.jsonObject["resourceExt"] ?: resource.jsonObject["resourceExtInfo"]
            val type = (contentOrNull(resource, "resourceType") ?: "").uppercase()
            if (type == "FIRST_LISTEN") {
                val date = nullableText(contentOrNull(ext?.jsonObject?.get("musicFirstListenDto"), "date"))
                if (date != null) memories += WikiMemory("first-listen-" + index, "FirstListen", date, null, null, null)
            } else if (type == "TOTAL_PLAY") {
                val total = ext?.jsonObject?.get("musicTotalPlayDto") as? JsonObject
                if (total != null) {
                    val playCount = longOrNull(total, "playCount")
                    val duration = contentOrNull(total, "duration")?.toDoubleOrNull() ?: 0.0
                    memories += WikiMemory(
                        "total-play-" + index, "TotalPlay", null,
                        playCount, if (duration > 0) duration.toLong() else null,
                        nullableText(contentOrNull(total, "text")),
                    )
                }
            }
        }

    blocks.filter { contentOrNull(it, "code") in setOf("SONG_PLAY_ABOUT_SONG_BASIC", "SONG_PLAY_ABOUT_MUSIC_SONG_GRADE") }
        .forEachIndexed { blockIndex, block ->
            val blockCode = contentOrNull(block, "code").orEmpty()
            arrayOrEmpty(block, "creatives").forEachIndexed { index, creative ->
                val key = blockCode + "-" + blockIndex + "-" + index
                val ui = creative.jsonObject["uiElement"]
                val title = uiMain(ui)
                val resources = arrayOrEmpty(creative, "resources")
                val kind = (contentOrNull(creative, "creativeType") ?: "").lowercase()
                when {
                    kind == "songtag" || kind == "songbiztag" -> {
                        val values = uniqueText(resources.mapNotNull { uiMain(it.jsonObject["uiElement"]) } + uiTexts(ui))
                        if (values.isNotEmpty()) tagGroups += WikiTagGroup(key, title.orEmpty(), values)
                    }
                    kind == "songcomment" -> resources.forEachIndexed { i, r ->
                        val rui = r.jsonObject["uiElement"]
                        val body = uiDescriptions(rui).firstOrNull()
                        if (body != null) reviews += WikiReview(key + "-" + i, uiMain(rui).orEmpty(), body)
                    }
                    kind == "sheet" -> {
                        val value = uiButtons(ui).firstOrNull()
                            ?: if (resources.isNotEmpty()) resources.size.toString() else null
                        if (value != null) attributes += WikiAttribute(key, title.orEmpty(), value)
                    }
                    else -> {
                        val details = resources.mapIndexedNotNull { i, r ->
                            val rui = r.jsonObject["uiElement"]
                            val dTitle = uiMain(rui)
                            val subtitle = uniqueText(uiSubs(rui) + uiTexts(rui)).joinToString(" · ").ifEmpty { null }
                            val body = uiDescriptions(rui).joinToString("\n").ifEmpty { null }
                            if (dTitle != null || subtitle != null || body != null) {
                                WikiDetail(key + "-" + i, dTitle.orEmpty(), subtitle, body)
                            } else null
                        }
                        if (details.isNotEmpty()) {
                            associationGroups += WikiAssociationGroup(key, title.orEmpty(), uiButtons(ui).firstOrNull(), details)
                        } else {
                            val values = uniqueText(uiTexts(ui) + uiButtons(ui))
                            if (values.isNotEmpty()) attributes += WikiAttribute(key, title.orEmpty(), values.joinToString("、"))
                        }
                    }
                }
            }
            if (contributionUrl == null) {
                for (link in arrayOrEmpty(block.jsonObject["uiElement"], "textLinks")) {
                    val url = artwork(contentOrNull(link, "url"))
                    if (url != null && url.startsWith("https://")) {
                        contributionUrl = url
                        break
                    }
                }
            }
        }

    val similarSongs = blocks.filter { contentOrNull(it, "code") == "SONG_PLAY_ABOUT_SIMILAR_SONG" }
        .flatMap { blockResources(it) }
        .filter { (contentOrNull(it, "resourceType") ?: "").lowercase() == "song" }
        .mapNotNull { r ->
            val rid = contentOrNull(r, "resourceId")?.takeIf { WIRE_ID_RE.matches(it) } ?: return@mapNotNull null
            val rui = r.jsonObject["uiElement"]
            val title = uiMain(rui)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            WikiSimilarSong(rid, title, uiSubs(rui).joinToString(" / ").ifEmpty { null }, uiDescriptions(rui).firstOrNull(), uiImage(rui))
        }.distinctBy { it.id }

    val relatedPlaylists = blocks.filter { contentOrNull(it, "code") == "SONG_PLAY_ABOUT_RELATED_PLAYLIST" }
        .flatMap { blockResources(it) }
        .filter { (contentOrNull(it, "resourceType") ?: "").lowercase() == "playlist" }
        .mapNotNull { r ->
            val rid = contentOrNull(r, "resourceId")?.takeIf { WIRE_ID_RE.matches(it) } ?: return@mapNotNull null
            val rui = r.jsonObject["uiElement"]
            val title = uiMain(rui)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val ext = r.jsonObject["resourceExt"] ?: r.jsonObject["resourceExtInfo"]
            WikiRelatedPlaylist(rid, title, uiImage(rui), longOrNull(ext, "playCount"))
        }.distinctBy { it.id }

    MusicSongWiki(memories, tagGroups, attributes, associationGroups, reviews, similarSongs, relatedPlaylists, contributionUrl)
}.getOrElse { MusicSongWiki() }

private fun parseMessageContact(value: JsonElement?): MessageUser? {
    val v = value as? JsonObject ?: return null
    val idText = contentOrNull(v, "userId")?.takeIf { WIRE_ID_RE.matches(it) } ?: return null
    return MessageUser(
        id = idText,
        nickname = nullableText(contentOrNull(v, "nickname")) ?: "NetEase user",
        avatarUrl = artwork(contentOrNull(v, "avatarUrl")),
        signature = nullableText(contentOrNull(v, "signature")),
        remarkName = nullableText(contentOrNull(v, "remarkName")),
        avatarBadgeUrl = artwork(contentOrNull(v.jsonObject["avatarDetail"], "identityIconUrl")),
    )
}

private fun parseSharedResource(kind: String, value: JsonElement?): MessageResource? {
    val v = value as? JsonObject ?: return null
    val rid = contentOrNull(v, "id")?.takeIf { WIRE_ID_RE.matches(it) } ?: return null
    val album = v.jsonObject["al"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
        ?: v.jsonObject["album"]?.takeUnless { it is kotlinx.serialization.json.JsonNull }
    val artists = arrayOrEmpty(v, "ar").ifEmpty { arrayOrEmpty(v, "artists") }
        .mapNotNull { contentOrNull(it, "name") }.filter { it.isNotBlank() }.take(50)
    val subtitle = if (kind == "Playlist") {
        nullableText(contentOrNull(v.jsonObject["creator"], "nickname"))
    } else {
        artists.joinToString(" / ").ifEmpty { null } ?: nullableText(contentOrNull(v.jsonObject["artist"], "name"))
    }
    val cover = when (kind) {
        "Song" -> contentOrNull(album, "picUrl")
        "Playlist" -> contentOrNull(v, "coverImgUrl") ?: contentOrNull(v, "picUrl")
        else -> contentOrNull(v, "picUrl")
    }
    return MessageResource(kind, rid, nullableText(contentOrNull(v, "name")) ?: kind, subtitle, artwork(cover))
}

private fun parseMessagePayload(serialized: JsonElement?): MessagePayload {
    val wire: JsonObject = when {
        serialized == null || serialized is kotlinx.serialization.json.JsonNull -> null
        serialized is JsonObject -> serialized
        else -> runCatching {
            Json.parseToJsonElement(serialized.jsonPrimitive.contentOrNull.orEmpty()) as? JsonObject
        }.getOrNull()
    } ?: run {
        val raw = if (serialized is JsonPrimitive) serialized.contentOrNull.orEmpty() else serialized?.toString().orEmpty()
        return MessagePayload(textMax(raw, 20000), null)
    }
    var resource: MessageResource? = null
    for ((field, kind) in listOf("song" to "Song", "playlist" to "Playlist", "album" to "Album")) {
        val candidate = wire[field]
        if (candidate != null && candidate !is kotlinx.serialization.json.JsonNull) {
            resource = parseSharedResource(kind, candidate)
            break
        }
    }
    return MessagePayload(textMax(contentOrNull(wire, "msg"), 20000).trim(), resource)
}

private fun parseConversation(value: JsonElement): MessageConversation {
    val from = parseMessageContact(value.jsonObject["fromUser"])
    val to = parseMessageContact(value.jsonObject["toUser"])
    val users = listOf(from?.id ?: "0", to?.id ?: "0").sortedWith(compareBy<String>({ it.length }, { it }))
    val payload = parseMessagePayload(value.jsonObject["lastMsg"])
    return MessageConversation(
        id = users.joinToString("-"),
        fromUser = from,
        toUser = to,
        lastMessageTime = longOrNull(value, "lastMsgTime") ?: 0L,
        summary = payload.text.ifEmpty { payload.resource?.title.orEmpty() },
        unreadCount = (longOrNull(value, "newMsgCount") ?: 0L).toInt(),
        isOfficialGroup = (longOrNull(value, "aggregationType") ?: 0L) == 1L ||
            listOfNotNull(from, to).any { it.id == "8888" || it.nickname == "官方号消息" },
    )
}

private fun parseMessageRow(value: JsonElement): MessageRow {
    val time = longOrNull(value, "time") ?: 0L
    return MessageRow(
        id = nullableText(contentOrNull(value, "id")) ?: time.toString(),
        fromUser = parseMessageContact(value.jsonObject["fromUser"]),
        toUser = parseMessageContact(value.jsonObject["toUser"]),
        time = time,
        payload = parseMessagePayload(value.jsonObject["msg"]),
    )
}

/** 私信会话：body.msgs -> conversation() 族。 */
fun parsePrivateConversations(json: String): List<MessageConversation> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    arrayOrEmpty(root, "msgs").map { parseConversation(it) }
}.getOrElse { emptyList() }

/** 私信历史：body.msgs -> privateMessage() 族，按 time 升序。 */
fun parsePrivateMessages(json: String): List<MessageRow> = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    arrayOrEmpty(root, "msgs").map { parseMessageRow(it) }.sortedBy { it.time }
}.getOrElse { emptyList() }

/** 官方会话聚合：data.records 是 JSON 字符串；noticeAccount 覆盖昵称/头像。 */
fun parseOfficialConversations(json: String): MessageConversationsPage = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val data = root["data"] as? JsonObject ?: JsonObject(emptyMap())
    val records: List<JsonElement> = (runCatching {
        (Json.parseToJsonElement(contentOrNull(data, "records") ?: "[]") as? JsonArray)?.toList()
    }.getOrNull() ?: emptyList()).ifEmpty { arrayOrEmpty(data, "records") }
    val conversations = records.map { record ->
        val rawContact = arrayOrEmpty(record.jsonObject["userInfoVO"], "userInfoDetailList").firstOrNull()
        val last = record.jsonObject["lastMsg"]
        var contact = parseMessageContact(rawContact)
        val notice = last?.jsonObject?.get("noticeAccount") as? JsonObject
        val noticeFlag = when (val f = last?.jsonObject?.get("noticeAccountFlag")) {
            null, is kotlinx.serialization.json.JsonNull -> false
            is JsonPrimitive -> f.booleanOrNull ?: ((f.longOrNull ?: 0L) != 0L || f.contentOrNull.orEmpty() == "true")
            else -> true
        }
        if (noticeFlag && notice != null && contact != null) {
            contact = contact.copy(
                nickname = nullableText(contentOrNull(notice, "name")) ?: contact.nickname,
                avatarUrl = artwork(contentOrNull(notice, "avatarUrl")) ?: contact.avatarUrl,
                remarkName = null,
            )
        }
        MessageConversation(
            id = contact?.id ?: "0",
            fromUser = contact,
            toUser = null,
            lastMessageTime = longOrNull(last, "time") ?: 0L,
            summary = textMax(contentOrNull(last, "briefText"), 20000),
            unreadCount = (longOrNull(record.jsonObject["msgCountVO"], "unreadCount") ?: 0L).toInt(),
            isOfficialGroup = false,
        )
    }
    val more = (data["more"] as? JsonPrimitive)?.booleanOrNull == true
    val nextTime = records.lastOrNull()?.let { longOrNull(it.jsonObject["lastMsg"], "time") } ?: -1L
    MessageConversationsPage(conversations, more && records.isNotEmpty(), nextTime)
}.getOrElse { MessageConversationsPage(emptyList(), false, -1L) }

/** 联系人：body.follow -> contacts() 族，按 id 去重。 */
fun parseMessageContacts(json: String, offset: Int = 0, limit: Int = 100): MessageContactsPage = runCatching {
    val root = Json.parseToJsonElement(json).jsonObject
    val rows = arrayOrEmpty(root, "follow")
    val seen = mutableSetOf<String>()
    val contacts = rows.mapNotNull { parseMessageContact(it) }.filter { seen.add(it.id) }
    val moreFromServer = (root["more"] as? JsonPrimitive)?.booleanOrNull
    val hasMore = rows.isNotEmpty() && (moreFromServer ?: (rows.size >= limit))
    MessageContactsPage(contacts, hasMore, offset + rows.size)
}.getOrElse { MessageContactsPage(emptyList(), false, offset) }
