# 0.9.76 本地构建包

本目录是 0.9.76 构建产物，用于本机安装与测试。

- Android 稳定版：AndaXin-0.9.76.apk（包名 com.andaxin，versionCode 215，versionName 0.9.76）
- Android Beta 版：AndaXin-0.9.76-beta-chat.apk（包名 com.andaxin，versionCode 217，versionName 0.9.76-beta-chat；与稳定版同包名，安装 Beta 会覆盖稳定版）

## 本版更新

- 短信验证码登录进入正式版：稳定版登录页现在也有「密码登录 / 验证码登录」切换；验证码发送走 sms.do，登录走 getToken.do（loginType=verificationCode），Beta 同样保留。
- 宿舍任务页新增「播放成功动画（本地演示，不提交）」：加载内置 sweep-demo，演示玻璃水滴按钮与签到成功动画；不定位、不上传照片、不请求签到接口。
- 版本号提升：stable 214→215（0.9.75→0.9.76），beta 216→217（0.9.75-beta-chat→0.9.76-beta-chat）。
- 延续 0.9.75 的加好友目标编号、好友详情兼容和发送申请修复。

## 版本差异

- 稳定版（com.andaxin，215/0.9.76）不包含任何 Beta 专属入口、路由或占位页：官方接口工作台、实时聊天、课程群聊均只在 Beta 源集编译；stable 的 Beta 工具清单为空，AI 课堂也不再生成群聊条目。短信验证码登录为两版共有。
- Beta 版（com.andaxin，217/0.9.76-beta-chat）保留上述 Beta 功能：官方接口工作台固定路由 71 项（59 条 Volley + 12 条独立 OkHttp）、网易云信 NIM 实时聊天、环信课程群聊。

## Beta 依赖说明

- 当前 local.properties 未配置 yunxin.appKey / easemob.appKey。Beta 实时聊天首次使用需在界面手工填写云信 AppKey；课程群聊需先配置 easemob.appKey 后重新构建 Beta。

包名保持 com.andaxin，不跟随校方原版 cn.edu.aiit.axx。签名均为本机 Android Debug 证书（SHA-256 f40e0c29c729e680ca523f63d572ca48204fa2c461c485b3050d5b1c4d65d26a）。

## 推送 SDK

已接入官方安小信使用的四套推送通道：个推 Getui gtsdk 3.3.17.0/gtc 3.3.5.0、华为 HMS Push hwp 1.0.6、魅族 Push mzp 1.1.4、小米 MiPush 6_0_1-C。本版未改动推送链路。

## 版本上报

updateUserVersion 固定上报官方安小信 2.0.5 / versionCode 79（见 app/src/main/java/com/andaxin/data/capture/OfficialApi.kt 的 OfficialClientVersion）。
