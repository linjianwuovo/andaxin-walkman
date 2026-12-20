package com.andaxin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.AndaXinTheme
import com.andaxin.core.settings.Appearance
import com.andaxin.core.settings.AppearanceStyle
import com.andaxin.core.settings.AndroidRomDetector
import com.andaxin.core.settings.BarMaterial
import com.andaxin.core.settings.RomSnapshot
import com.andaxin.core.settings.resolveAppearanceStyle
import com.andaxin.core.store.Session
import com.andaxin.shell.RootShell
import dagger.hilt.android.AndroidEntryPoint
import io.github.neoruaa.glasmio.glass.render.configureGlassDynamicRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    companion object {
        /** 点通知要落到第几格（`Shelf` 的序号）。见 core/notify/MessageNotify。 */
        const val EXTRA_TAB = "andaxin.extra.TAB"
        const val EXTRA_LOCAL_SWEEP_DEMO = "andaxin.debug.LOCAL_SWEEP_DEMO"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as AndaXinApp).graph
        askTab(graph, intent)
        setContent {
            var initial by remember { mutableStateOf<Appearance?>(null) }
            var initialRom by remember { mutableStateOf<RomSnapshot?>(null) }
            var initialSession by remember { mutableStateOf<Session?>(null) }
            LaunchedEffect(Unit) {
                val preferences = graph.store.snapshot()
                val loaded = runCatching { graph.appearance.fromPreferences(preferences) }.getOrDefault(Appearance())
                val session = runCatching { graph.session.fromPreferences(preferences) }.getOrDefault(Session())
                initialSession = session
                if (loaded.style == AppearanceStyle.Auto) {
                    val detector = AndroidRomDetector()
                    val build = detector.buildIdentifiers()
                    val buildStyle = resolveAppearanceStyle(AppearanceStyle.Auto, build)
                    val firstFrameAppearance = loaded.copy(style = buildStyle)
                    initialRom = build
                    applyGlassDynamicRange(firstFrameAppearance)
                    initial = firstFrameAppearance
                    withFrameNanos { }
                    val snapshot = if (buildStyle == AppearanceStyle.Xiaomi) build else {
                        withContext(Dispatchers.IO) { detector.snapshot(build) }
                    }
                    val detectedAppearance = loaded.copy(
                        style = resolveAppearanceStyle(AppearanceStyle.Auto, snapshot),
                    )
                    initialRom = snapshot
                    applyGlassDynamicRange(detectedAppearance)
                    initial = detectedAppearance
                    graph.appearance.save(detectedAppearance)
                } else {
                    applyGlassDynamicRange(loaded)
                    initial = loaded
                }
            }
            val appearanceFlow = remember(initial) {
                graph.appearance.state
                    .map { stored -> if (stored.style == AppearanceStyle.Auto) initial ?: stored else stored }
                    .catch { emit(initial ?: Appearance()) }
            }
            val appearance by appearanceFlow.collectAsStateWithLifecycle(
                initialValue = initial ?: Appearance(),
            )
            val rom = remember(initial) { initialRom }
            val appDark = when (appearance.dayNight) {
                com.andaxin.core.settings.DayNight.System -> isSystemInDarkTheme()
                com.andaxin.core.settings.DayNight.Light -> false
                com.andaxin.core.settings.DayNight.Dark -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !appDark
            }
            LaunchedEffect(initial, glassHdrOutput(appearance)) {
                val startupAppearance = initial ?: return@LaunchedEffect
                if (glassHdrOutput(appearance) != glassHdrOutput(startupAppearance)) recreate()
            }
            if (initial == null) {
                AndaXinTheme(
                    dayNight = appearance.dayNight,
                    accentHex = appearance.accent,
                    style = AppearanceStyle.Glass,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color(0xFF2563EB)),
                    )
                }
            } else {
                AndaXinTheme(
                    dayNight = appearance.dayNight,
                    accentHex = appearance.accent,
                    style = resolveAppearanceStyle(appearance.style, rom),
                ) {
                    CompositionLocalProvider(LocalAppGraph provides graph) {
                        Box(Modifier.fillMaxSize()) {
                         RootShell(
                             initialSession ?: Session(),
                             localSweepDemo = BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_LOCAL_SWEEP_DEMO, false),
                         )
                        }
                    }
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
