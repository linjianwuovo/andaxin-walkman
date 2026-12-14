package com.andaxin.push

import com.igexin.sdk.PushService

/**
 * 个推核心服务。官方 DemoPushService 同样是 PushService 的空子类；
 * 用我们自己的类名是为了让 manifest 合并后仍能明确看到这是宿主的组件。
 */
class GetuiPushService : PushService()
