package com.andaxin.push

import android.content.Context
import android.content.Intent
import android.util.Log
import com.andaxin.MainActivity
import com.andaxin.core.notify.MessageNotify
import com.xiaomi.mipush.sdk.MiPushCommandMessage
import com.xiaomi.mipush.sdk.MiPushMessage
import com.xiaomi.mipush.sdk.PushMessageReceiver

/**
 * MiPush 的回调入口。注册在 :pushservice，避免主进程被厂商推送长连接拖住。
 *
 * 通知点击必须落到「消息」格；透传消息才由我们补本地通知，系统通知消息由 SDK 自己显示。
 */
class XiaomiPushReceiver : PushMessageReceiver() {

    override fun onReceiveRegisterResult(context: Context, message: MiPushCommandMessage) {
        XiaomiPush.recordRegistration(context, message.resultCode, message.reason)
    }

    override fun onNotificationMessageClicked(context: Context, message: MiPushMessage) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_TAB, MessageNotify.TAB_MESSAGE)
            message.extra?.get(EXTRA_URL)?.takeIf { it.isNotBlank() }?.let {
                putExtra(EXTRA_PUSH_URL, it)
            }
        }
        context.startActivity(intent)
    }

    override fun onReceivePassThroughMessage(context: Context, message: MiPushMessage) {
        PushNotify.post(
            context,
            message.title,
            message.content ?: message.description,
            message.notifyId.takeIf { it > 0 } ?: PushNotify.NOTE_ID,
        )
    }

    override fun onNotificationMessageArrived(context: Context, message: MiPushMessage) {
        Log.i(TAG, "notification arrived id=${message.messageId}")
    }

    companion object {
        private const val TAG = "XiaomiPushReceiver"
        const val EXTRA_PUSH_URL = "andaxin.extra.PUSH_URL"
        private const val EXTRA_URL = "url"
    }
}
