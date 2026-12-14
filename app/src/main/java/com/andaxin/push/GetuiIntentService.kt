package com.andaxin.push

import android.content.Context
import android.content.Intent
import android.util.Log
import com.andaxin.MainActivity
import com.andaxin.core.notify.MessageNotify
import com.igexin.sdk.GTIntentService
import com.igexin.sdk.PushConsts
import com.igexin.sdk.PushManager
import com.igexin.sdk.message.GTNotificationMessage
import com.igexin.sdk.message.GTTransmitMessage
import org.json.JSONObject

/**
 * 个推回调入口。通知栏消息由 SDK 自己展示；透传消息没有系统通知，由这里补一条
 * [PushNotify]，点击统一落到「消息」格，和 MiPush 的落点一致。
 */
class GetuiIntentService : GTIntentService() {

    override fun onReceiveClientId(context: Context, clientId: String?) {
        GetuiPush.recordClientId(context, clientId)
    }

    override fun onReceiveDeviceToken(context: Context, token: String?) {
        GetuiPush.recordDeviceToken(context, token)
        super.onReceiveDeviceToken(context, token)
    }

    override fun onReceiveMessageData(context: Context, message: GTTransmitMessage?) {
        if (message == null) return
        val raw = message.payload?.toString(Charsets.UTF_8).orEmpty()
        runCatching {
            PushManager.getInstance().sendFeedbackMessage(
                context,
                message.taskId,
                message.messageId,
                PushConsts.MIN_FEEDBACK_ACTION,
            )
        }
        if (raw.isBlank()) {
            Log.w(TAG, "transmit payload empty id=" + message.messageId.orEmpty())
            return
        }
        val parsed = parsePushPayload(raw)
        val noteId = (message.messageId.hashCode() and 0x7fffffff).takeIf { it != 0 } ?: PushNotify.NOTE_ID
        PushNotify.post(context, parsed.first, parsed.second, noteId)
        Log.i(TAG, "transmit id=" + message.messageId.orEmpty() + " title=" + parsed.first.orEmpty())
    }

    override fun onNotificationMessageArrived(context: Context, message: GTNotificationMessage?) {
        Log.i(TAG, "notification arrived id=" + message?.messageId.orEmpty() + " title=" + message?.title.orEmpty())
    }

    override fun onNotificationMessageClicked(context: Context, message: GTNotificationMessage?) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TAB, MessageNotify.TAB_MESSAGE)
        }
        context.startActivity(intent)
        Log.i(TAG, "notification clicked id=" + message?.messageId.orEmpty())
    }

    /** 推送 payload 没有统一 schema，按官方常见键名取标题/正文，取不到就把原文当正文。 */
    private fun parsePushPayload(raw: String): Pair<String?, String> {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null to raw
        val title = firstString(json, "title", "messageTitle", "notification_title", "subject")
        val body = firstString(json, "content", "body", "message", "text", "description")
        return title to body.ifBlank { raw }
    }

    private fun firstString(json: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = json.optString(key, "").trim()
            if (value.isNotEmpty()) return value
        }
        return ""
    }

    companion object {
        private const val TAG = "GetuiIntentService"
    }
}
