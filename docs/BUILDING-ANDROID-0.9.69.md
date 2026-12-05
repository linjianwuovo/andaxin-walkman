# Android 0.9.69 / 208 — Pad navigation and sidebar continuity

Based on public v0.9.68. Wide-layout tab taps jump directly to the requested page and ignore redundant settled selections. Automatic sidebar rendering keeps one committed presentation owner across host/secondary-page navigation, preserves the current inset during handoff, and hides an incoming expanded tab host from its first frame. Disposed tab hosts release cached preview references; recording and drawing reject released layers.

The functional Pad sources match the accepted local repair whose APK SHA-256 is 69118f9a4b11f1a55fdecd08911e5cfc092130a248b4a1205a5ff04d738f56b5. The release changes only version identifiers, the corresponding-source notice and this build guide. The original blue startup cover, fixed Glass bottom navigation/music, host UI-family preferences and qzxy day/night behavior remain in place.

## Build

Use the included Gradle wrapper and the existing JBR/Android SDK configuration (compileSdk 37.2, minSdk 33, targetSdk 35, arm64-v8a). Set JAVA_HOME and ANDROID_HOME. On Windows use gradlew.bat with -Dorg.gradle.java.home pointing to the local JBR. Override user-level heap settings when needed; the verified build uses a 6 GiB Gradle heap and two workers. Supply keystore.properties and the release key locally; neither belongs in the source archive.

Tasks: :glasmio:glasmio-scaffold:testDebugUnitTest :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest. The scaffold task is addressed through the glasmio composite build. APK/source hashes, signature, test results and the runtime-evidence boundary are recorded in verification.json.

## Verification boundary

The accepted Pad repair was exercised on an isolated Mi11 clone in its existing landscape/density320 wide configuration: Glass light/dark, rapid host-route interruption, Miuix/COUI/Glass top tabs and music navigation. The public version is rebuilt from the same functional sources with release metadata updates; verification.json distinguishes the earlier nine-scenario runtime evidence from the new-version build and smoke check. This is not physical-tablet or native-ColorOS acceptance.

Inherited native binaries do not satisfy strict 16 KiB ELF alignment; this release does not claim 16 KiB page-size support. Guest UI checks do not establish real login, payment, BLE or actual playback behavior. See LICENSE, NOTICE and THIRD_PARTY.md for the unchanged component-specific terms.
