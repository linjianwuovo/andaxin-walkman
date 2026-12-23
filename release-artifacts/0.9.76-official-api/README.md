# 0.9.76 本地构建包

本目录是 0.9.76 构建产物（2026-12-23 更新），用于本机安装与测试。

- Android 稳定版：AndaXin-0.9.76.apk（包名 com.andaxin，versionCode 215，versionName 0.9.76）
- Android Beta 版：AndaXin-0.9.76-beta-chat.apk（包名 com.andaxin，versionCode 217，versionName 0.9.76-beta-chat；与稳定版同包名，安装 Beta 会覆盖稳定版）

## 本版更新

- AI 课堂新增作业：课程详情新增“作业”标签页，支持查看作业列表、作业详情、提交作业以及分页查看更多同学提交。
- AI 课堂新增课堂通知：AI 课堂页展示未读消息卡片，可手动刷新未读数。
- 公告分页：公告接入校方公告接口按页拉取（每页 10 条），汇总去重并按发布时间倒序排列；列表滑动接近底部自动加载下一页，支持加载中、失败重试与“没有更多”提示；切换页面后保留所选公告分类。
- 课表修复：连堂色块内教室名称不再被单行截断，按连堂节数显示 2～3 行；课程标题相应增加行数；仍然只显示有课的周六/周日，不固定七天。
- 首页与外观：新增“首页设置”入口，可调整首页卡片每行单双列与排序；首页“下一节课”卡片在课前 20 分钟起可作为 AI 课堂入口；查寝时间显示兼容“今晚”与日期前缀；启动画面与系统启动页/启动遮罩统一背景色，完善主题样式。
- 其他修复：宿舍任务页本地演示模式文案调整与 WebView 兼容/安全处理；交互细节优化。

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
