package com.ljyh.mei.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ljyh.mei.R
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.coui.CouiButton
import com.ljyh.mei.ui.style.MusicText
import com.ljyh.mei.constants.DownloadQuality
import io.github.neoruaa.glasmio.ui.GlasmioAlertButton
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import com.ljyh.mei.ui.coui.CouiAlertDialog as GlasmioAlertDialog
import com.ljyh.mei.ui.coui.CouiGroupedList as GlasmioGroupedList
import com.ljyh.mei.ui.coui.CouiListRow as GlasmioListRow

@Composable
fun DownloadConfirmDialog(
    currentQuality: DownloadQuality,
    downloadPath: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onGoToSettings: () -> Unit,
    onGoToDownloadManage: () -> Unit = {},
    visible: Boolean = true,
) {
    GlasmioAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(R.string.download_confirm_title),
    ) {
        GlasmioGroupedList {
            GlasmioListRow(
                title = stringResource(R.string.download_current_quality),
                subtitle = currentQuality.description,
                detail = currentQuality.label,
                showTopSeparator = false,
            )
            GlasmioListRow(
                title = stringResource(R.string.download_save_location),
                subtitle = downloadPath,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            DownloadConfirmAction(
                text = stringResource(R.string.download_change_settings),
                onClick = { if (visible) onGoToSettings() },
                modifier = Modifier.weight(1f),
                role = GlasmioAlertButtonRole.Cancel,
            )
            DownloadConfirmAction(
                text = stringResource(R.string.download_view_queue),
                onClick = { if (visible) onGoToDownloadManage() },
                modifier = Modifier.weight(1f),
                role = GlasmioAlertButtonRole.Cancel,
            )
        }
        DownloadConfirmAction(
            text = stringResource(R.string.download_start),
            onClick = { if (visible) onConfirm() },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun DownloadConfirmAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: GlasmioAlertButtonRole = GlasmioAlertButtonRole.Default,
) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioAlertButton(text = text, onClick = onClick, modifier = modifier, role = role)
    } else {
        CouiButton(
            onClick = onClick,
            modifier = modifier.height(48.dp),
            destructive = role == GlasmioAlertButtonRole.Destructive,
        ) {
            MusicText(text)
        }
    }
}
