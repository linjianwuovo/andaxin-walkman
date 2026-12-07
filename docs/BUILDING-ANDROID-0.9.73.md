# Android 0.9.73 / 212: exact-zero material draw work elision

The two pure output consumers in GlasmioSidebarMorphSurface skip inner drawContent only when the original clamped effective alpha is exactly zero. Nonzero/NaN paths, source exports, node/layout/layer structure, 64dp shadow outsets, optics, geometry, native springs, velocity, routes and separate music behavior remain unchanged. The rejected additional full-resolution offscreen capture is excluded.

## Build
Use the Gradle wrapper, JBR JAVA_HOME and Android SDK ANDROID_HOME. Supply the original release key and keystore.properties locally; no keys or credentials are included. Flags: -Dorg.gradle.java.home=<JBR> -Dorg.gradle.jvmargs=-Xmx6g --max-workers=2. SDK levels and native ABIs are defined by the accompanying source.
Tasks: :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest :music:testDebugUnitTest :glasmio:glasmio-glass:testDebugUnitTest :glasmio:glasmio-ui:testDebugUnitTest :glasmio:glasmio-scaffold:testDebugUnitTest.
Pixel regression: AndroidJUnitRunner, :glasmio:glasmio-ui:connectedDebugAndroidTest, class io.github.neoruaa.glasmio.ui.ZeroAlphaMorphRenderingTest on an isolated Android device. The library runner can be set via a local Gradle init script without altering release inputs.

## Evidence boundaries
Accepted candidate 0.9.72/211 APK SHA256 fecbcd6309bdcd42b00915429e8dd84e0b5727b832fc2266b02e6f77bf024a6b. Relative to that source, this rebuild updates version/notice and adds this guide. Detailed PadTest and Mi11 recordings are candidate evidence, not recordings of this versioned rebuild; this rebuild has a separate isolated guest smoke.
254 unit tests: 251 passed, 3 expected optional host-native skips. Two instrumented pixel tests passed: ten static cases maximum RGBA delta zero, settled 14-step live-source recovery at fixed 1/255 threshold. Native x86_64 pixel fixture differs from public ARM64 app translated on x86_64 AVD.
Candidate observation retained 47 exact-zero wrappers with no inner observed Record-function calls and 112 positive nonzero calls. Baseline trace lost 109883 early events; no paired total CPU/RT/GPU comparison. Four exploratory ABBA whole-page jank groups were approximately 40–41%; no FPS, smoothness, latency, noninferiority or universal hardware benefit established. This is bounded source work reduction, not a complete jank fix.
Physical device: Mi11 only. PadTest is an emulator, selected COUI is not native ColorOS. Settled pixels do not establish strict first-visible-frame timing. No real login, payment, BLE, submitted music query or audio playback test. Native binaries remain unchanged; no strict 16 KiB page-size support claim. Existing license and third-party terms remain unchanged.
