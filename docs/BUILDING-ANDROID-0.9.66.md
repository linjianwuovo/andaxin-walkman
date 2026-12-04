# Android0.9.66/205 — three-style UI repair release

## Scope

- Host baseline: public v0.9.64, commit bc4fe50776cff5d92e1a4507249e567996c05e90; campus integration from v0.9.65, commit b0ca59731e8fcd5a963e1721d9a848fb89ba726b.
- Startup splash continuity: MainActivity and the five launcher aliases now carry the branded splash theme; the first composition shows the brand surface while preferences load (commits b8f99a7, b8f460c).
- Style repair: the root shell installed glass providers and reserved the floating bar height unconditionally; 126 app files read `MaterialTheme.colorScheme` instead of the selected family. New helpers in `app/src/main/java/com/andaxin/core/design/AppearanceControls.kt` resolve page/primary/surface/error roles per style.
- Music: the vertical COUI bar no longer falls through to the glass bar; the landscape tab bar keeps its three branches; page tint and typography follow the selected family.
- Qzxy: dialog actions, selected emphasis and the scan bar follow Miuix / COUI / Glass instead of fixed glass or Compose defaults.
- No change to session, network, sign-in, payment, BLE or write-operation behavior.

## Build

Toolchain retained from the accepted host: Java25.0.3 JBR at D:/androidstudio/jbr; Gradle9.6.0; compileSdk37.2; build-tools36.0.0; NDK27.1.12297006; CMake3.22.1; minSdk33; targetSdk35; arm64-v8a.
Set ANDROID_HOME; invoke `gradle/wrapper/gradle-wrapper.jar` through `org.gradle.wrapper.GradleWrapperMain` with the JBR executable and `-Dorg.gradle.java.home=D:/androidstudio/jbr`. Keep an ignored `keystore.properties` pointing at the external signing key.
Requested tasks: `:app:testStableDebugUnitTest :qzxy:testDebugUnitTest :app:assembleStableRelease`. Actual outcomes belong in verification.json.

## Verification

- 45 unit tests pass (:app 30, :qzxy 15), 0 failures, 0 errors, 0 skipped.
- APK `com.andaxin` 0.9.66 (205), arm64-v8a, v2 signature, certificate SHA-256 `40ee7baae7f57b53feb94f2cb0a47e210fec1e458073a2b6bbd2a551e5bcf9ef` — the same key as v0.9.64 and v0.9.65.
- Real device Mi11 (M2011K2C, Android 17 / SDK 37, product venus): 小米 Miuix, ColorOS / realme and 液态玻璃 all switch, persist, and return to the same page; the music bottom bar renders three distinct bars (segmented Miuix, flat COUI, floating glass); campus card and campus bill pages render under COUI. Evidence screenshots are recorded in verification.json.
- The device checks ran on an isolated debug clone with a packet-sink VPN; production `com.andaxin` 0.9.63 (202) was not installed, launched or modified, and the clone and guard were uninstalled afterwards.

## Evidence limits

Compilation, unit tests and the guest-mode device pass do not prove sign-in, payment, BLE, real campus operations, TalkBack, animation or 16KB-page compatibility. The inherited native binaries still do not meet strict 16KB ELF alignment; this release does not claim 16KB support. Third-party terms and the qzxy local-only notice remain in force.
