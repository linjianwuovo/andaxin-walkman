package com.andaxin.debug

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.andaxin.core.design.*
import com.andaxin.core.settings.*
import com.andaxin.data.brief.ChoiceGroup
import com.andaxin.data.brief.Field
import com.andaxin.feature.brief.DateWheelDialog
import com.andaxin.feature.brief.RepairChoiceMenu
import com.andaxin.feature.brief.RepairTimeMenu
import com.ljyh.mei.debug.ControlAcceptanceFixtures

class ControlProbeApplication : Application()

private class ProbeLog {
    private val counts = linkedMapOf<String, Int>()
    private val tail = ArrayDeque<String>()
    fun hit(event: String) {
        counts[event] = (counts[event] ?: 0) + 1
        if (tail.size == 8) tail.removeFirst()
        tail.addLast(event)
    }
    fun snapshot() = "Callbacks: " + counts.values.sum() + "\n" +
        counts.entries.joinToString { it.key + "=" + it.value } +
        "\nOrder: " + tail.joinToString(" → ")
}

class ControlAcceptanceProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = when (intent.getStringExtra("style")?.lowercase()) {
            "miuix", "xiaomi" -> AppearanceStyle.Xiaomi
            "coui" -> AppearanceStyle.COUI
            "auto" -> AppearanceStyle.Auto
            else -> AppearanceStyle.Glass
        }
        val family = resolveAppearanceStyle(requested,
            if (requested == AppearanceStyle.Auto) AndroidRomDetector().snapshot() else null)
        val mode = DayNight.entries.firstOrNull {
            it.name.equals(intent.getStringExtra("dayNight"), ignoreCase = true)
        } ?: DayNight.System
        val caseId = intent.getStringExtra("case") ?: "app"
        setContent {
            val density = LocalDensity.current
            val scale = intent.getFloatExtra("fontScale", density.fontScale)
                .takeIf { it.isFinite() }?.coerceIn(0.85f, 2f) ?: density.fontScale
            val direction = if (intent.getBooleanExtra("rtl", false))
                LayoutDirection.Rtl else LocalLayoutDirection.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, scale),
                LocalLayoutDirection provides direction,
            ) {
                AndaXinTheme(dayNight = mode, style = family) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        val log = remember { ProbeLog() }
                        var snapshot by remember { mutableStateOf(log.snapshot()) }
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                            .safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                            Column(
                                Modifier.widthIn(max = if (intent.getBooleanExtra("narrow", false)) 280.dp else 640.dp)
                                    .fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Requested=" + requested + "; resolved=" + family + " / " + mode +
                                    " / " + caseId + "; systemDark=" + isSystemInDarkTheme())
                                Text("Synthetic local data. Read callbacks after binding and after activation.")
                                AppearanceButton(onClick = { snapshot = log.snapshot() }) { Text("Read callbacks") }
                                Text(snapshot)
                                if (caseId == "app" || caseId == "all") AppCases(log::hit)
                                if (caseId.startsWith("brief") || caseId == "all") BriefCases(caseId, log::hit)
                                if (caseId.startsWith("music") || caseId == "all")
                                    ControlAcceptanceFixtures(caseId, log::hit)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCases(event: (String) -> Unit) {
    var checked by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf("a") }
    var text by remember { mutableStateOf("") }
    AppearanceButton(onClick = { event("app.action") }, modifier = Modifier.fillMaxWidth(), selected = true) {
        Text("校园服务 · Equipment availability and accessibility information")
    }
    AppearanceButton(onClick = { event("app.disabled") }, enabled = false) { Text("Disabled action") }
    SecondaryActionButton(onClick = { event("app.secondary") }, destructive = true) { Text("Local action") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Switch", Modifier.weight(1f))
        SecondarySwitch(checked, { checked = it; event("app.switch") },
            Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
        SecondarySwitch(false, { event("app.disabledSwitch") }, enabled = false)
    }
    SecondaryTextField(text, { text = it; event("app.text") }, "中文 / Latin / emoji 输入",
        Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
    val items = listOf("a" to "同名", "b" to "同名", "c" to "长标题 Long title")
    AppearanceSegmentedControl(items, selected, { selected = it; event("app.segment.$it") },
        Modifier.fillMaxWidth()) { value, picked ->
        Text(items.first { it.first == value }.second + if (picked) " ✓" else "")
    }
}

@Composable
private fun BriefCases(caseId: String, event: (String) -> Unit) {
    var date by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    val count = when (caseId) { "brief-empty" -> 0; "brief-one" -> 1; else -> 24 }
    val options = remember(count) { List(count) { "东区 · 自习区设备与无障碍通道检查 " + (it + 1) } }
    val field = remember(options) {
        Field.Choice("probe.choice", "Local choice ($count)", options,
            if (options.isEmpty()) emptyList() else listOf(ChoiceGroup("东区", options)))
    }
    AppearanceButton(onClick = { open = true; event("date.open") }) { Text("Date: " + date.ifBlank { "unset" }) }
    if (open) DateWheelDialog("Local date", date.takeIf { it.isNotBlank() },
        onPick = { date = it; open = false; event("date.pick") },
        onDismiss = { open = false; event("date.dismiss") })
    RepairChoiceMenu(field, choice) { choice = it; event("choice.pick") }
    RepairTimeMenu(
        Field.TimeRange("probe.start", "probe.end", "Local time", listOf("08:00", "12:30", "18:00", "23:30")),
        start, end,
    ) { a, b -> start = a; end = b; event("time.apply") }
    Text("Date=$date; choice=$choice; time=$start – $end")
}
