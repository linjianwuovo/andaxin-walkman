package com.andaxin.feature.modules

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.andaxin.R
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.data.capture.SchoolService
import com.andaxin.data.capture.OfficialApi
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.feature.web.encodeUrl
import com.andaxin.shell.LoadWhy
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.ServiceGrid
import com.andaxin.shell.ServiceTile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 校园服务清单：消费官方首页的 getNewAppServiceHome.do。
 *
 * 官方 ServiceItemJumpHelper 的 sfysfw 语义：
 *   7 = 先查 ims 实践平台登录态，sxxx=="1" 才打开；
 *   8 = 先用本机记住的登录口令换 UAA C ticket，把 ?ticket= 拼到服务 URL 后再打开；
 *   其他/未知 = 直接打开 sjdfwdz。
 *
 * 服务 URL 的会话怎么带，官方也没有在 URL 上拼 access_token（见 WebScreen 顶上的取证），
 * 所以这里只负责按官方跳转链走，页面内是否还要再登一次由服务自己决定。
 */
@Composable
fun CampusServicesScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    val ink = LocalInk.current
    var services by remember { mutableStateOf<List<SchoolService>?>(null) }
    var directory by remember { mutableStateOf<List<OfficialApi.ServiceHit>>(emptyList()) }
    var why by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        graph.home.services()
            .onSuccess {
                services = it
                why = null
            }
            .onFailure {
                services = emptyList()
                why = it.message ?: "服务清单没拉到"
            }
        directory = graph.official.officialServices().getOrDefault(emptyList())
    }

    LaunchedEffect(Unit) { reload() }

    fun openWeb(url: String) {
        if (url.isBlank()) {
            note = "这条服务没有给跳转地址"
            return
        }
        open("web/" + encodeUrl(url))
    }

    fun withTicket(url: String, ticket: String): String =
        if (url.contains('?')) url + "&ticket=" + ticket else url + "?ticket=" + ticket

    ScaffoldPage(
        title = "校园服务",
        onBack = onBack,
        onRefresh = { reload() },
    ) {
        val list = services
        if (list == null) {
            Text("正在拉取服务清单…", fontSize = Type.body, color = ink.muted)
        } else if (list.isEmpty()) {
            LoadWhy(why ?: "服务清单是空的", wide = true)
        } else {
            SectionTitle("全部服务")
            ServiceGrid(list) { service, tileModifier, horizontal ->
                ServiceTile(
                    title = service.name,
                    subtitle = when {
                        !service.online -> "当前离线"
                        service.jumpType == 7 -> "实践平台"
                        service.jumpType == 8 -> "免登录进入"
                        else -> "打开网页"
                    },
                    icon = R.drawable.ic_entry_more,
                    accentIcon = R.drawable.ic_entry_more_accent,
                    horizontal = horizontal,
                    modifier = tileModifier,
                    onClick = {
                        if (busyId != null) return@ServiceTile
                        if (service.targetUrl.isBlank()) {
                            note = "「" + service.name + "」没有可打开的地址"
                            return@ServiceTile
                        }
                        note = null
                        scope.launch {
                            busyId = service.id
                            try {
                                // 官方 onlineFlag=="1" 的服务先问 checkServiceVersion：data=="0" 时服务已下线，改跳服务指南。
                                if (service.online && service.id.isNotBlank()) {
                                    val version = graph.official.checkServiceVersion(service.id).getOrNull()
                                    if (version == "0") {
                                        openWeb("https://in.aiit.edu.cn/app-portal/#/serviceGuide?id=" + service.id)
                                        return@launch
                                    }
                                }
                                when (service.jumpType) {
                                    7 -> {
                                        val identity = graph.session.identity()
                                        if (identity == null) {
                                            note = "请先登录再打开这项服务"
                                        } else {
                                            graph.auth.getLoginStatus(identity)
                                                .onSuccess { status ->
                                                    if (status.active) {
                                                        openWeb(service.targetUrl)
                                                    } else {
                                                        note = status.message.ifBlank {
                                                            "实践平台返回未登录，请先登录一次"
                                                        }
                                                    }
                                                }
                                                .onFailure {
                                                    note = it.message ?: "查询实践平台登录状态失败"
                                                }
                                        }
                                    }
                                    8 -> {
                                        val identity = graph.session.identity()
                                        val blob = graph.session.passwordBlob()
                                        val password = blob?.let { graph.vault.open(it) }
                                        if (identity == null) {
                                            note = "请先登录再打开这项服务"
                                        } else if (password.isNullOrBlank()) {
                                            note = "这项服务要用本机记住的密码换票，请先在登录页勾选「记住密码」再登录。"
                                        } else {
                                            graph.auth.getWelcomeUaacTicket(identity, password)
                                                .onSuccess { ticket ->
                                                    openWeb(withTicket(service.targetUrl, ticket))
                                                }
                                                .onFailure {
                                                    note = it.message ?: "换取服务票据失败"
                                                }
                                        }
                                    }
                                    else -> openWeb(service.targetUrl)
                                }
                            } finally {
                                busyId = null
                            }
                        }
                    },
                )
            }
            val extra = directory.filter { d -> list.none { it.id == d.id || it.name == d.name } }
            if (extra.isNotEmpty()) {
                Spacer(Modifier.height(Gap.md))
                SectionTitle("官方服务目录")
                ServiceGrid(extra) { item, tileModifier, horizontal ->
                    ServiceTile(
                        title = item.name.ifBlank { "服务" },
                        subtitle = "打开网页",
                        icon = R.drawable.ic_entry_more,
                        accentIcon = R.drawable.ic_entry_more_accent,
                        horizontal = horizontal,
                        modifier = tileModifier,
                        onClick = { openWeb(item.target) },
                    )
                }
            }
            if (note != null) {
                Spacer(Modifier.height(Gap.md))
                Text(
                    text = note.orEmpty(),
                    fontSize = Type.meta,
                    lineHeight = Type.metaLine,
                    color = appearanceError(),
                )
            }
            if (busyId != null) {
                Spacer(Modifier.height(Gap.sm))
                Text("正在准备「" + (list.firstOrNull { it.id == busyId }?.name ?: "服务") + "」…", fontSize = Type.meta, color = ink.muted)
            }
        }
    }
}
