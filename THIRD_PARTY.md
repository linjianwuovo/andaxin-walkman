# System UI third-party attribution supplement

System UI components — sources and attribution
=============================================

Miuix 0.9.5-beta04
Project: https://github.com/compose-miuix-ui/miuix
Fixed source: 3c560868758f80cd97bbdab2f8e53612ad1c56be
License: Apache License 2.0.
Integration and modification notice: Miuix references and the private MCU6 namespace are rewritten by the build-time ABI isolation. See the detailed retained attribution and modification notice below.
The reviewed fixed Miuix source has a LICENSE and no root NOTICE. This statement does not replace notices retained by its dependencies.

COUI 2.1.0
Project: https://github.com/suqi8/coui
Fixed source pin: b279caa210000b00ff011fe935cf3808d5147853
Published component: io.github.suqi8.coui.kmp:coui-ui:2.1.0 (and Android variant).
Published developer metadata: suqi8.
License: Apache License 2.0; full text in coui-Apache-2.0.txt.
Integration: public library APIs and theme adapters; no upstream COUI source vendored by this app-side secondary UI change.
The reviewed 2.1.0 sources JAR contains no LICENSE or NOTICE member. The full source archive at the fixed commit above contains LICENSE and no file named NOTICE (including extension variants). The packaged LICENSE text matches that fixed LICENSE after CRLF/LF normalization; its terms also match the published 2.1.0 POM's Apache-2.0 declaration. The fixed source archive SHA-256 is b9e0d43d289783ef302f19e21f7387f33d3915673dc65c1fb96fcf664be6df97. No upstream NOTICE text has been invented.

SoftGlass 0.1.4
Project: https://github.com/HaoZai000/SoftGlass
Fixed source: 3482d52877beade00b85e3163089858b92a07469 (tag 0.1.4).
Published component: com.github.HaoZai000.SoftGlass:softglass:0.1.4, Android variant softglass-android.
Published developer metadata: Haooz (HaoZai000).
License: Apache License 2.0; full text in softglass-Apache-2.0.txt, copied byte-for-byte from the fixed tag source archive's LICENSE.
The fixed tag source archive contains LICENSE and no file named NOTICE (including extension variants).
Integration: public rendering APIs. SoftGlass describes its rendering as based on reverse analysis of HyperOS shaders with adapted parameters. It is an independent rendering/material library, not official Xiaomi source and not a standalone control library.

These component notices supplement the application's existing third-party list. Names above reproduce upstream project/published developer metadata; they are not invented copyright declarations. The Apache appendix's [yyyy]/[name of copyright owner] placeholders are upstream template text and remain unchanged.
Source archive preparation, any further upstream notice review, and release distribution acceptance remain separate requirements. These notices and file hashes do not establish Corresponding Source availability or completed distribution compliance.

Packaged readable copies: app/src/main/assets/licenses/THIRD_PARTY.md, system-ui-notices.txt, coui-Apache-2.0.txt and softglass-Apache-2.0.txt. The packaged THIRD_PARTY.md contains both Apache full texts for the existing 0.9.62 license reader.


