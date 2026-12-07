/*
 * Copyright 2026 Glasmio contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * Pixel/liveness fixture for the zero-effective-alpha consumption gate added to
 * GlasmioSidebarMorphSurface (glasmio-ui .../GlasmioSidebarMorphSurface.kt:74-99):
 *   material0 (navigation glass)  .drawWithContent { if ((1f - progress().coerceIn(0f,1f)) != 0f) drawContent() }
 *   material1 (sidebar material)  .drawWithContent { if (progress().coerceIn(0f,1f) != 0f) drawContent() }
 * Only an effective alpha of EXACTLY 0 skips drawing; every non-zero path (including NaN-free
 * finite progress) still calls drawContent(). This fixture never assumes a morph phase.
 *
 * Draw-only gate isolation: geometry (bounds/cornerRadius) is FIXED and the material progress is
 * supplied as a stable remember { { progress.floatValue } } lambda, so changing progress never
 * recomposes the surface -- the drawWithContent/graphicsLayer blocks re-read progress only in the
 * draw phase. This makes the 0 -> .001 / 1 -> .999 transitions true draw-only gate flips.
 *
 * It proves, at the pixel level:
 *  1. The gated production surface renders pixel-identical (<= 1/255 per channel) to a private
 *     verbatim copy of the pre-gate surface across progress {0, .001, .5, .999, 1} x light/dark.
 *  2. Across ONE shared sequence of progress + live-source changes run on BOTH trees (production
 *     pass, then an independent baseline pass), every step matches <= 1/255. The p=.5 recovery
 *     steps carry a STRONG visible signal (both materials at alpha .5), so a missing or stale
 *     resumed material would exceed 1/255 there. Independent positive controls verify the live
 *     source update is visible at p=.5, so the recovery parity is not vacuous.
 * Strict first-frame timing is NOT asserted (captureToImage settles first); recovery is verified
 * as visible-recovery-state + same-tree steady-state pixel-consistency, with the exact
 * first-draw-frame time marked pending. Captures are flushed to PNG one at a time (no full
 * bitmap list held) to bound memory.
 */
