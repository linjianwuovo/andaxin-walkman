package com.andaxin

import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.AndaXinTheme
import com.andaxin.core.launcher.LauncherIcons
import com.andaxin.core.settings.Appearance
import com.andaxin.core.settings.BarMaterial
import com.andaxin.core.store.Session
import com.andaxin.shell.RootShell
import com.andaxin.shell.StartupCurtain
import dagger.hilt.android.AndroidEntryPoint
import io.github.neoruaa.glasmio.glass.render.configureGlassDynamicRange
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        /** 点通知要落到第几格（`Shelf` 的序号）。见 core/notify/MessageNotify。 */
        const val EXTRA_TAB = "andaxin.extra.TAB"
        const val EXTRA_LOCAL_SWEEP_DEMO = "andaxin.debug.LOCAL_SWEEP_DEMO"
        const val EXTRA_LOCAL_HOLIDAY_DEMO = "andaxin.debug.LOCAL_HOLIDAY_DEMO"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as AndaXinApp).graph
        askTab(graph, intent)
        setContent {
            var initial by remember { mutableStateOf<Appearance?>(null) }
            var initialSession by remember { mutableStateOf<Session?>(null) }
            var curtainVisible by rememberSaveable { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                val preferences = graph.store.snapshot()
                val loaded = runCatching { graph.appearance.fromPreferences(preferences) }.getOrDefault(Appearance())
                initialSession = runCatching { graph.session.fromPreferences(preferences) }.getOrDefault(Session())
                applyGlassDynamicRange(loaded)
                initial = loaded
            }
            val appearance by graph.appearance.state
                .catch { emit(initial ?: Appearance()) }
                .collectAsStateWithLifecycle(
                    initialValue = initial ?: Appearance(),
                )
            val appDark = when (appearance.dayNight) {
                com.andaxin.core.settings.DayNight.System -> isSystemInDarkTheme()
                com.andaxin.core.settings.DayNight.Light -> false
                com.andaxin.core.settings.DayNight.Dark -> true
            }
            LaunchedEffect(initial, glassHdrOutput(appearance)) {
                val startupAppearance = initial ?: return@LaunchedEffect
                if (glassHdrOutput(appearance) != glassHdrOutput(startupAppearance)) recreate()
            }
            LaunchedEffect(initial != null) {
                if (initial != null) {
                    // 系统启动页已经画了同一块底色；这里再多留一小拍，让遮罩收得完整。
                    delay(420)
                    curtainVisible = false
                }
            }
            val curtainAlpha by animateFloatAsState(
                targetValue = if (curtainVisible) 1f else 0f,
                animationSpec = tween(durationMillis = 320),
                label = "startupCurtain",
            )
            val launcher = remember { LauncherIcons.current(this@MainActivity) }
            val splashBackground = remember { Color(splashBackgroundColor()) }
            SideEffect {
                val onSplash = curtainVisible || curtainAlpha > 0f
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = if (onSplash) {
                        splashBackground.luminance() > 0.55f
                    } else {
                        !appDark
                    }
            }
            Box(Modifier.fillMaxSize()) {
                if (initial != null) {
                    AndaXinTheme(
                        dayNight = appearance.dayNight,
                        accentHex = appearance.accent,
                        style = appearance.style,
                    ) {
                        CompositionLocalProvider(LocalAppGraph provides graph) {
                            Box(Modifier.fillMaxSize()) {
                                RootShell(
                                    initialSession ?: Session(),
                                    localSweepDemo = BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_LOCAL_SWEEP_DEMO, false),
                                    localHolidayDemo = BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_LOCAL_HOLIDAY_DEMO, false),
                                )
                            }
                        }
                    }
                }
                if (initial == null || curtainVisible || curtainAlpha > 0f) {
                    StartupCurtain(
                        alpha = if (initial == null) 1f else curtainAlpha,
                        background = splashBackground,
                        ink = Color(launcher.ink),
                        bar = Color(launcher.bar),
                    )
                }
            }
        }
    }

    /**
     * 把"要不要 HDR 输出"落到窗口上。
     *
     * 实心那一档一层玻璃都不画（见 Appearance.spec()），请求 HDR 只是白占一条宽色域通道，
     * 所以这一档强制关掉 —— 和上游 `hdr && liquidGlass && !reduceTransparency` 同一条口径。
     */
    private fun applyGlassDynamicRange(appearance: Appearance) {
        configureGlassDynamicRange(window, hdrEnabled = glassHdrOutput(appearance))
    }

    private fun glassHdrOutput(appearance: Appearance): Boolean =
        appearance.hdr && appearance.material != BarMaterial.Solid

    /** 和当前桌面 alias 的系统启动页取同一块底色；解析不到才退回蓝底。 */
    private fun splashBackgroundColor(): Int {
        val value = TypedValue()
        return if (theme.resolveAttribute(android.R.attr.windowSplashScreenBackground, value, true)) {
            value.data
        } else {
            0xFF2563EB.toInt()
        }
    }

    /**
     * App 已经开着的时候点通知，系统走的是这一条（PendingIntent 带了 SINGLE_TOP），
     * 不会再走 onCreate —— 所以那句"落到哪一格"也得在这儿落一次，不然点通知只是把 App 捞回前台，
     * 还停在原来那一格上。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askTab((application as AndaXinApp).graph, intent)
    }

    private fun askTab(graph: com.andaxin.app.AppGraph, i: Intent?) {
        val tab = i?.getIntExtra(EXTRA_TAB, -1) ?: -1
        if (tab >= 0) graph.tabJump.value = tab
    }
}
