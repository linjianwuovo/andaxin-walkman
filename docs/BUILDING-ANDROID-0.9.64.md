# Android 0.9.64 构建与对应源码

## 发行对应关系

- 应用：com.andaxin，versionName 0.9.64，versionCode 203；stableRelease，arm64-v8a。
- 对应源码是本仓库 v0.9.64 标签指向的提交。Release 同时附 APK、对应源码 ZIP、SHA-256 和 verification.json。
- verification.json 记录实际提交、构建结果和附件摘要；请核对下载内容。
- 源码 ZIP 由该提交的受版本控制文件生成，包含 buildSrc 转换源码、Glasmio 源码、Gradle 包装器、原生构建脚本及许可声明。没有 Git 子模块。
- 本地配置、签名密钥和口令、账号数据、构建缓存及历史版本下载不在源码包中。

## 本次构建使用的环境

- OpenJDK 25.0.3（JetBrains Runtime 25.0.3+-15898627-b508.16）。
- 仓库自带 Gradle Wrapper 9.6.0；依赖版本由仓库中的版本目录及构建脚本固定。
- Android SDK Platform 37.2；最低 Android API 33，targetSdk 35。
- Android SDK Build Tools 36.0.0 用于此次 APK 身份和签名核验。
- NDK 27.1.12297006、CMake 3.22.1。
- 需要可访问构建脚本声明的 Maven、Gradle 等下载源；源码 ZIP 并非离线依赖缓存。

## 配置

在 Android Studio 中配置 SDK，或在仓根创建未纳入版本控制的 local.properties，例如：

```properties
sdk.dir=/absolute/path/to/Android/Sdk
```

Windows 路径可使用 C:/Users/your-user/AppData/Local/Android/Sdk 的正斜杠形式。

发行签名需在仓根自行创建 keystore.properties，提供 storeFile、storePassword、keyAlias、keyPassword。密钥库及口令由构建者自行保管，不随源码公开。自行签名后的 APK 不会具有原发行者签名，也不保证与其字节相同。

## 单测与发行构建

设置 JAVA_HOME 指向上述 JDK，确保没有用户级 org.gradle.java.home 覆盖为不存在的目录，再在仓根运行：

```bash
./gradlew \
  "-Dorg.gradle.java.home=$JAVA_HOME" \
  "-Dorg.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8" \
  "-Pkotlin.daemon.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g" \
  :app:testStableDebugUnitTest :app:assembleStableRelease \
  --no-daemon --max-workers=2 --console=plain
```

Windows 使用 gradlew.bat，按 PowerShell 的参数规则传递上述各项；也可直接用 JDK 的 java.exe 加载 gradle/wrapper/gradle-wrapper.jar 并调用 org.gradle.wrapper.GradleWrapperMain。无需修改用户级 Gradle 配置。

输出 APK：app/build/outputs/apk/stable/release/app-stable-release.apk。

单测结果：app/build/test-results/testStableDebugUnitTest/TEST-*.xml。

## 验证范围与第三方组件

发行记录区分编译、单测、静态包核验和设备运行验证。静态检查通过不代表全部设备、业务登录、动画、TalkBack 或系统深浅色响应已经实测。

本发行保留上游 GPL 和第三方声明。网易 SDK、原生二进制、字体等材料仍受各自声明约束；不会因为本仓采用 GPL 而获得额外授权。本文件不声明取得或独立核验了另行的再分发许可。详见 NOTICE 与应用内开源许可。

本次保留上游原生二进制。21 个 arm64 库中，libc++_shared.so 和 libcaesarson.so 的 PT_LOAD 对齐仍为 4096，未通过严格的 16KB ELF 静态检查。后者用于现有音乐登录安全路径，仓库没有可供重编译的实现。未修改 ELF 头，也未删除该音乐路径。

因此本版本不宣称支持 16KB 页设备；其设备运行和系统兼容模式也未实测。逐项结果列于 verification.json。不能把 APK 的压缩打包方式或其他 19 个库的静态通过当作全部原生库兼容。
