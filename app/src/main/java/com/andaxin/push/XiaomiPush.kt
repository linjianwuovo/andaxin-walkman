package com.andaxin.push

import android.content.Context
import android.util.Log
import com.andaxin.BuildConfig
import com.xiaomi.mipush.sdk.MiPushClient

/**
 * 小米 MiPush 的宿主侧入口。
 *
 * 只负责注册和记录结果，不做业务分发；推送到达后的落点由 [XiaomiPushReceiver] 处理。
 * 注册放在主进程 Application.onCreate 的末尾，SDK 的网络/服务动作由它自己起在
 * :pushservice，不阻塞首屏。
 */
object XiaomiPush {

    private const val TAG = "XiaomiPush"
    const val PREFS = "andaxin.push"
    const val KEY_REG_ID = "regId"
    const val KEY_LAST_ERROR = "lastError"
    const val KEY_LAST_RESULT = "lastResultCode"
    const val KEY_LAST_AT = "lastAt"

    fun init(context: Context) {
        val app = context.applicationContext
        val appId = BuildConfig.MIPUSH_APP_ID.trim()
        val appKey = BuildConfig.MIPUSH_APP_KEY.trim()
        if (appId.isBlank() || appKey.isBlank()) {
            recordError(app, "MIPUSH_APP_ID / MIPUSH_APP_KEY 为空")
            return
        }
        runCatching {
            MiPushClient.registerPush(app, appId, appKey)
            Log.i(TAG, "registerPush appId=$appId")
        }.onFailure {
            Log.e(TAG, "registerPush failed", it)
            recordError(app, it.message ?: it.javaClass.simpleName)
        }
    }

    fun recordRegistration(context: Context, resultCode: Long, reason: String?) {
        val app = context.applicationContext
        val regId = runCatching { MiPushClient.getRegId(app) }.getOrNull().orEmpty()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putLong(KEY_LAST_RESULT, resultCode)
            putLong(KEY_LAST_AT, System.currentTimeMillis())
            if (regId.isNotBlank()) putString(KEY_REG_ID, regId)
            if (resultCode == 0L && regId.isNotBlank()) {
                remove(KEY_LAST_ERROR)
            } else {
                putString(KEY_LAST_ERROR, reason ?: "register result=$resultCode")
            }
        }.apply()
        Log.i(TAG, "register result=$resultCode regId=$regId reason=${reason.orEmpty()}")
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
        val regId = p.getString(KEY_REG_ID, "").orEmpty()
        val error = p.getString(KEY_LAST_ERROR, "").orEmpty()
        val code = p.getLong(KEY_LAST_RESULT, Long.MIN_VALUE)
        return "regId=${regId.ifBlank { "(empty)" }} result=$code error=${error.ifBlank { "(none)" }}"
    }
}
