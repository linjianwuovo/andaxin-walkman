/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import io.github.neoruaa.glasmio.ui.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TextButton

@Composable
internal fun <T> MiuixTabBar(items: List<GlasmioTabItem<T>>, selectedKey: T,
    onSelected: (T) -> Unit, onSearchClick: () -> Unit, searchKey: T,
    modifier: Modifier = Modifier, searchLabel: String = "Search",
    onSidebarToggle: (() -> Unit)? = null, sidebarToggleLabel: String = "Show Sidebar",
    backdrop: Backdrop = LocalGlassBackdrop.current, onSearchBoundsChanged: ((Rect) -> Unit)? = null,
) {
    if (!isMiuix) {
        com.ljyh.mei.ui.coui.CouiTabBar(items = items, selectedKey = selectedKey, onSelected = onSelected,
            modifier = modifier, searchKey = searchKey, searchLabel = searchLabel,
            onSearchClick = onSearchClick, onSidebarToggle = onSidebarToggle,
            sidebarToggleLabel = sidebarToggleLabel, backdrop = backdrop, onSearchBoundsChanged = onSearchBoundsChanged)
        return
    }
    Row(modifier.statusBarsPadding().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        onSidebarToggle?.let { IconButton(it) { SfIcon("sidebar.left", sidebarToggleLabel) } }
        items.forEach { item -> TextButton(if (item.key == selectedKey) "• ${item.label}" else item.label,
            { onSelected(item.key) }) }
        TextButton(searchLabel, onSearchClick, modifier = Modifier.onGloballyPositioned {
            onSearchBoundsChanged?.invoke(it.boundsInWindow())
        })
    }
}
