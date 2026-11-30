package com.andaxin.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.andaxin.core.design.AndaXinTheme
import com.andaxin.core.settings.DayNight
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.SoftGlassTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.suqi8.coui.kmp.basic.BasicComponent as CouiRow
import io.github.suqi8.coui.kmp.basic.TextButton as CouiButton
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme as couiDark
import io.github.suqi8.coui.kmp.theme.lightColorScheme as couiLight
import io.github.suqi8.coui.kmp.window.WindowDialog as CouiDialog
import top.yukonga.miuix.kmp.basic.BasicComponent as MiuixRow
import top.yukonga.miuix.kmp.basic.TextButton as MiuixButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDark
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLight
import top.yukonga.miuix.kmp.window.WindowDialog as MiuixDialog

/** Debug-only library acceptance entry; shares no school session or product navigation. */
class UiDependencyProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UiDependencyProbe() }
    }
}

@Composable
private fun UiDependencyProbe() {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var dark by rememberSaveable { mutableStateOf(false) }
    var clicks by rememberSaveable { mutableIntStateOf(0) }
    var selectedRow by rememberSaveable { mutableIntStateOf(0) }
    var popup by rememberSaveable { mutableStateOf(false) }
    val names = listOf("Miuix", "COUI", "Glasmio", "SoftGlass")
    AndaXinTheme(dayNight = if (dark) DayNight.Dark else DayNight.Light) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("T1 UI 依赖共存验证", style = MaterialTheme.typography.titleLarge)
                Text("仅隔离调试入口；不代表业务页面已迁移")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    names.forEachIndexed { index, name ->
                        TextButton(onClick = { popup = false; mode = index }, contentPadding = PaddingValues(4.dp)) {
                            Text(if (mode == index) "[$name]" else name)
                        }
                    }
                }
                Button(onClick = { dark = !dark }) { Text("深色: ${if (dark) "开启" else "关闭"}") }
                Text("当前: ${names[mode]}；点击计数: $clicks；所选列表: $selectedRow")
                val increment = { clicks += 1 }
                val select: (Int) -> Unit = { selectedRow = it }
                val open = { popup = true }
                val close = { popup = false }
                when (mode) {
                    0 -> MiuixTheme(colors = if (dark) miuixDark() else miuixLight()) {
                        Column(Modifier.fillMaxWidth().background(MiuixTheme.colorScheme.background).padding(12.dp)) {
                            MiuixButton(text = "Miuix 实际按钮", onClick = increment)
                            (1..3).forEach { n ->
                                MiuixRow(title = "Miuix 列表 $n", summary = "点击记录选择", onClick = { select(n) })
                            }
                            MiuixButton(text = "Miuix 弹层", onClick = open)
                            MiuixDialog(show = popup, title = "Miuix 官方 beta04", onDismissRequest = close) {
                                MiuixButton(text = "关闭 Miuix 弹层", onClick = close)
                            }
                        }
                    }
                    1 -> COUITheme(colors = if (dark) couiDark() else couiLight()) {
                        Column(Modifier.fillMaxWidth().background(COUITheme.colorScheme.background).padding(12.dp)) {
                            CouiButton(text = "COUI 实际按钮", onClick = increment)
                            (1..3).forEach { n ->
                                CouiRow(title = "COUI 列表 $n", summary = "点击记录选择", onClick = { select(n) })
                            }
                            CouiButton(text = "COUI 弹层", onClick = open)
                            CouiDialog(show = popup, title = "COUI 2.1.0", onDismissRequest = close) {
                                CouiButton(text = "关闭 COUI 弹层", onClick = close)
                            }
                        }
                    }
                    2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlasmioButton(onClick = increment) { Text("Glasmio 实际按钮") }
                        GlasmioGroupedList {
                            (1..3).forEach { n ->
                                GlasmioListRow(title = "Glasmio 列表 $n", subtitle = "点击记录选择", onClick = { select(n) })
                            }
                        }
                        GlasmioButton(onClick = open) { Text("Glasmio 弹层") }
                        if (popup) {
                            GlasmioBottomSheet(onDismissRequest = close, title = "现有 Glasmio 源码路径", fitContent = true) {
                                GlasmioButton(onClick = close, modifier = Modifier.padding(16.dp)) { Text("关闭 Glasmio 弹层") }
                            }
                        }
                    }
                    3 -> SoftGlassTheme(isDark = dark, level = GlassMaterialLevel.SOFT) {
                        Text("SoftGlass 0.1.4 仅提供材质；本区交互控件使用 Material3")
                        SoftGlassPanel {
                            Button(onClick = increment) { Text("SoftGlass 材质内按钮") }
                            (1..3).forEach { n ->
                                ListItem(
                                    headlineContent = { Text("SoftGlass 材质内列表 $n") },
                                    modifier = Modifier.clickable { select(n) },
                                )
                            }
                            Button(onClick = open) { Text("SoftGlass 材质弹层") }
                        }
                        if (popup) {
                            Dialog(onDismissRequest = close) {
                                SoftGlassPanel {
                                    Text("SoftGlass 独立窗口材质", color = Color.White)
                                    Button(onClick = close) { Text("关闭 SoftGlass 弹层") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftGlassPanel(content: @Composable () -> Unit) {
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth().height(360.dp)) {
        Box(
            Modifier.fillMaxSize().layerBackdrop(backdrop).background(
                Brush.linearGradient(listOf(Color(0xFF1459AC), Color(0xFF9F64E4), Color(0xFF15A8AC))),
            ),
        ) {
            Column(Modifier.fillMaxSize()) {
                repeat(6) { band ->
                    Box(
                        Modifier.fillMaxWidth().height(60.dp).background(
                            if (band % 2 == 0) Color.White.copy(alpha = 0.5f) else Color.Transparent,
                        ),
                    )
                }
            }
        }
        // Recorded source and sampled panel are siblings; the panel never records itself.
        Column(
            Modifier.fillMaxSize().padding(12.dp).drawBackdrop(
                backdrop = backdrop,
                shape = { ContinuousRoundedRectangle(24.dp) },
                effects = { blur(12.dp.toPx()) },
            ).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}
