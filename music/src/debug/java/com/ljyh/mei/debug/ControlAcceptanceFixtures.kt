package com.ljyh.mei.debug

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.ljyh.mei.LocalMusicHostDark
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.coui.*
import com.ljyh.mei.ui.style.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioReorderableGroup

@Composable
fun ControlAcceptanceFixtures(caseId: String, onEvent: (String) -> Unit) {
    val all = caseId == "all" || caseId == "music"
    MusicContainerStyle {
    MusicMenuStyle {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Music family=" + LocalMusicUiStyle.current + "; hostDark=" + LocalMusicHostDark.current)
        if (all || caseId == "music-controls") Controls(onEvent)
        if (all || caseId == "music-input") Inputs(onEvent)
        if (all || caseId == "music-segments") Segments(onEvent)
        if (all || caseId == "music-overlays") Overlays(onEvent)
        if (all || caseId == "music-progress") Progress(onEvent)
        if (all || caseId == "music-states") States(onEvent)
        if (all || caseId == "music-reorder") Reorder(onEvent)
        if (all || caseId == "music-native-menus") NativeMenus(onEvent)
        if (all || caseId == "music-containers") Containers(onEvent)
        if (caseId == "music-editing") Editing(onEvent)
        if (caseId == "music-mini") MiniSurface(onEvent)
    }
    }
    }
}

@Composable
private fun Controls(event: (String) -> Unit) {
    var checked by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(0.5f) }
    CouiButton(onClick = { event("button") }, modifier = Modifier.fillMaxWidth()) {
        Text("夜航电台 · Live recording / extended edition with a plausible long title")
    }
    CouiButton(onClick = { event("disabled.button") }, enabled = false) { Text("Disabled") }
    CouiIconButton(onClick = { event("icon") }, onLongClick = { event("icon.long") },
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) { Text("＋") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Switch ")
        CouiSwitch(checked, { checked = it; event("switch") })
        CouiSwitch(false, { event("disabled.switch") }, enabled = false)
    }
    CouiSlider(value, { value = it; event("slider.change") }, Modifier.fillMaxWidth(),
        valueRange = 0f..1f, onValueChangeFinished = { event("slider.finish") })
    CouiSlider(0.5f, { event("disabled.slider") }, enabled = false)
    Text("Slider=$value")
}

@Composable
private fun Inputs(event: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var rich by remember { mutableStateOf(TextFieldValue("选择文字 / selection")) }
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var active by remember { mutableStateOf(false) }
    CouiTextField(text, { text = it; event("text.string") }, Modifier.fillMaxWidth(),
        placeholder = "中文、Latin、emoji", keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { event("text.ime") }))
    CouiTextField(rich, { rich = it; event("text.value") }, Modifier.fillMaxWidth(), placeholder = "TextFieldValue")
    CouiTextField("Disabled", { _: String -> event("disabled.text") }, enabled = false)
    CouiSearchBar(query, { query = it; event("search.query") }, active,
        { active = it; event("search.active") }, { active = false; event("search.close") },
        "Synthetic search", "Close synthetic search", onSearch = { event("search.submit") })
    Text("Selection=" + rich.selection + "; composing=" + rich.composition)
}

@Composable
private fun Segments(event: (String) -> Unit) {
    val items = listOf("a" to "同名", "b" to "同名", "c" to "夜航 Long title")
    var simple by remember { mutableStateOf("a") }
    var custom by remember { mutableStateOf<String?>(null) }
    val shared = remember { Animatable(0f) }
    CouiSegmentedControl(items, simple, { simple = it; event("segment.$it") },
        Modifier.fillMaxWidth(), height = 48.dp)
    val customControl: @Composable () -> Unit = {
        CouiSegmentedControl(items, custom, { custom = it; event("custom.$it") },
            Modifier.fillMaxWidth(), positionAnimation = shared, height = 72.dp, deferSelection = true,
            itemContent = { value, picked ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MusicText(items.first { it.first == value }.second)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SfIcon("music.note", null, modifier = Modifier.size(16.dp))
                        SfIcon("music.note", null, modifier = Modifier.size(16.dp), tint = Color.Magenta)
                    }
                    MusicText(value + if (picked) " ✓" else "")
                }
            })
    }
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) customControl()
    else MusicNativeCard(Modifier.fillMaxWidth()) { customControl() }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CouiButton(onClick = { custom = null; event("segment.clear") }) { Text("Null") }
        CouiButton(onClick = { custom = "missing"; event("segment.unmatched") }) { Text("Unmatched") }
    }
    CouiSegmentedControl(items, "a", { event("disabled.segment") }, enabled = false, height = 48.dp)
    Text("Values: $simple / $custom; supplied animation=" + shared.value)
}

