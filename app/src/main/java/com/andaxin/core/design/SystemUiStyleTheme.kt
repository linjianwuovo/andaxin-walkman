package com.andaxin.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.andaxin.core.settings.AppearanceStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.LocalMusicHostDark
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme as couiDark
import io.github.suqi8.coui.kmp.theme.lightColorScheme as couiLight
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDark
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLight

val LocalAppearanceStyle = staticCompositionLocalOf { AppearanceStyle.Glass }

fun AppearanceStyle.displayName(): String = when (this) {
    AppearanceStyle.Auto -> "跟随系统"
    AppearanceStyle.Xiaomi -> "小米 Miuix"
    AppearanceStyle.COUI -> "ColorOS / realme"
    AppearanceStyle.Glass -> "液态玻璃"
}

fun AppearanceStyle.toMusicUiStyle(): MusicUiStyle = when (this) {
    AppearanceStyle.Auto -> error("Resolve Auto before providing music style")
    AppearanceStyle.Xiaomi -> MusicUiStyle.Miuix
    AppearanceStyle.COUI -> MusicUiStyle.COUI
    AppearanceStyle.Glass -> MusicUiStyle.Glass
}

@Composable
internal fun SystemUiStyleTheme(
    style: AppearanceStyle,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    require(style != AppearanceStyle.Auto)
    // Keep provider structure stable so changing style preserves navigation and page state.
    CompositionLocalProvider(
        LocalAppearanceStyle provides style,
        LocalMusicUiStyle provides style.toMusicUiStyle(),
        LocalMusicHostDark provides dark,
    ) {
        MiuixTheme(colors = if (dark) miuixDark() else miuixLight()) {
            COUITheme(colors = if (dark) couiDark() else couiLight()) {
                content()
            }
        }
    }
}
