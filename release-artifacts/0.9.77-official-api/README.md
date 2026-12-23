# 0.9.77 本地构建包

本目录是 0.9.77 构建产物（2026-12-23），用于本机安装与测试。

- Android 稳定版：AndaXin-0.9.77.apk（包名 com.andaxin，versionCode 216，versionName 0.9.77）
- Android Beta 版：AndaXin-0.9.77-beta-chat.apk（包名 com.andaxin，versionCode 218，versionName 0.9.77-beta-chat；与稳定版同包名，安装 Beta 会覆盖稳定版）

## 本版更新

- 查寝签到：签到按钮形变与液态蓝玻璃波纹反馈接入真实提交；补签从签到详情迁移到查寝概览的独立入口和页面，提交期间禁止返回并防重复提交。
- 离返校：列表合并当前登记与历史登记并按官方字段展示；去向登记支持 1～10 段行程，按接口配置控制目的地、紧急电话、事由、起止时间与证明材料的显示和校验，附件上传保留官方元数据并限制最多 10 张、单张 10 MB；提交成功后返回并刷新列表。返校登记与历史登记展示官方字段；返校定位签到暂不在本版内提交。
- 作业详情：修复作业入口参数解析（兼容 URL query/fragment、URLDecoder 及重复键取首），并补充共享逻辑单测。
- 站内消息：刷新与已读操作串行化，一键已读逐条提交并防止重复点击；失败时保留未读并提示原因，可再次重试。因无官方清空接口，一键已读只覆盖当前已加载列表。
- 版本号提升：stable 215→216（0.9.76→0.9.77），beta 217→218（0.9.76-beta-chat→0.9.77-beta-chat）。

## 版本差异

- 稳定版（com.andaxin，216/0.9.77）不包含任何 Beta 专属入口、路由或占位页：官方接口工作台、实时聊天、课程群聊均只在 Beta 源集编译；stable 的 Beta 工具清单为空，AI 课堂也不再生成群聊条目。短信验证码登录为两版共有。
- Beta 版（com.andaxin，218/0.9.77-beta-chat）保留上述 Beta 功能：官方接口工作台固定路由、网易云信 NIM 实时聊天、环信课程群聊。

## Beta 依赖说明

- 当前 local.properties 未配置 yunxin.appKey / easemob.appKey。Beta 实时聊天首次使用需在界面手工填写云信 AppKey；课程群聊需先配置 easemob.appKey 后重新构建 Beta。

包名保持 com.andaxin，不跟随校方原版 cn.edu.aiit.axx。签名均为本机 Android Debug 证书（SHA-256 f40e0c29c729e680ca523f63d572ca48204fa2c461c485b3050d5b1c4d65d26a）。

## 推送 SDK

已接入官方安小信使用的四套推送通道：个推 Getui gtsdk 3.3.17.0/gtc 3.3.5.0、华为 HMS Push hwp 1.0.6、魅族 Push mzp 1.1.4、小米 MiPush 6_0_1-C。本版未改动推送链路。

## 版本上报

updateUserVersion 固定上报官方安小信 2.0.5 / versionCode 79（见 app/src/main/java/com/andaxin/data/capture/OfficialApi.kt 的 OfficialClientVersion）。