private data class Pick(val id: String, val label: String)

@Composable
private fun Overlays(event: (String) -> Unit) {
    val items = remember {
        listOf(Pick("a", "同名"), Pick("b", "同名"), Pick("c", "夜航电台 · Long edition"))
    }
    var pick by remember { mutableStateOf(items.first()) }
    var count by remember { mutableStateOf(3) }
    var dialog by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var queue by remember { mutableStateOf(false) }
    var anchorEnabled by remember { mutableStateOf(true) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var popover by remember { mutableStateOf(false) }
    var colorOpen by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(Color(0x804C8DFF)) }
    var cascade by remember { mutableStateOf(false) }
    var cascadeBounds by remember { mutableStateOf<Rect?>(null) }
    CouiButton(onClick = {
        count = when (count) { 0 -> 1; 1 -> 3; else -> 0 }
        event("popup.count")
    }) { Text("Popup items: $count (cycle 0/1/3)") }
    MusicPopUpButton(pick, items.take(count), { pick = it; event("popup." + it.id) }, label = { it.label })
    MusicPopUpButton(pick, items, { event("disabled.popup") }, label = { it.label }, enabled = false)
    Text("Selected ID=" + pick.id + "; alpha=" + color.alpha)
    CouiButton(onClick = { colorOpen = true; event("color.open") }) { Text("Color / alpha") }
    MusicColorPicker(colorOpen, color, { color = it; event("color.pick") },
        { colorOpen = false; event("color.dismiss") }, title = "Local color: Grid / Spectrum / Sliders")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Prevent back/outside dismiss ")
        CouiSwitch(locked, { locked = it; event("dialog.policy") })
    }
    CouiButton(onClick = { dialog = true; event("dialog.open") }) { Text("Open actual dialog") }
    if (dialog) CouiAlertDialog(
        onDismissRequest = { dialog = false; event("dialog.dismiss") },
        title = "夜航电台 · Confirm a purely local synthetic choice",
        message = "No account, playback, request or persistent setting is involved.",
        properties = DialogProperties(!locked, !locked, false),
    ) {
        CouiButton(onClick = { event("dialog.commit"); dialog = false }) { Text("Commit local state") }
        CouiButton(onClick = { event("dialog.cancel"); dialog = false }) { Text("Cancel") }
        CouiButton(onClick = { event("disabled.dialog") }, enabled = false) { Text("Disabled") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Queue anchor enabled ")
        CouiSwitch(anchorEnabled, { anchorEnabled = it; event("queue.enabled") })
    }
    CouiButton(onClick = { queue = !queue; event("queue.externalToggle.$queue") }) { Text("Toggle / interrupt queue") }
    CouiQueueMenu(
        expanded = queue, onExpandedChange = { queue = it; event("queue.expanded.$it") },
        itemCount = 3, keepAnchorVisible = true, forceBelowAnchor = true, alignToAnchorStart = true,
        expandFromAnchor = Alignment.Start, externalAnchorBounds = bounds, anchorEnabled = anchorEnabled,
        onClosed = { event("queue.closed") },
        anchor = { toggle ->
            CouiButton(onClick = { event("queue.trigger"); toggle() }, enabled = anchorEnabled,
                modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }) {
                Text("Actual queue menu")
            }
        },
    ) { backdrop, close ->
        CouiQueueMenuItem("同名 · A", { event("queue.a"); close() }, backdrop = backdrop)
        CouiQueueMenuItem("同名 · B", { event("queue.b"); close() }, backdrop = backdrop)
        CouiQueueMenuItem("Disabled", { event("disabled.queue") }, enabled = false, backdrop = backdrop)
    }
    CouiQueuePopover(popover, { popover = false; event("popover.dismiss") }, adaptToSheet = true,
        title = "Local popover", anchor = {
            CouiButton(onClick = { popover = true; event("popover.open") }) { Text("Popover / narrow adaptation") }
        }) {
        CouiButton(onClick = { event("popover.commit"); popover = false }) { Text("Close locally") }
    }
    CouiButton(onClick = { cascade = true; event("cascade.open") },
        modifier = Modifier.onGloballyPositioned { cascadeBounds = it.boundsInWindow() }) { Text("Nested / custom-icon menu") }
    if (cascade) CouiCascadingMenu(
        anchorBounds = cascadeBounds,
        items = listOf(
            GlasmioCascadingMenuItem("Albums", children = listOf(
                GlasmioCascadingMenuItem("Live recordings", children = listOf(
                    GlasmioCascadingMenuItem("夜航 · Local recording", onClick = { event("cascade.leaf") }),
                    GlasmioCascadingMenuItem("Disabled", enabled = false, onClick = { event("disabled.cascade") }),
                )),
            )),
            GlasmioCascadingMenuItem("Local destructive icon", destructive = true,
                icon = { SfIcon("trash", null) }, onClick = { event("cascade.destructive") }),
            GlasmioCascadingMenuItem("Explicit magenta icon", icon = { SfIcon("music.note", null, tint = Color.Magenta) },
                onClick = { event("cascade.explicitTint") }),
        ),
        title = "Synthetic nested menu", expandedDescription = "Expanded", collapsedDescription = "Collapsed",
        onDismiss = { cascade = false; event("cascade.dismiss") },
    )
}