package io.github.neoruaa.glasmio.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kyant.shapes.RoundedRectangle
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassColors
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ZeroAlphaMorphRenderingTest {
    @get:Rule val compose = createComposeRule()

    /** One U8 step per channel; the parity bar is never loosened to make a path pass. */
    private val channelTolerance = 1f / 255f

    @Test
    fun zeroAlphaGateRendersIdenticalToBaselineAcrossProgressAndThemes() {
        val appearance = GlassAppearance(reduceTransparency = false)
        assertTrue("fixture requires usesBackdrop=true (non-opaque source sampling)", appearance.usesBackdrop)
        val accent = Color(0xFF0088FF)
        val useBaseline = mutableStateOf(false)
        val progress = mutableFloatStateOf(0f)
        val dark = mutableStateOf(false)
        val liveTranslate = mutableFloatStateOf(0f)
        val liveAlpha = mutableFloatStateOf(1f)
        compose.setContent {
            GlasmioTheme(isDark = dark.value, colors = defaultGlassColors(dark.value, accent), appearance = appearance) {
                val source = rememberLayerBackdrop()
                SourceScene(source, dark.value, liveTranslate, liveAlpha)
                val density = LocalDensity.current
                val geo = remember(density) { fixedMorphGeometry(density) }
                val progressFn = remember { { progress.floatValue } }
                MorphSurfaceUnderTest(useBaseline.value, source, geo, progressFn, Modifier.testTag("morph"))
            }
        }
        val sizes = mutableListOf<Pair<Int, Int>>()
        for (p in listOf(0f, 0.001f, 0.5f, 0.999f, 1f)) {
            for (d in listOf(false, true)) {
                compose.runOnIdle { progress.floatValue = p; dark.value = d }
                compose.waitForIdle()
                compose.runOnIdle { useBaseline.value = false }
                compose.waitForIdle()
                val production = compose.onNodeWithTag("morph").captureToImage()
                assertNotBlank("production p=$p dark=$d", production)
                compose.runOnIdle { useBaseline.value = true }
                compose.waitForIdle()
                val baseline = compose.onNodeWithTag("morph").captureToImage()
                assertNotBlank("baseline p=$p dark=$d", baseline)
                val delta = maxChannelDelta(production, baseline)
                Log.i("ZeroAlphaPixel", "p=$p dark=$d prodVsBase=$delta")
                assertMaxChannelDeltaAtMost("p=$p dark=$d production-vs-baseline", production, baseline, channelTolerance)
                sizes += Pair(production.width, production.height)
                val tag = "p" + p.toString().replace('.', '_') + "-dark" + d
                exportImage("zeroalpha-$tag-prod", production)
                exportImage("zeroalpha-$tag-base", baseline)
            }
        }
        assertStableSize("morph viewport size", sizes)
    }

    @Test
    fun zeroAlphaGateRecoversAndStaysLiveAcrossRapidSequence() {
        val appearance = GlassAppearance(reduceTransparency = false)
        assertTrue("fixture requires usesBackdrop=true (non-opaque source sampling)", appearance.usesBackdrop)
        val accent = Color(0xFF0088FF)
        val useBaseline = mutableStateOf(false)
        val progress = mutableFloatStateOf(0f)
        val liveTranslate = mutableFloatStateOf(0f)
        val liveAlpha = mutableFloatStateOf(1f)
        val sourceDrawCount = AtomicInteger(0)
        compose.setContent {
            GlasmioTheme(isDark = false, colors = defaultGlassColors(false, accent), appearance = appearance) {
                val onDraw: ContentDrawScope.() -> Unit = remember {
                    {
                        sourceDrawCount.incrementAndGet()
                        drawContent()
                    }
                }
                val source = rememberLayerBackdrop(onDraw = onDraw)
                SourceScene(source, false, liveTranslate, liveAlpha)
                val density = LocalDensity.current
                val geo = remember(density) { fixedMorphGeometry(density) }
                val progressFn = remember { { progress.floatValue } }
                MorphSurfaceUnderTest(useBaseline.value, source, geo, progressFn, Modifier.testTag("morph"))
            }
        }

        data class Step(val label: String, val progress: Float, val translate: Float, val alpha: Float)
        val sequence = listOf(
            Step("p=1", 1f, 0f, 1f),
            Step("p=0", 0f, 0f, 1f),
            Step("p=.001", 0.001f, 0f, 1f),
            Step("p=0b", 0f, 0f, 1f),
            Step("p=.6", 0.6f, 0f, 1f),
            Step("p=1b", 1f, 0f, 1f),
            Step("p=.999", 0.999f, 0f, 1f),
            Step("p=.5-old", 0.5f, 0f, 1f),
            Step("live@0", 0f, 72f, 0.4f),
            Step("resume@.001", 0.001f, 72f, 0.4f),
            Step("resume@.5", 0.5f, 72f, 0.4f),
            Step("live@1", 1f, 140f, 0.15f),
            Step("resume@.999", 0.999f, 140f, 0.15f),
            Step("resume@.5b", 0.5f, 140f, 0.15f),
        )

        fun runPass(passLabel: String, baselineFlag: Boolean): Map<String, File> {
            compose.runOnIdle {
                progress.floatValue = 0f
                liveTranslate.floatValue = 0f
                liveAlpha.floatValue = 1f
                useBaseline.value = baselineFlag
            }
            compose.waitForIdle()
            val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "zeroalpha-seq/" + passLabel).apply { mkdirs() }
            val files = linkedMapOf<String, File>()
            for (step in sequence) {
                compose.runOnIdle {
                    progress.floatValue = step.progress
                    liveTranslate.floatValue = step.translate
                    liveAlpha.floatValue = step.alpha
                }
                compose.waitForIdle()
                val image = compose.onNodeWithTag("morph").captureToImage()
                val file = File(dir, step.label + ".png")
                file.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
                files[step.label] = file
            }
            // Pure progress transitions are draw-only (stable progressFn): the source page must not
            // re-record. Checked INSIDE the pass so it exercises THIS tree (production first) with
            // the SAME source instance, and labelled per pass.
            compose.runOnIdle { progress.floatValue = 0f }
            compose.waitForIdle()
            compose.waitForIdle()
            val countBefore = sourceDrawCount.get()
            compose.runOnIdle { progress.floatValue = 1f }
            compose.waitForIdle()
            compose.runOnIdle { progress.floatValue = 0f }
            compose.waitForIdle()
            val countAfter = sourceDrawCount.get()
            assertEquals("[" + passLabel + "] source page must not re-record on pure progress toggle", countBefore, countAfter)
            return files
        }

        val production = runPass("production", baselineFlag = false)
        val baseline = runPass("baseline", baselineFlag = true)

        assertTrue("source page must be drawn at least once", sourceDrawCount.get() >= 1)

        // Per-step pixel parity: production (gated) == baseline (ungated) across the WHOLE sequence.
        // resume@.5 / resume@.5b carry a STRONG visible signal (both materials at alpha .5), so a
        // missing or stale resumed material would exceed 1/255 there. Each comparison decodes only
        // two PNGs at a time and recycles them.
        for (step in sequence) {
            assertPngParity("step " + step.label + " production-vs-baseline", production[step.label]!!, baseline[step.label]!!)
        }

        // Live-source effectiveness at the skip endpoints (labels, not indices): the surviving peer
        // keeps the source live while the other material is skipped.
        assertTrue(
            "source live at p=0 while material1 skipped",
            decodeDelta(production["p=0b"]!!, production["live@0"]!!) > channelTolerance,
        )
        assertTrue(
            "source live at p=1 while material0 skipped",
            decodeDelta(production["p=1b"]!!, production["live@1"]!!) > channelTolerance,
        )

        // Independent positive controls: at p=.5 (both materials visible) the old source and the
        // live-updated source must be VISIBLY different, proving the live update actually changed
        // the sampled source (so the resume@.5 recovery parity is not vacuous).
        assertTrue(
            "positive control: source changed by live@0 at p=.5",
            decodeDelta(production["p=.5-old"]!!, production["resume@.5"]!!) > channelTolerance,
        )
        assertTrue(
            "positive control: source changed by live@1 at p=.5",
            decodeDelta(production["p=.5-old"]!!, production["resume@.5b"]!!) > channelTolerance,
        )
    }

    /** Verbatim copy of the pre-gate surface, renamed; the parity reference under test. */
    @Composable
    private fun BaselineMorphSurface(
        backdrop: Backdrop,
        bounds: () -> Rect,
        cornerRadius: () -> Float,
        sidebarMaterialProgress: () -> Float,
        modifier: Modifier = Modifier,
        sidebarBackdrop: Backdrop = backdrop,
        tabsColors: GlassColors = LocalGlassColors.current,
        tabsAppearance: GlassAppearance = LocalGlassAppearance.current,
    ) {
        val density = LocalDensity.current
        val shadowOutsets = remember { LayerOutsets(64.dp, 64.dp, 64.dp, 64.dp) }
        val shape: () -> Shape = remember(density, cornerRadius) {
            {
                RoundedRectangle(with(density) { cornerRadius().coerceAtLeast(0f).toDp() })
            }
        }
        Layout(
            modifier = modifier.fillMaxSize(),
            content = {
                Box(Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    outsets = shadowOutsets
                }) {
                CompositionLocalProvider(LocalGlassColors provides tabsColors, LocalGlassAppearance provides tabsAppearance) {
                val materialContext = rememberGlassMaterialContext()
                val innerShadows = rememberNavigationInnerShadows(tabsAppearance.usesBackdrop, renderScale = .5f)
                Box(Modifier.matchParentSize().graphicsLayer {
                    alpha = 1f - sidebarMaterialProgress().coerceIn(0f, 1f)
                    outsets = shadowOutsets
                }.navigationGlassBackground(
                    backdrop = backdrop,
                    shape = shape,
                    containerColor = tabsColors.container,
                    navigationMaterial = tabsAppearance.usesBackdrop,
                    innerShadows = innerShadows,
                    isDark = tabsColors.isDark,
                    appearance = tabsAppearance,
                    materialContext = materialContext,
                    material = NavigationGlassMaterial.RegularLarge,
                    shadowMaterial = NavigationGlassMaterial.RegularSmall,
                ))
                }
                Box(Modifier.matchParentSize().graphicsLayer {
                    alpha = sidebarMaterialProgress().coerceIn(0f, 1f)
                    blendMode = BlendMode.Plus
                }.sidebarMaterialBackground(sidebarBackdrop, shape))
                }
            },
        ) { measurables, constraints ->
            val frame = bounds()
            val width = frame.width.coerceAtLeast(0f).roundToInt()
            val height = frame.height.coerceAtLeast(0f).roundToInt()
            val layer = measurables[0].measure(Constraints.fixed(width, height))
            val viewportWidth = if (constraints.hasBoundedWidth) constraints.maxWidth
                else constraints.constrainWidth(ceil(frame.right.coerceAtLeast(0f)).toInt())
            val viewportHeight = if (constraints.hasBoundedHeight) constraints.maxHeight
                else constraints.constrainHeight(ceil(frame.bottom.coerceAtLeast(0f)).toInt())
            layout(viewportWidth, viewportHeight) {
                val x = frame.left.roundToInt()
                val y = frame.top.roundToInt()
                layer.place(x, y)
            }
        }
    }

    /** Routes to the production (gated) surface or the private baseline by a single flag. */
    @Composable
    private fun MorphSurfaceUnderTest(
        baseline: Boolean,
        backdrop: Backdrop,
        geo: MorphGeometry,
        progressFn: () -> Float,
        modifier: Modifier = Modifier,
    ) {
        if (baseline) {
            BaselineMorphSurface(
                backdrop = backdrop,
                bounds = { geo.bounds },
                cornerRadius = { geo.cornerRadiusPx },
                sidebarMaterialProgress = progressFn,
                modifier = modifier,
                sidebarBackdrop = backdrop,
            )
        } else {
            GlasmioSidebarMorphSurface(
                backdrop = backdrop,
                bounds = { geo.bounds },
                cornerRadius = { geo.cornerRadiusPx },
                sidebarMaterialProgress = progressFn,
                modifier = modifier,
                sidebarBackdrop = backdrop,
            )
        }
    }

    @Composable
    private fun SourceScene(
        source: LayerBackdrop,
        dark: Boolean,
        liveTranslate: State<Float>,
        liveAlpha: State<Float>,
    ) {
        val top = if (dark) Color(0xFF101016) else Color(0xFFF2F4F8)
        val bottom = if (dark) Color(0xFF1E2230) else Color(0xFFD9E2F0)
        Box(Modifier.fillMaxSize().layerBackdrop(source, reuseContent = true).trackBackdropPosition(source)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(top, bottom)))
                drawRect(Color(0xFFE91E63), Offset(36.dp.toPx(), 36.dp.toPx()), Size(64.dp.toPx(), 48.dp.toPx()))
                drawRect(Color(0xFF00E5FF), Offset(120.dp.toPx(), 64.dp.toPx()), Size(96.dp.toPx(), 32.dp.toPx()))
                drawRect(Color(0xFFFFEB3B), Offset(48.dp.toPx(), 300.dp.toPx()), Size(56.dp.toPx(), 56.dp.toPx()))
                drawRect(Color(0xFF00C853), Offset(200.dp.toPx(), 220.dp.toPx()), Size(72.dp.toPx(), 72.dp.toPx()))
                clipRect(16.dp.toPx(), 160.dp.toPx(), 200.dp.toPx(), 280.dp.toPx()) {
                    translate(-32.dp.toPx(), -16.dp.toPx()) {
                        drawRect(Color(0xFF7C4DFF), Offset(48.dp.toPx(), 168.dp.toPx()), Size(90.dp.toPx(), 60.dp.toPx()))
                        drawCircle(Color(0xFFFF6D00), 28.dp.toPx(), Offset(96.dp.toPx(), 220.dp.toPx()))
                        drawRect(Color(0xFF00BCD4), Offset(32.dp.toPx(), 200.dp.toPx()), Size(140.dp.toPx(), 40.dp.toPx()))
                    }
                }
            }
            Box(Modifier.align(Alignment.TopStart).offset(x = 20.dp, y = 20.dp)
                .size(120.dp, 72.dp)
                .shadow(10.dp, RoundedCornerShape(14.dp))
                .background(if (dark) Color(0xFF3A3F4B) else Color.White, RoundedCornerShape(14.dp)))
            Box(Modifier.align(Alignment.TopStart).offset(x = 2.dp, y = 2.dp)
                .size(56.dp, 40.dp)
                .shadow(8.dp, RoundedCornerShape(10.dp))
                .background(if (dark) Color(0xFF44403C) else Color(0xFFFFF8F0), RoundedCornerShape(10.dp)))
            Box(Modifier.align(Alignment.TopStart).offset(x = 240.dp, y = 200.dp)
                .graphicsLayer {
                    translationX = liveTranslate.value
                    alpha = liveAlpha.value
                }
                .size(72.dp)
                .background(Color(0xFFFF5722), RoundedCornerShape(10.dp)))
        }
    }

    private data class MorphGeometry(
        val bounds: Rect,
        val cornerRadiusPx: Float,
    )

    /** Fixed frame: bounds/corner are constant; material progress is supplied separately. */
    private fun fixedMorphGeometry(density: Density): MorphGeometry = with(density) {
        MorphGeometry(
            Rect(80.dp.toPx(), 80.dp.toPx(), 340.dp.toPx(), 460.dp.toPx()),
            24.dp.toPx(),
        )
    }

    private fun exportImage(name: String, image: ImageBitmap) {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "zeroalpha-pixels").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Decodes two PNGs, asserts blank-check + <=1/255 parity, then recycles both. */
    private fun assertPngParity(label: String, referenceFile: File, actualFile: File) {
        val reference = BitmapFactory.decodeFile(referenceFile.absolutePath)!!.asImageBitmap()
        val actual = BitmapFactory.decodeFile(actualFile.absolutePath)!!.asImageBitmap()
        try {
            assertNotBlank(label, reference)
            assertMaxChannelDeltaAtMost(label, reference, actual, channelTolerance)
        } finally {
            reference.asAndroidBitmap().recycle()
            actual.asAndroidBitmap().recycle()
        }
    }

    /** Decodes two PNGs, returns max channel delta, then recycles both. */
    private fun decodeDelta(fileA: File, fileB: File): Float {
        val a = BitmapFactory.decodeFile(fileA.absolutePath)!!.asImageBitmap()
        val b = BitmapFactory.decodeFile(fileB.absolutePath)!!.asImageBitmap()
        try {
            return maxChannelDelta(a, b)
        } finally {
            a.asAndroidBitmap().recycle()
            b.asAndroidBitmap().recycle()
        }
    }

    private fun maxChannelDelta(reference: ImageBitmap, actual: ImageBitmap): Float {
        val expected = reference.toPixelMap()
        val observed = actual.toPixelMap()
        var maximum = 0f
        for (y in 0 until actual.height) for (x in 0 until actual.width) {
            val a = expected[x, y]
            val b = observed[x, y]
            val delta = maxOf(abs(a.red - b.red), abs(a.green - b.green),
                abs(a.blue - b.blue), abs(a.alpha - b.alpha))
            maximum = maxOf(maximum, delta)
        }
        return maximum
    }

    private fun assertMaxChannelDeltaAtMost(
        label: String,
        reference: ImageBitmap,
        actual: ImageBitmap,
        maxDelta: Float,
    ) {
        assertEquals("$label width", reference.width, actual.width)
        assertEquals("$label height", reference.height, actual.height)
        val maximum = maxChannelDelta(reference, actual)
        assertTrue("$label: max RGBA delta $maximum exceeds $maxDelta", maximum <= maxDelta)
    }

    private fun assertNotBlank(label: String, image: ImageBitmap) {
        val pixels = image.toPixelMap()
        val visible = (0 until image.height).any { y ->
            (0 until image.width).any { x ->
                val p = pixels[x, y]
                p.alpha > 0.01f || p.red > 0.01f || p.green > 0.01f || p.blue > 0.01f
            }
        }
        assertTrue("$label: captured image is blank", visible)
    }

    private fun assertStableSize(label: String, sizes: List<Pair<Int, Int>>) {
        assertTrue("$label: no captures recorded", sizes.isNotEmpty())
        val (width, height) = sizes.first()
        for ((w, h) in sizes) {
            assertEquals("$label width stable", width, w)
            assertEquals("$label height stable", height, h)
        }
    }
}
