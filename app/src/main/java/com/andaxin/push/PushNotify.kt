package com.andaxin.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.andaxin.MainActivity
import com.andaxin.R
import com.andaxin.core.notify.MessageNotify

/**
 * 厂商推送透传消息的本地通知（MiPush / 个推共用）。
 *
 * SDK 自己会显示 notify_type 通知；透传消息（pass-through）不会自动显示，所以这里补一条。
 * 点击落到「消息」格，和 MessageNotify 的落点一致。
 */
object PushNotify {

    const val CHANNEL_ID = "andaxin.push"
    const val NOTE_ID = 3402

    private fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "推送消息", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "推送到达时在这里提醒。"
            },
        )
    }

    fun post(context: Context, title: String?, body: String?, noteId: Int = NOTE_ID) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            noteId,
            Intent(context, MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_TAB, MessageNotify.TAB_MESSAGE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = body.orEmpty().ifBlank { "收到一条新推送" }
        manager.notify(
            noteId,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tab_message)
                .setContentTitle(title.orEmpty().ifBlank { "安小信推送" })
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build(),
        )
    }
}