@Composable
private fun Progress(event: (String) -> Unit) {
    var value by remember { mutableStateOf(0.5f) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0f, 0.5f, 1f).forEach { v ->
            CouiButton(onClick = { value = v; event("progress.$v") }) { Text(v.toString()) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        MusicCircularProgressIndicator(Modifier.size(28.dp))
        MusicCircularProgressIndicator(progress = { value }, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
        Box(Modifier.background(Color(0xFF202020)).padding(8.dp)) {
            MusicCircularProgressIndicator(progress = { value }, modifier = Modifier.size(28.dp),
                color = Color.White, strokeWidth = 1.5.dp)
        }
    }
    MusicLinearProgressIndicator(Modifier.fillMaxWidth())
    MusicLinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.outlineVariant,
        drawStopIndicator = {})
    Text("Bounded synthetic progress=$value")
}

@Composable
private fun States(event: (String) -> Unit) {
    var count by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf("empty") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0, 1, 24).forEach { n ->
            CouiButton(onClick = { count = n; event("items.$n") }) { Text(n.toString()) }
        }
    }
    CouiButton(onClick = { state = "loading"; event("local.loading") }) { Text("Local loading") }
    CouiButton(onClick = { state = "error"; event("local.error") }) { Text("Local error") }
    Text("State=$state; records=$count; artwork intentionally unavailable")
    if (state == "loading") MusicLinearProgressIndicator(Modifier.fillMaxWidth())
    if (state == "error") CouiButton(onClick = { state = "empty"; event("local.retry") }) { Text("Retry locally") }
    if (count == 0) Text("No synthetic records") else CouiGroupedList(Modifier.fillMaxWidth()) {
        repeat(count) { n ->
            key(n) {
                CouiListRow("夜航 · Local recording " + (n + 1), subtitle = "No artwork URI / no media access",
                    detail = if (n == 0) "00:00" else "03:42", onClick = { event("local.row.$n") })
            }
        }
    }
}

