# Android 0.9.72 / 211 — exclusive top-tabs/sidebar and animation work reduction

This version restores the original exclusive top-tabs to sidebar switch while retaining one stable sidebar tree and the existing motion physics. Miuix/COUI top tabs hide when the sidebar is expanded. Root detail Back remains single-step; independent music navigation keeps its original Back handling. Observable sidebar insets are updated before body measurement and have zero-compact-width/resize tests.

The follow-up reduces redundant work only: ordinary wide morph parent measurement does not read an unused inset track; two live previews share a host-owned one-entry outline cache keyed by exact width, height, radius, density, font scale and layout direction. Each preview retains its private translated clipping path. Springs, retarget velocity, geometry, material, blur and alpha parameters are unchanged.

## Build

Use the included Gradle wrapper, JBR JAVA_HOME and Android SDK ANDROID_HOME (root and glasmio composite). compileSdk 37.2, minSdk 33, targetSdk 35, arm64-v8a. Supply the existing release key and keystore.properties locally; no keys or credentials are included. Verified flags: -Dorg.gradle.java.home=<JBR> -Dorg.gradle.jvmargs=-Xmx6g --max-workers=2.

Tasks: :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest :music:testDebugUnitTest :glasmio:glasmio-glass:testDebugUnitTest :glasmio:glasmio-ui:testDebugUnitTest :glasmio:glasmio-scaffold:testDebugUnitTest.

## Evidence and limits

Accepted local functional APK: 0.9.71/210 SHA256 29663b550fab3af5621ee56d879aa2dead56692a60a05806c0ae90fe9b645751. This release changes only version metadata and the corresponding-source notice and adds this guide relative to that accepted source. New-version signature, tests and isolated guest smoke appear in verification.json.

Accepted Mi11 recordings cover Glass dark/light, Miuix, COUI, ordinary/rapid clicks, detail Back, preference retention, rotation and interrupted rotation, cold launch and music sidebar/search separation. They are local accepted-baseline evidence, not recordings of this versioned rebuild. No real login, payment, BLE, submitted music query or audio playback test. No physical tablet/native ColorOS/other-chipset acceptance. Small sequential CPU samples are close and establish no quantitative smoothness, FPS, latency or CPU non-regression benefit; ambiguous atrace marker-derived quantiles are excluded from frame-timing acceptance. All original material and motion parameters are retained. Native ELF binaries are unchanged; no strict 16 KiB page-size support claim. LICENSE, NOTICE and THIRD_PARTY.md terms remain unchanged.
