/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.ljyh.mei.ui.component.item.TrackMenuTrigger
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton

@Composable
internal fun MiuixLibraryRow(title: String, subtitle: String, artwork: String, detail: String? = null,
    onOpen: () -> Unit, menuAnchor: GlasmioMenuAnchorState? = null, onMore: ((Rect) -> Unit)? = null) {
    Card(modifier = Modifier.padding(vertical = 4.dp), insideMargin = PaddingValues(0.dp)) {
        MiuixListRow(title, subtitle = subtitle, detail = detail,
            leading = { AsyncImage(artwork, null, Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) },
            onClick = onOpen, trailing = onMore?.let { more -> { TrackMenuTrigger(menuAnchor, more) { anchor, open ->
                IconButton(open, modifier = anchor) { SfIcon("ellipsis", "更多") }
            } } })
    }
}