@Composable
private fun Reorder(event: (String) -> Unit) {
    val ids = listOf("source-a", "source-b", "source-c", "source-d")
    var order by remember { mutableStateOf(ids) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0, 1, 4).forEach { count ->
            CouiButton(onClick = { order = ids.take(count); event("reorder.items.$count") }) {
                Text("$count sources")
            }
        }
    }
    Text("Synthetic source order=" + order.joinToString(","))
    MusicReorderStyle {
        GlasmioReorderableGroup(
            items = order,
            onReorder = { order = it; event("reorder.commit." + it.joinToString(",")) },
            dragHandleContentDescription = "Move synthetic source",
            moveUpLabel = "Move source up",
            moveDownLabel = "Move source down",
        ) { id ->
            Text(if (id == "source-a" || id == "source-b") "同名 / distinct source IDs" else
                "夜航 · plausible extended source label " + id, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun NativeMenus(event: (String) -> Unit) {
    var full by remember { mutableStateOf(false) }
    var fixed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(false) }
    var anchorEnabled by remember { mutableStateOf(true) }
    var viewport by remember { mutableStateOf<Rect?>(null) }
    var backgroundAlpha by remember { mutableStateOf(1f) }
    MusicMenuStyle {
        Text("Actual retained menus: full viewport / 208dp / message actions")
        CouiSwitch(anchorEnabled, { anchorEnabled = it; event("raw.anchor.$it") })
        CouiSlider(backgroundAlpha, { backgroundAlpha = it; event("raw.backing.alpha") },
            valueRange = 0f..1f, onValueChangeFinished = { event("raw.backing.alpha.finish") })
        Box(Modifier.fillMaxWidth().height(260.dp).onGloballyPositioned { viewport = it.boundsInWindow() }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                io.github.neoruaa.glasmio.ui.GlasmioMenu(
                    expanded = full, onExpandedChange = { full = it; event("raw.full.expanded.$it") },
                    itemCount = 3, fullScreen = true, centerHorizontally = true,
                    viewportBounds = viewport, expandFromAnchor = Alignment.CenterHorizontally,
                    anchorEnabled = anchorEnabled, backgroundAlpha = backgroundAlpha,
                    onClosed = { event("raw.full.closed") },
                    anchor = { open -> CouiButton(onClick = { event("raw.full.open"); open() },
                        enabled = anchorEnabled) { Text("Full-screen centered / hold and scrub") } },
                ) { backdrop, close ->
                    io.github.neoruaa.glasmio.ui.GlasmioMenuItem("同名 / source-a", {
                        event("raw.full.a"); close()
                    }, backdrop = backdrop, icon = { SfIcon("music.note", null) })
                    io.github.neoruaa.glasmio.ui.GlasmioMenuItem("Disabled", {
                        event("disabled.raw.full")
                    }, enabled = false, backdrop = backdrop, icon = null)
                    io.github.neoruaa.glasmio.ui.GlasmioMenuItem("Local destructive", {
                        event("raw.full.destructive"); close()
                    }, destructive = true, backdrop = backdrop, icon = { SfIcon("trash", null) },
                        trailing = { SfIcon("music.note", null, tint = Color.Magenta) })
                }
                io.github.neoruaa.glasmio.ui.GlasmioMenu(
                    expanded = fixed, onExpandedChange = { fixed = it; event("raw.fixed.expanded.$it") },
                    itemCount = 2, heightOverride = 208.dp, keepAnchorVisible = false,
                    backgroundAlpha = backgroundAlpha, onClosed = { event("raw.fixed.closed") },
                    anchor = { open -> CouiButton(onClick = { event("raw.fixed.open"); open() }) {
                        Text("Exact 208dp / keepAnchorVisible=false")
                    } },
                ) { backdrop, close ->
                    io.github.neoruaa.glasmio.ui.GlasmioMenuItem("同名 / source-b", {
                        event("raw.fixed.b"); close()
                    }, backdrop = backdrop, icon = null)
                    io.github.neoruaa.glasmio.ui.GlasmioMenuItem("Done locally", {
                        event("raw.fixed.commit"); close()
                    }, backdrop = backdrop, icon = null)
                }
                io.github.neoruaa.glasmio.ui.GlasmioMessageContextMenu(
                    outgoing = true, expanded = message,
                    onExpandedChange = { message = it; event("raw.message.expanded.$it") },
                    actions = listOf(
                        GlasmioCascadingMenuItem("Copy synthetic label", onClick = { event("raw.message.copy") }),
                        GlasmioCascadingMenuItem("Disabled", enabled = false, onClick = { event("disabled.raw.message") }),
                        GlasmioCascadingMenuItem("Local delete", destructive = true, onClick = { event("raw.message.delete") }),
                    ),
                    anchor = { open -> CouiButton(onClick = { event("raw.message.open"); open() }) {
                        Text("Synthetic bubble / retained close then action")
                    } },
                )
            }
        }
    }
}

@Composable
private fun Containers(event: (String) -> Unit) {
    val captured = io.github.neoruaa.glasmio.core.LocalGlassColors.current
    io.github.neoruaa.glasmio.ui.GlasmioCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SfIcon("trash", null, tint = captured.destructive)
            Text("Static card / captured native content", color = captured.content)
        }
    }
    io.github.neoruaa.glasmio.ui.GlasmioCard(Modifier.fillMaxWidth(), onClick = { event("container.card") }) {
        Text("Clickable card", Modifier.padding(16.dp), color = captured.content)
    }
    io.github.neoruaa.glasmio.ui.GlasmioGroupedList {
        io.github.neoruaa.glasmio.ui.GlasmioCard(Modifier.fillMaxWidth()) {
            Text("Merged static row", Modifier.padding(16.dp))
        }
        io.github.neoruaa.glasmio.ui.GlasmioListRow("Grouped action", onClick = { event("container.row") })
    }
    io.github.neoruaa.glasmio.ui.GlasmioGroupedList(framed = false) {
        Text("Unframed group", Modifier.padding(16.dp))
    }
}

