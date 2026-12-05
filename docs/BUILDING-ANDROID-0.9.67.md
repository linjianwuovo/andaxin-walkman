# Android0.9.67/206 — UI audit repair release

## Scope

- Host baseline: public v0.9.65, commit b0ca59731e8fcd5a963e1721d9a848fb89ba726b; the startup splash continuity and three-style shell work shipped in 0.9.66 (commit 9ea5c6c486e41195ff264d3db26cba6ca823435a).
- UI audit repair: every guest-reachable page was walked under 小米 Miuix, ColorOS / realme and 液态玻璃. Full-width actions that carried an explicit primary surface now receive it in the Xiaomi and COUI branches of `AppearanceButton` (app/src/main/java/com/andaxin/core/design/AppearanceControls.kt), so "去登录" renders blue with white text instead of light grey with near-white text.
- Inline auth affordances on the sport page and in `LoadWhy(wide = false)` are plain primary-coloured text links in all three families instead of narrow Miuix/COUI capsules.
- Music: the Miuix bottom bar uses `top.yukonga.miuix.kmp.basic.NavigationBarItem` with resolved icons and labels; the previous text-button row wrapped 首页 and 媒体库 onto two lines and stretched the bar.
- No change to session, network, sign-in, payment, BLE or write-operation behavior.

## Build

Toolchain retained from the accepted host: Java25.0.3 JBR at D:/androidstudio/jbr; Gradle9.6.0; compileSdk37.2; build-tools36.0.0; NDK27.1.12297006; CMake3.22.1; minSdk33; targetSdk35; arm64-v8a.
Set ANDROID_HOME; invoke `gradle/wrapper/gradle-wrapper.jar` through `org.gradle.wrapper.GradleWrapperMain` with the JBR executable and `-Dorg.gradle.java.home=D:/androidstudio/jbr`. Keep an ignored `keystore.properties` pointing at the external signing key.
Requested tasks: `:app:testStableDebugUnitTest :qzxy:testDebugUnitTest :app:assembleStableRelease`. Actual outcomes belong in verification.json.

## Verification

- 45 unit tests pass (:app 30, :qzxy 15), 0 failures, 0 errors, 0 skipped.
- APK `com.andaxin` 0.9.67 (206), arm64-v8a, v2 signature, certificate SHA-256 `40ee7baae7f57b53feb94f2cb0a47e210fec1e458073a2b6bbd2a551e5bcf9ef` — the same key as v0.9.64, v0.9.65 and v0.9.66.
- Real device Mi11 (M2011K2C, Android 17 / SDK 37, product venus): the 33-step route was replayed under all three families; theme switching still persists and returns to the same page; the music bottom bar renders as three distinct bars (Miuix and COUI native item rows, floating glass); full-width auth buttons are blue with white text and the sport page uses text links; campus card and campus bill pages render under COUI.
- The device checks ran on an isolated clone of the release APK; production `com.andaxin` 0.9.63 (202) was not installed, launched or modified, and the clone was uninstalled afterwards.

## Evidence limits

Compilation, unit tests and the guest-mode device pass do not prove sign-in, payment, BLE, real campus operations, TalkBack, animation or 16KB-page compatibility. The inherited native binaries still do not meet strict 16KB ELF alignment; this release does not claim 16KB support. Third-party terms and the qzxy local-only notice remain in force.
