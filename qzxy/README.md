# 趣智校园 Lite（qzxy-lite）

一个用于校园热水/洗浴场景的轻量第三方 Android 客户端，基于 Kotlin + Jetpack Compose 从零实现，
当前副本是面向 AndaXin 功能接入的 Android library 安全修订；已随 AndaXin 0.9.66 公开版本一并发布，下列使用限制继续有效。

> 本项目仅供学习研究与个人使用，请勿用于商业用途；「趣智校园」名称及相关服务归原厂所有。

## 功能

- **登录**：短信验证码 / 密码两种方式，会话本地加密存储
- **设备**：蓝牙扫描识别（KLCXKJ 前缀规则、MAC 归一化）+ 已用设备本地记忆
- **洗浴控制**：开阀 / 关阀 / 用水状态轮询，关阀后自动结算并显示本次消费
- **状态跟随**：洗澡状态跨页面保持，并与服务端周期对账（设备被占用 / 已关阀可及时反映）
- **钱包**：余额查询、充值档位展示、拉起支付宝官方支付
- **账单**：按月消费 / 充值流水查询
- **安全边界**：明确限定服务域名、禁止敏感流量落日志，诊断只保留元数据并由用户主动导出。

## 技术栈

| 项 | 说明 |
|---|---|
| 语言 / UI | AGP 内置 Kotlin、Jetpack Compose、Miuix / COUI / Glasmio 原生控件、Navigation Compose |
| 网络 | Retrofit + OkHttp + kotlinx-serialization，统一响应封装与公共参数拦截器 |
| 存储 | EncryptedSharedPreferences（会话）、SharedPreferences（设备列表等） |
| 发布 | 此修订不包含独立下载或安装能力，接入后沿用宿主的发布流程 |
| 构建 | 宿主工具链：AGP 9.4.1（内置 Kotlin）/ Java 21 / compileSdk 37.2 / minSdk 33 / Compose BOM 2026.03.00 |

## 本地库接入

- 模块为 `:qzxy` Android library，不声明 Application、Activity 或 launcher；宿主负责发布与签名。
- 公开入口：`@Composable fun QzxyFeature(onExit: () -> Unit, darkTheme: Boolean, uiStyle: QzxyUiStyle, modifier: Modifier = Modifier)`。
- 宿主入口为「更多 → 校园生活 → 趣智校园」，路由 `qzxy`；宿主分别显式传入日夜模式和已解析的 `com.qzxy.lite.ui.style.QzxyUiStyle`（`Miuix` / `COUI` / `Glass`）。
- 根页提供「返回 AndaXin」按钮与系统返回处理；内部页面继续使用原有导航栈。
- 依赖容器按需、线程安全地创建，只持有 applicationContext；不向宿主安装全局崩溃处理器或启用诊断。
- 所有库变体均为 `DIAG_LOG=false`；会话继续使用独立的 `qzxy_lite_session` / `qzxy_lite_kick`，加密初始化失败时保留旧数据并拒绝降级。
- FileProvider 仅覆盖私有 `qzxy/diag/`，authority 为 `${applicationId}.qzxy.fileprovider`，资源为 `qzxy_file_paths.xml`；导出与分享仍需明确用户操作。
- 保留原生登录、校园、扫描、我的、钱包、账单、洗浴与退出登录业务。此阶段只做源码适配，未运行编译、Gradle、设备、网络或业务 API；完整宿主编译由 lead 统一完成。
- 上游作者署名、原始历史与个人学习/非商业用途限制保持不变；本地接入不代表拥有公开再分发授权。

## 三套原生界面

- 登录、校园、扫描、我的、钱包、账单与洗浴页面，以及诊断弹窗，统一通过本模块的原生控件适配层接入三套库。按钮、输入框、图标按钮、卡片、列表动作、账单类型选择、月份菜单、弹窗和底部导航均调用相应原生组件。
- Miuix / COUI 使用各自的 Scaffold、WindowDialog 和 WindowCascadingListPopup；Glass 使用 GlasmioScaffold、GlasmioAlertDialog、GlasmioMenu 与 GlasmioNavigationBar。Glass 原生符号枚举没有钱包图标，钱包标签使用 Layers（卡片堆叠）符号。
- 样式提供器位置固定；跨原生 Scaffold 分支移动同一个内容组合，保留 NavHost、页面状态和现有副作用身份。样式不作为导航、会话或 ViewModel 的 key。
- 下拉刷新沿用宿主音乐模块的 GlasmioPullToRefreshBox 与 LocalGlasmioRefreshIndicator 约定；Miuix / COUI 使用自身进度控件。Glass 无通用圆形进度组件，按宿主 AppearanceProgress.kt 的明确约定保留 Material3 CircularProgressIndicator；非交互文字、图标、主题兼容层和分割线沿用宿主惯例。
- 安全、网络、会话、存储、诊断实现与所有 ViewModel 保持字节不变。此阶段仅作源码和原生接口静态核对，不声称完成构建、真实设备视觉或动效验收。

## 安全修订范围

- 不包含独立下载、安装入口或启动时的远端版本检查。
- 库构建脚本不保存签名口令或密钥路径，不包含独立诊断构建；所有变体关闭诊断。
- 仅向明确允许的 HTTPS 服务域发送会话，自动重定向关闭，Cookie 校验域、路径及有效期。
- 诊断记录采用元数据白名单，主动导出只使用新的私有诊断目录，不自动导出崩溃内容。
- 保留原始上游快照、署名和下方使用限制；本地修改不代表获得公开再分发许可。
- 库向宿主传递现有 consumer R8 规则；源码检查不等于完整 Android 构建或运行验收。

## 目录结构

```text
qzxy/src/main/java/com/qzxy/lite/
├── core/          # 常量、统一响应、金额单位换算
├── data/
│   ├── api/       # Retrofit 接口定义
│   ├── network/   # OkHttp/Retrofit 装配、公共参数拦截器
│   ├── repository/# 业务仓库（登录/设备/订单/钱包/账单）
│   ├── session/   # 会话与加密存储
│   ├── device/    # 本地设备库
│   └── bath/      # 洗浴会话快照（跨页面状态）
├── ble/           # BLE 扫描与命令抽象
├── mqtt/          # MQTT 预留模块
└── ui/            # Compose 页面与 ViewModel（login/campus/scan/bath/wallet/bill/mine）
```

## 上游版本历史（不代表当前修订保留的功能）

| 版本 | 说明 |
|---|---|
| v1.0.0 | 界面精简、应用内更新、洗澡状态跨页面保持、金额单位修复 |
| v0.1.1 | 上游维护记录；相关发布机制未保留在本修订 |
| v0.1.0 | 首个可运行版本 |

## 免责声明

本项目为个人学习性质的非官方客户端，不收集、不分发任何用户数据；请仅使用本人账号，
遵守目标服务的使用条款，因使用本项目产生的任何问题由使用者自行承担。