@Composable
private fun Editing(event: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("夜航电台 Long selection / 同名内容 😀")) }
    io.github.neoruaa.glasmio.ui.GlasmioTextSelectionHost(
        labels = io.github.neoruaa.glasmio.ui.GlasmioTextSelectionLabels(
            cut = "剪切", copy = "复制", paste = "粘贴", selectAll = "全选", more = "更多",
            expanded = "展开", collapsed = "收起",
        ),
        modifier = Modifier.fillMaxWidth().height(320.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CouiTextField(value, { value = it; event("editing.value") },
                Modifier.fillMaxWidth(), placeholder = "仅本地合成文本 / long press selection")
            io.github.neoruaa.glasmio.ui.GlasmioTooltip("本地合成提示 · 跟随所选样式", anchor = {
                CouiButton(onClick = { event("tooltip.anchor") }) { Text("长按显示提示") }
            })
            Text("Selection=" + value.selection)
        }
    }
}

@Composable
private fun MiniSurface(event: (String) -> Unit) {
    val progress = remember { mutableStateOf(0f) }
    var cancelPress by remember { mutableStateOf(false) }
    Text("Actual mini surface; synthetic metadata and local counters only")
    CouiSwitch(cancelPress, { cancelPress = it; event("mini.cancelPress") })
    CouiSlider(progress.value, { progress.value = it }, Modifier.fillMaxWidth(),
        valueRange = 0f..1f, onValueChangeFinished = { event("mini.morph.finish") })
    com.ljyh.mei.ui.component.player.MiniPlayerPresentationSurface(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        backdrop = io.github.neoruaa.glasmio.glass.LocalBlurBackdrop.current,
        shape = com.kyant.shapes.Capsule(),
        style = io.github.neoruaa.glasmio.glass.GlassSurfaceStyle.Navigation,
        cancelPressFeedback = cancelPress,
        morphProgress = progress,
        morphVerticalTravel = 8.dp,
        onClick = { event("mini.surface") },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                MusicText("夜航 · Synthetic Local Recording", maxLines = 1)
                MusicText("00:00 / local metadata only", maxLines = 1)
            }
            CouiIconButton(onClick = { event("mini.play.local") }, modifier = Modifier.size(40.dp)) {
                SfIcon("play.fill", "Local play counter; no playback")
            }
        }
    }
}
