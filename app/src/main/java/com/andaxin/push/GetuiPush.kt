package com.andaxin.push

import android.content.Context
import android.util.Log
import com.andaxin.BuildConfig
import com.igexin.sdk.PushManager

/**
 * 个推（Getui）的宿主侧入口。
 *
 * 官方安小信用的就是这套：个推核心负责长连接，华为/魅族厂商通道由 hwp/mzp 两个 AAR
 * 在 SDK 内部接管；小米走单独的 MiPush，不走 xmp，避免和现有 jar 的类重复。
 * 初始化只放主进程，:pushservice 里的 Application 会在 super.onCreate 后直接返回。
 */
object GetuiPush {

    private const val TAG = "GetuiPush"
    const val PREFS = XiaomiPush.PREFS
    const val KEY_CLIENT_ID = "getuiClientId"
    const val KEY_DEVICE_TOKEN = "getuiDeviceToken"
    const val KEY_LAST_ERROR = "getuiLastError"
    const val KEY_LAST_AT = "getuiLastAt"

    fun init(context: Context) {
        val app = context.applicationContext
        val appId = BuildConfig.GETUI_APP_ID.trim()
        if (appId.isBlank()) {
            recordError(app, "GETUI_APP_ID 为空")
            return
        }
        runCatching {
            PushManager.getInstance().initialize(app, GetuiPushService::class.java)
            PushManager.getInstance().registerPushIntentService(app, GetuiIntentService::class.java)
            Log.i(TAG, "initialize appId=$appId")
        }.onFailure {
            Log.e(TAG, "initialize failed", it)
            recordError(app, it.message ?: it.javaClass.simpleName)
        }
    }

    fun recordClientId(context: Context, clientId: String?) {
        val id = clientId.orEmpty()
        if (id.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLIENT_ID, id)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .remove(KEY_LAST_ERROR)
            .apply()
        Log.i(TAG, "clientId=$id")
    }

    fun recordDeviceToken(context: Context, token: String?) {
        val value = token.orEmpty()
        if (value.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEVICE_TOKEN, value)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
        Log.i(TAG, "deviceToken=" + value.take(12) + "…")
    }

    fun recordError(context: Context, message: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_ERROR, message)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    fun state(context: Context): String {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val clientId = p.getString(KEY_CLIENT_ID, "").orEmpty()
        val token = p.getString(KEY_DEVICE_TOKEN, "").orEmpty()
        val error = p.getString(KEY_LAST_ERROR, "").orEmpty()
        return "clientId=" + clientId.ifBlank { "(empty)" } +
            " deviceToken=" + token.ifBlank { "(empty)" } +
            " error=" + error.ifBlank { "(none)" }
    }
}
