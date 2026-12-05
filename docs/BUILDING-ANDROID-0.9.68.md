# Android 0.9.68 / 207 — fixed glass navigation and music

Based on public v0.9.67. The host bottom navigation always uses the existing Glasmio implementation. The music screen, player overlay, and host mini player retain the original Glass presentation regardless of the selected host UI family. Host Miuix/COUI/Glass pages, qzxy family selection, and independent day/night continue to follow their existing preferences. The initial full-screen #2563EB loading cover has no progress spinner.

## Build

JBR 25.0.3, Gradle 9.6.0, compileSdk 37.2, build-tools 36.0.0, minSdk 33, targetSdk 35, arm64-v8a. Set JAVA_HOME and ANDROID_HOME. Use gradlew.bat with -Dorg.gradle.java.home pointing to the local JBR. Override user-level org.gradle.jvmargs if its 2 GiB heap causes GC thrashing. Local keystore.properties must point to the external release key; do not include it or the key in source archives.

Tasks: :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest. Exact results, APK hash, signature, and isolated Mi11 acceptance evidence accompany verification.json.

## Limits

The inherited native binaries do not meet strict 16KB ELF alignment. This version does not claim 16KB support. Guest-mode UI checks do not prove real sign-in, payment, BLE or campus operations. No production app installation or real account operation is part of this verification.
