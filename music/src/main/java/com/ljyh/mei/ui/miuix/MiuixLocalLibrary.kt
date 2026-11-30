/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.Card

internal data class MiuixLocalItem(val key: String, val title: String, val subtitle: String, val onOpen: () -> Unit)

@Composable
internal fun MiuixLocalLibrary(bottomPadding: Dp, songCount: Int, onBack: () -> Unit,
    onAll: () -> Unit, artists: List<MiuixLocalItem>, albums: List<MiuixLocalItem>, folders: List<MiuixLocalItem>) {
    MiuixPinnedListPage("本地音乐", bottomPadding = bottomPadding, onNavigateBack = onBack,
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item("all") { Card(insideMargin = PaddingValues(0.dp)) {
            MiuixListRow("全部歌曲", subtitle = "$songCount 首歌曲", systemName = "music.note", onClick = onAll)
        } }
        for ((label, entries) in listOf("艺术家" to artists, "专辑" to albums, "文件夹" to folders)) {
            if (entries.isNotEmpty()) {
                item("header:$label") { Text(label, fontSize = 22.sp) }
                items(entries, key = { "$label:${it.key}" }) { entry -> Card(insideMargin = PaddingValues(0.dp)) {
                    MiuixListRow(entry.title, subtitle = entry.subtitle, onClick = entry.onOpen,
                        systemName = if (label == "文件夹") "folder" else if (label == "艺术家") "person" else "square.stack")
                } }
            }
        }
    }
}
