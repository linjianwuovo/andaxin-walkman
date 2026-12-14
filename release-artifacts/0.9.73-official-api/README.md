# 0.9.73 本地构建包

本目录是本地保存的 0.9.73 构建产物，仅用于本机安装与测试，不用于对外发布。

- Android 稳定版：AndaXin-0.9.73.apk（包名 com.andaxin，versionCode 212，versionName 0.9.73）
- Android Beta 版：AndaXin-0.9.73-beta-chat.apk（包名 com.andaxin，versionCode 214，versionName 0.9.73-beta-chat；与稳定版同包名，安装 Beta 会覆盖稳定版，装回稳定版需先卸载或降低版本号）

包名与之前的 walkman 版本保持一致，不跟随校方原版 cn.edu.aiit.axx。签名均为本机 Android Debug 证书（SHA-256 f40e0c29c729e680ca523f63d572ca48204fa2c461c485b3050d5b1c4d65d26a）。

## 推送 SDK

本包已接入官方安小信使用的全部推送通道：

- 个推 Getui gtsdk 3.3.17.0（核心），gtc 3.3.5.0
- 华为 HMS Push hwp 1.0.6（appid 102829099，push 5.0.4.302）
- 魅族 Push mzp 1.1.4（MZ_134449 / MZ_1ab00e4c5f5841029f3c0ac31102a71f）
- 小米 MiPush 6_0_1-C（XM_2882303761518637658 / XM_5561863745658）

个推/厂商回调分别落到 app/src/main/java/com/andaxin/push/GetuiPush.kt、GetuiPushService.kt、GetuiIntentService.kt；小米回调在 XiaomiPush.kt、XiaomiPushReceiver.kt。注册结果和错误统一写入 SharedPreferences `andaxin.push`（regId/getuiClientId/getuiDeviceToken/lastError 等）；透传消息补本地通知，通知点击统一落到「消息」格。

默认使用官方 APK 的 appId/appKey；但包名仍是 com.andaxin，厂商通道可能要求包名与厂商后台登记一致，若真机注册失败请优先检查 SharedPreferences 里的错误码，或在 local.properties 配 mipush.appId/mipush.appKey、getui.appId 等换成本包名对应的凭据。

## 版本上报

updateUserVersion 固定上报官方安小信 2.0.5 / versionCode 79（见 app/src/main/java/com/andaxin/data/capture/OfficialApi.kt 的 OfficialClientVersion）。iOS 安装包本轮未保留本地副本。

## 本版 UI 修正

- 搜索落地页无论是否已选择搜索源，顶部都提供可输入的搜索框。
- 移除首页标题行、“更多”、“我的”和 iOS 路由中的“首页设置”入口，删除对应设置页。
- 修复「好友与分组 · 找人」「全局搜索」「一键帮助」的输入框被右侧操作按钮挤成 0 宽的问题；按钮改为固定比例宽度，输入框保持可输入。
- 好友与分组「找人」及全局搜索的联系人结果现在可以点开资料卡，显示姓名、昵称、学号、分组、手机、学院、性别、班级职务、邮箱；接口 queryFriendDetail.do 失败时回退 querySetDetail.do。

## 加好友修复

- 按官方 2.0.5 的 `IMSendFriendApplyActivity` / `RemoteDataSource.addFriend` 对齐：先调 `queryFriendDetail.do`，用返回的 `UserDetailEntity.code` 作为 `addFriend.do` 的 `userCode`，不再直接传搜索结果的 `userCode`。
- 自我介绍默认「我是 + 当前用户名」，并按官方限制截到 20 个字符，避免空 `remark` 触发服务端 `fail`。
- 资料卡的「学号」改为显示详情接口返回的 `code`，为空才回退 `userCode`。
