# Android 0.9.71 / 210 — continuous compact sidebar repair

This release keeps a single sidebar content tree across expansion and collapse. Six fixed-height rows and fixed icon lanes remain mounted; width and label visibility use the existing shared animation progress. The remembered scroll state, native UI-family buttons and titles, original springs, velocity, safe insets and detail Back behavior are retained. Legacy/default and music navigation paths keep their original behavior.

## Build

Use the included Gradle wrapper. Set JAVA_HOME to JBR and ANDROID_HOME to the Android SDK for both the root and glasmio composite build. compileSdk 37.2, minSdk 33, targetSdk 35, arm64-v8a. Supply keystore.properties and the existing release key locally; no credentials or signing keys are included. Verified invocation uses -Dorg.gradle.java.home=<JBR> -Dorg.gradle.jvmargs=-Xmx6g --max-workers=2.

Tasks: :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest :music:testDebugUnitTest :glasmio:glasmio-glass:testDebugUnitTest :glasmio:glasmio-ui:testDebugUnitTest :glasmio:glasmio-scaffold:testDebugUnitTest.

## Evidence and limits

The accepted functional baseline is the local 0.9.70/209 repair APK SHA-256 0457b456e50740cc6fb89c4003b8b7b61ba059d06ef50baf4fbf5fb0e708e938. Its three functional source files are unchanged in this public rebuild; only version metadata, the corresponding-source notice and this guide are added relative to that accepted baseline. Current-version build, signature, tests and guest smoke results appear in verification.json.

Mi11 recordings cover Glass dark/light, Miuix, COUI, ordinary and rapid reversed toggles, and original wide geometry. The existing spring and velocity parameters are preserved. Six-icon tracking is a geometric continuity check on resampled video, not an FPS or input-latency measurement. System and toolbar Back, expanded preference retention, six anchors, the independent More entry, cold-start insets and music-host separation have scoped evidence. The new public build has a separate isolated guest launch/navigation smoke check.

No physical-tablet/native-ColorOS/other-chipset acceptance; no real login, payment, BLE or actual playback acceptance. Existing glass CPU/RSS measurements are sequential single-device observations with confounding and establish no universal performance or FPS claim. Inherited native ELF binaries remain unchanged and do not meet strict 16 KiB alignment; no 16 KiB page-size support claim. Existing LICENSE, NOTICE and THIRD_PARTY.md terms remain unchanged.