MaterialKolor / Material Color Utilities — adopted components and modification notice
------------------------------------------------------------------------------------
Upstream: https://github.com/jordond/MaterialKolor
Canonical app/Glasmio dependency: com.materialkolor:material-kolor-android:5.0.1 with com.materialkolor:material-color-utilities-android:5.0.1 (MCU5). The canonical MCU5 package com.materialkolor is retained for those consumers.
Private Miuix dependency: com.materialkolor:material-color-utilities-android:6.0.0 (MCU6). Andaxin's build-time ABI isolation rewrites its com.materialkolor classes/references to com.andaxin.internal.miuix.mcu6 and rewrites the Miuix 0.9.5-beta04 references, Kotlin metadata and applicable service/resource references to that private copy. This distinguishes the adopted, modified MCU6/Miuix binary paths from upstream binaries. Canonical MCU5 and private MCU6 coexist; the transform is not an attribution to Xiaomi and does not grant a new license.
The build-time transformation is implemented in buildSrc/src/main/java/com/andaxin/build/MaterialColorArtifactTransform.java and MaterialColorAbiIsolationPlugin.java. Corresponding Source delivery must include these build scripts and all other modified/new source files needed to rebuild the same APK.
The original MCU6 AAR outer META-INF/LICENSE-MaterialKolor is a full MIT license with the exact line: Copyright (c) 2026 Jordon de Hoog.
The original MCU6 AAR outer META-INF/LICENSE-material-color-utilities is a full Apache License 2.0 with the exact line: Copyright 2021 Google LLC.
The two original texts are retained unchanged in assets/licenses/mcu6-MaterialKolor-MIT.txt and assets/licenses/mcu6-material-color-utilities-Apache-2.0.txt, and reproduced below in the reader-visible THIRD_PARTY.md. The generic Apache template alone does not replace these actual notices. Keeping an outer AAR file alone does not prove APK retention; the explicit assets and final APK checks are required.
The exact upstream tag 5.0.1 source archive (https://github.com/jordond/materialkolor/tree/5.0.1, archive SHA256 865e2937c2f9877ea450081dc75f02ff0f9fe2ab6ba775114527bccde240a314) supplies the original MaterialKolor MIT license with Copyright (c) 2025 Jordon de Hoog and the MCU5 Apache-2.0 text with Copyright 2021 Google LLC. The latter is byte-identical to the exact Maven material-color-utilities:5.0.1 sources JAR license. Both complete original texts are retained in dedicated mcu5 assets and in the reader-visible THIRD_PARTY.md. The separate MCU6 MIT remains Copyright (c) 2026 Jordon de Hoog; its own Apache original is separately retained. No copyright year is inferred from POM inceptionYear or substituted across versions.

Original copyright headers from the adopted fixed UI source modules
------------------------------------------------------------------
Miuix 0.9.5-beta04, source 3c560868758f80cd97bbdab2f8e53612ad1c56be:
Copyright 2025, compose-miuix-ui contributors
Copyright 2026, compose-miuix-ui contributors
These exact headers occur in the adopted miuix-ui module, including theme/DynamicColors.android.kt and theme/ProvideDisplayCutoutFix.android.kt. This retains actual module attributions rather than substituting an Apache appendix placeholder.
COUI 2.1.0, source b279caa210000b00ff011fe935cf3808d5147853:
Copyright 2025, compose-coui-ui contributors
Copyright 2026, compose-coui-ui contributors
These exact headers occur in the adopted coui-ui module, including theme/DynamicColors.android.kt and basic/PickerPlatform.android.kt. The reviewed whole fixed COUI source archive has LICENSE and no NOTICE filenames; its LICENSE is normalized-equal to the already packaged original cached license.
SoftGlass 0.1.4: the reviewed fixed source archive has its Apache LICENSE and no NOTICE filenames; no additional copyright holder/year is fabricated.

Corresponding Source delivery for Android 0.9.66 public release
-------------------------------------------------
0.9.66/205 的对应源码 ZIP、APK、verification.json 和 SHA-256随本次 GitHub Release 发布。请核对匹配的 Corresponding Source ZIP、verification.json 与 SHA-256；构建步骤见 docs/BUILDING-ANDROID-0.9.66.md。公开 v0.9.64 不含本版集成模块，不能代替本版对应源码。个人凭证、签名密钥、账号数据、本地配置及缓存不属于交付内容。
The matching source ZIP accompanies this public APK in the GitHub Release. Check verification.json for the exact source revision and hashes. Public v0.9.64 is only the host baseline, not the corresponding source of this integrated build.
趣智校园模块保留原作者署名、个人学习与非商业使用限制，原条款随发布继续有效；本版未另行声明额外再分发权利，侵权通知可按平台流程下架。
