package com.andaxin.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.andaxin.core.settings.AppearanceStyle

@Composable
internal fun AppearanceCircularProgressIndicator(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> if (progress == null) {
            top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
                modifier = modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
            )
        } else {
            top.yukonga.miuix.kmp.basic.CircularProgressIndicator(progress = progress, modifier = modifier)
        }
        AppearanceStyle.COUI -> if (progress == null) {
            io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator(modifier = modifier)
        } else {
            io.github.suqi8.coui.kmp.basic.CircularProgressIndicator(modifier = modifier, progress = progress())
        }
        AppearanceStyle.Glass -> if (progress == null) {
            androidx.compose.material3.CircularProgressIndicator(modifier = modifier)
        } else {
            androidx.compose.material3.CircularProgressIndicator(progress = progress, modifier = modifier)
        }
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun AppearanceLinearProgressIndicator(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> if (progress == null) {
            top.yukonga.miuix.kmp.basic.LinearProgressIndicator(modifier = modifier)
        } else {
            top.yukonga.miuix.kmp.basic.LinearProgressIndicator(progress = progress, modifier = modifier)
        }
        AppearanceStyle.COUI -> io.github.suqi8.coui.kmp.basic.LinearProgressIndicator(
            modifier = modifier, progress = progress?.invoke(),
        )
        AppearanceStyle.Glass -> if (progress == null) {
            androidx.compose.material3.LinearProgressIndicator(modifier = modifier)
        } else {
            androidx.compose.material3.LinearProgressIndicator(progress = progress, modifier = modifier)
        }
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}
