@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.andaxin.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andaxin.core.net.HttpCall
import com.andaxin.core.net.NeteaseWireCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * 音乐社交（对齐安卓 MeloX 的消息族 / 每日推荐 / 歌曲百科）。
 * wire 请求统一走 controller.fetchReply + neteaseReplyText 解包；
 * 解析全在 commonMain 的 NeteaseApi，这里只画。
 */

private suspend fun socialWire(controller: MusicController, call: HttpCall, mode: String): String =
    neteaseReplyText(controller.fetchReply(call), mode)

private fun socialTime(ms: Long): String = if (ms <= 0L) "" else runCatching {
    val formatter = platform.Foundation.NSDateFormatter()
    formatter.setDateFormat("yyyy-MM-dd HH:mm")
    formatter.stringFromDate(platform.Foundation.NSDate(timeIntervalSinceReferenceDate = ms / 1000.0 - 978307200.0))
}.getOrDefault("")

private fun conversationPeer(c: MessageConversation): MessageUser? = c.fromUser ?: c.toUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailySongsSheet(controller: MusicController, onDetail: (MusicDetail) -> Unit, onClose: () -> Unit) {
    var data by remember { mutableStateOf<MusicDailySongs?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            data = parseDailySongs(socialWire(controller, neteaseDailySongsCall(controller.musicU), NeteaseWireCodec.MODE_WEAPI))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failed = true
        }
        loading = false
    }
    val daily = data
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(daily?.title?.ifEmpty { null } ?: "每日推荐", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("关闭") }
            }
            val meta = listOfNotNull(
                daily?.description?.takeIf { it.isNotEmpty() },
                daily?.creatorName?.takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading && daily == null) item { ProgressRow() }
                if (failed) item { EmptyHint("每日推荐加载失败，需要登录网易云后重试。") }
                daily?.songs?.forEach { song ->
                    val reason = daily.recommendations.firstOrNull { it.songId == song.id }?.reason.orEmpty()
                    item(key = song.id) {
                        Column {
                            SongRow(song, controller, showLike = true, onDetail = onDetail)
                            if (reason.isNotEmpty()) {
                                Text(reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp))
                            }
                        }
                    }
                }
                if (!loading && daily?.songs?.isEmpty() != false && !failed) item { EmptyHint("今天还没有生成每日推荐。") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessagesSheet(controller: MusicController, onClose: () -> Unit) {
    var tab by remember { mutableStateOf("私信") }
    var conversations by remember { mutableStateOf<List<MessageConversation>>(emptyList()) }
    var official by remember { mutableStateOf<MessageConversationsPage?>(null) }
    var contacts by remember { mutableStateOf<MessageContactsPage?>(null) }
    var contactsUserId by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var chatPeer by remember { mutableStateOf<MessageUser?>(null) }

    LaunchedEffect(tab, contactsUserId) {
        loading = true
        failed = false
        try {
            when (tab) {
                "私信" -> conversations = parsePrivateConversations(
                    socialWire(controller, neteasePrivateConversationsCall(musicU = controller.musicU), NeteaseWireCodec.MODE_WEAPI),
                )
                "官方" -> official = parseOfficialConversations(
                    socialWire(controller, neteaseOfficialConversationsCall(musicU = controller.musicU), NeteaseWireCodec.MODE_EAPI),
                )
                else -> {
                    val uid = contactsUserId.trim().toLongOrNull()
                    contacts = if (uid == null) null else parseMessageContacts(
                        socialWire(controller, neteaseMessageContactsCall(uid, musicU = controller.musicU), NeteaseWireCodec.MODE_WEAPI),
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failed = true
        }
        loading = false
    }

    chatPeer?.let { peer ->
        val uid = peer.id.toLongOrNull()
        if (uid != null) {
            ChatSheet(userId = uid, nickname = peer.remarkName ?: peer.nickname, controller = controller, onClose = { chatPeer = null })
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("消息", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("关闭") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("私信", "官方", "联系人").forEach { label ->
                    FilterChip(selected = tab == label, onClick = { tab = label }, label = { Text(label) })
                }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (loading) item { ProgressRow() }
                if (failed) item { EmptyHint("消息加载失败，需要登录网易云后重试。") }
                when (tab) {
                    "私信" -> items(conversations, key = { it.id }) { c ->
                        ConversationRow(c, onClick = { conversationPeer(c)?.let { chatPeer = it } })
                    }
                    "官方" -> {
                        val page = official
                        if (page != null) items(page.conversations, key = { it.id }) { c ->
                            ConversationRow(c, onClick = { conversationPeer(c)?.let { chatPeer = it } })
                        }
                    }
                    else -> {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = contactsUserId,
                                    onValueChange = { contactsUserId = it },
                                    singleLine = true,
                                    label = { Text("用户 ID（可从会话对方填入）") },
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { tab = "联系人" }) { Text("查询") }
                            }
                        }
                        val page = contacts
                        if (page != null) items(page.contacts, key = { it.id }) { u ->
                            ContactRow(u, onClick = { chatPeer = u })
                        }
                        if (!loading && contactsUserId.trim().isEmpty()) item { EmptyHint("填入用户 ID 查询其关注列表，点联系人进入聊天。") }
                    }
                }
                if (!loading && !failed) when (tab) {
                    "私信" -> if (conversations.isEmpty()) item { EmptyHint("还没有私信会话。") }
                    "官方" -> if (official?.conversations?.isEmpty() != false) item { EmptyHint("还没有官方消息。") }
                    else -> if (contacts != null && contacts?.contacts?.isEmpty() != false) item { EmptyHint("这个用户没有公开的关注。") }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(c: MessageConversation, onClick: () -> Unit) {
    val peer = conversationPeer(c)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(peer?.avatarUrl, Modifier.size(44.dp), CircleShape)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (peer?.remarkName ?: peer?.nickname ?: (if (c.isOfficialGroup) "官方号消息" else "网易云用户")),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (c.unreadCount > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text("未读 " + c.unreadCount, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(c.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(socialTime(c.lastMessageTime), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ContactRow(u: MessageUser, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(u.avatarUrl, Modifier.size(40.dp), CircleShape)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(u.remarkName ?: u.nickname, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!u.signature.isNullOrBlank()) Text(u.signature, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", style = MaterialTheme.typography.headlineSmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatSheet(userId: Long, nickname: String, controller: MusicController, onClose: () -> Unit) {
    var rows by remember { mutableStateOf<List<MessageRow>>(emptyList()) }
    var before by remember { mutableStateOf(-1L) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var sendText by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(userId, before, refresh) {
        loading = true
        failed = false
        try {
            val page = parsePrivateMessages(
                socialWire(controller, neteasePrivateMessagesCall(userId, before = before, musicU = controller.musicU), NeteaseWireCodec.MODE_WEAPI),
            )
            rows = if (before == -1L) page else (page + rows).distinctBy { it.id }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failed = true
        }
        loading = false
        loadedOnce = true
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("与 " + nickname + " 的私信", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("关闭") }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (loading && !loadedOnce) item { ProgressRow() }
                if (failed && rows.isEmpty()) item { EmptyHint("私信加载失败，稍后再试。") }
                items(rows, key = { it.id }) { row ->
                    val mine = row.fromUser?.id != null && row.fromUser?.id != userId.toString()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.widthIn(max = 280.dp),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                if (row.payload.text.isNotEmpty()) Text(row.payload.text, style = MaterialTheme.typography.bodyMedium)
                                row.payload.resource?.let { res ->
                                    Text(res.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    if (!res.subtitle.isNullOrBlank()) Text(res.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(res.kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(socialTime(row.time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (!loading && rows.isNotEmpty() && rows.size % 100 == 0) item {
                    TextButton(onClick = { before = rows.minOf { it.time } }) { Text("加载更早的消息") }
                }
                if (loadedOnce && !loading && rows.isEmpty() && !failed) item { EmptyHint("还没有聊天记录。") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = sendText,
                    onValueChange = { sendText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("发消息…") },
                    enabled = !sending,
                    maxLines = 4,
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        val target = userId
                        val message = sendText.trim()
                        if (message.isEmpty() || sending) return@TextButton
                        sending = true
                        sendError = false
                        scope.launch {
                            val ok = try {
                                neteaseSendOk(
                                    socialWire(
                                        controller,
                                        neteaseSendPrivateTextCall(listOf(target), message, controller.musicU),
                                        NeteaseWireCodec.MODE_EAPI,
                                    ),
                                )
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Throwable) {
                                false
                            }
                            sending = false
                            if (ok) {
                                sendText = ""
                                before = -1L
                                refresh++
                            } else {
                                sendError = true
                            }
                        }
                    },
                    enabled = !sending && sendText.trim().isNotEmpty(),
                ) { Text(if (sending) "发送中" else "发送") }
            }
            if (sendError) Text("发送失败，稍后再试。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WikiSheet(songId: Long, controller: MusicController, onDetail: (MusicDetail) -> Unit, onClose: () -> Unit) {
    var wiki by remember { mutableStateOf<MusicSongWiki?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(songId) {
        try {
            wiki = parseSongWiki(socialWire(controller, neteaseSongWikiCall(songId, controller.musicU), NeteaseWireCodec.MODE_EAPI))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            failed = true
        }
        loading = false
    }
    val w = wiki
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("歌曲百科", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("关闭") }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                if (loading && w == null) item { ProgressRow() }
                if (failed) item { EmptyHint("歌曲百科加载失败，稍后再试。") }
                if (w != null) {
                    if (w.memories.isNotEmpty()) {
                        item { SectionTitle("播放记忆") }
                        items(w.memories, key = { it.id }) { m ->
                            val line = listOfNotNull(
                                m.date,
                                m.playCount?.let { "播放 " + it + " 次" },
                                m.durationMinutes?.let { it.toString() + " 分钟" },
                                m.text,
                            ).joinToString(" · ")
                            Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (w.tagGroups.isNotEmpty()) {
                        item { SectionTitle("标签") }
                        items(w.tagGroups, key = { it.id }) { g ->
                            Column {
                                Text(g.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    g.values.forEach { v ->
                                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                            Text(v, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (w.attributes.isNotEmpty()) {
                        item { SectionTitle("歌曲信息") }
                        items(w.attributes, key = { it.id }) { a ->
                            Row {
                                Text(a.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
                                Text(a.value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (w.associationGroups.isNotEmpty()) {
                        item { SectionTitle("关联") }
                        items(w.associationGroups, key = { it.id }) { g ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(g.title + (g.countText?.let { "（" + it + "）" } ?: ""), style = MaterialTheme.typography.labelMedium)
                                g.details.forEach { d ->
                                    Text(
                                        listOfNotNull(d.title, d.subtitle, d.body).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    if (w.reviews.isNotEmpty()) {
                        item { SectionTitle("乐评") }
                        items(w.reviews, key = { it.id }) { r ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(r.attribution, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(r.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (w.similarSongs.isNotEmpty()) {
                        item { SectionTitle("相似歌曲") }
                        items(w.similarSongs, key = { it.id }) { s ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    val sid = s.id.toLongOrNull()
                                    if (sid != null) {
                                        controller.playFromUi(MusicSong(id = sid, name = s.title, artist = s.artist.orEmpty(), album = "", cover = s.artworkUrl.orEmpty(), duration = 0L))
                                        onClose()
                                    }
                                }.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArt(s.artworkUrl, Modifier.size(40.dp), RoundedCornerShape(10.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(s.artist, s.note).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("▶", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (w.relatedPlaylists.isNotEmpty()) {
                        item { SectionTitle("相关歌单") }
                        items(w.relatedPlaylists, key = { it.id }) { p ->
                            val pid = p.id.toLongOrNull()
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = pid != null) {
                                    if (pid != null) {
                                        onDetail(MusicDetail.Playlist(pid))
                                        onClose()
                                    }
                                }.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArt(p.artworkUrl, Modifier.size(40.dp), RoundedCornerShape(10.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (p.playCount != null) Text("播放 " + p.playCount, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("›", style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                    w.contributionUrl?.let { url ->
                        item {
                            Text("补充词条：" + url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (w.memories.isEmpty() && w.tagGroups.isEmpty() && w.attributes.isEmpty() && w.associationGroups.isEmpty() && w.reviews.isEmpty() && w.similarSongs.isEmpty() && w.relatedPlaylists.isEmpty() && !loading) {
                        item { EmptyHint("这首歌暂时没有百科内容。") }
                    }
                }
            }
        }
    }
}
