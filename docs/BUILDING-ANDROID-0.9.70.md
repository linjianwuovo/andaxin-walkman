# Android 0.9.70 / 209 — navigation and glass workload reductions

Includes the completed compact navigation rail and one-step detail return repairs, removal of the host top-tab More action, and bounded five-page retention only in wide layout. Original UI-family choices, glass appearance and native gesture physics remain in place.

Glass work: target-size thumbnail decoding and dimension-aware caching; reuse of wave paths, mascot geometry and matrices; bounded fixed-parameter Tab Gaussian snapshots; fewer duplicate download queries, indexed lyric timing and visibility-aware shimmer registration. Full-size image paths remain available.

## Build

Use the included Gradle wrapper. Set JAVA_HOME to JBR and ANDROID_HOME to the Android SDK, including for the glasmio composite build. compileSdk 37.2, minSdk 33, targetSdk 35, arm64-v8a. Supply keystore.properties and the existing release key locally; no credentials or signing keys are included. Verified invocation uses -Dorg.gradle.java.home=<JBR> -Dorg.gradle.jvmargs=-Xmx6g --max-workers=2.

Tasks: :app:assembleStableRelease :app:testStableDebugUnitTest :qzxy:testDebugUnitTest :music:testDebugUnitTest :glasmio:glasmio-glass:testDebugUnitTest :glasmio:glasmio-ui:testDebugUnitTest :glasmio:glasmio-scaffold:testDebugUnitTest.

## Evidence and limits

The functional glass baseline was tested as a local 0.9.69/208 rebuild, APK SHA-256 818c04c936d0f2c5da52a8d4cd6598ef4c10283d68372f7e413f138dbdcc6d40. This public rebuild updates only version identifiers, the corresponding-source notice and this guide relative to that baseline. Build, test, binary-signature and current-version guest smoke results are recorded in verification.json.

On one Mi11 SM8350 in its existing landscape/density320 configuration, three paired runs observed median RSS 366004 to 348920 KiB for the tab workload and 363592 to 341176 KiB at idle. Median process CPU seconds changed 16.79 to 17.18 and 5.72 to 5.80 respectively; sequential before/after ordering and lower observed later CPU frequencies confound attribution. These observations do not establish CPU non-regression, an FPS gain, or general performance across chipsets. Long wall-clock doFrame slices include waiting and are not CPU work or input latency measurements.

The BitmapFactory fixture decoded a 4032x3024 image to 126x94 with sample=32, reducing that decoded bitmap from 48771072 to 47376 bytes. A static home screenshot comparison does not establish all animation or page behavior. Earlier navigation acceptance covers three host styles, rail interruption, detail Back and cold start; music workload tests preserve the tested lyric/query semantics.

Not validated on physical tablets, native ColorOS hardware or other chipsets; no real login, payment, BLE or actual playback acceptance. Inherited native binaries do not meet strict 16 KiB ELF alignment, so no 16 KiB page-size support claim. Existing LICENSE, NOTICE and THIRD_PARTY.md terms remain unchanged.
