# Android0.9.65/204 — complete public campus release

## Scope

- Host baseline: public v0.9.64, commit bc4fe50776cff5d92e1a4507249e567996c05e90.
- Full qzxy module restored from the accepted0.9.63 private source ZIP, SHA25671a2824f2e0a7005ccb6b33c536ada841f62a568869f4d9a187798394429060c. All67 module files are copied unchanged; this is an in-process Android library, not an external app launcher or WebView substitute.
- Entry:更多 → 校园生活 → 趣智校园. Included routes:login,campus,scan,bath,wallet,bill,mine; original session/network/storage/payment/diagnostic code retained.
- Host supplies resolved Miuix/COUI/Glass style and separate System/Light/Dark mode. Back exits to AndaXin; inner navigation remains in the module.
- This working copy is the reviewed pre-release checkout. The published release keeps GitHub v0.9.64 untouched and adds a separate v0.9.65 tag, commit and release.

## Build

Toolchain retained from the accepted host: Java25.0.3 JBR at D:/androidstudio/jbr; Gradle9.6.0; compileSdk37.2; build-tools36.0.0; NDK27.1.12297006; CMake3.22.1; minSdk33; targetSdk35; arm64-v8a.
Set ANDROID_HOME to the installed Android SDK for the build process; included Glasmio builds also require SDK discovery and do not inherit only the host root local.properties. ANDROID_SDK_ROOT may use the same path. Keep an ignored root local.properties with a forward-slash sdk.dir. Use an ignored keystore.properties pointing to an external signing key; credentials and keys are not part of source delivery.
Invoke gradle/wrapper/gradle-wrapper.jar through org.gradle.wrapper.GradleWrapperMain with the actual JBR executable and -Dorg.gradle.java.home=D:/androidstudio/jbr; do not depend on a stale global Gradle Java setting.
Requested tasks: :app:verifyMaterialColorIsolation :music:verifyMaterialColorIsolation :qzxy:verifyMaterialColorIsolation :app:testStableDebugUnitTest :qzxy:testDebugUnitTest :app:assembleStableRelease.
Use --no-daemon --no-configuration-cache --max-workers=2 --console=plain, in-process Kotlin compilation and one unique build owner. Actual build/test outcomes belong in verification.json.

## Public release delivery

Deliver the signed APK, matching full source ZIP, SHA-256 and verification.json together. Include all tracked buildSrc transform/plugin sources, Gradle wrapper and included Glasmio build. Exclude credentials, signing material, local.properties, keystore.properties, accounts, caches and build outputs. Source is identified by the actual private commit and per-file verification.

## Evidence limits

Source inspection and successful compilation do not prove login, payment, BLE, real device control, animation, accessibility, actualColorOS behavior or16KB-page compatibility. Do not perform real account, SMS, school, payment, BLE or production-data operations as part of this restoration.
The upstream native binaries are retained. Audit the actual resultingAPK; do not reuse old native counts or claim full16KB support. All third-party terms and local-only campus notices remain in force.
