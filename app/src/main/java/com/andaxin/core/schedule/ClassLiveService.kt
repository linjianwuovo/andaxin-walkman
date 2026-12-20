package com.andaxin.core.schedule

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlin.coroutines.coroutineContext

/**
 * 到点自停的放行判据，纯逻辑、无 Android 依赖 —— 便于 JVM 单测直接验竞态语义。
 *
 * 语义对齐 Android：`stopSelf(startId)` 只在 startId 是"最新一次启动"时才停服务。
 * 这里在服务内先自比一次，只有"排自停时的那次启动仍是最新"才走到底。
 */
internal object LiveStopPolicy {
    /** 排这条自停时的 startId 仍是最新一次启动，才允许收前台、停服务。 */
    fun shouldStop(mineStartId: Int, latestStartId: Int): Boolean = mineStartId == latestStartId
}

/*
 * 上课倒计时那 30 分钟的前台服务。
 *
 * 他 10-27 上午一句话定的：「代价是那 30 分钟里多一条划不掉的常驻通知 —— 我要的就是这样」。
 * 这条服务**只做一件事**：把 NOTE_ID 那条通知钉成前台服务通知，活到上课那一刻自己收。
 * 倒计时每分钟刷一次还是原来那条 AlarmManager 滴答链在刷（同一个号，`notify` 就是更新），
 * 所以这里没有第二个计时器，也不会多出第二条通知。
 *
 * 为什么值得为它多一个服务：
 * ① 提升通知（流体云那颗胶囊）在 ColorOS 上对"挂在前台服务上的"最稳 —— 跑步那条就是这么出的卡片；
 * ② 顺带把进程钉住：省电策略要清后台时，带着前台服务的进程不容易被整块端走，
 *    滴答链断了也没人补，这是任务 #120 那条"第一跳能晚 45s~1m"的同一族问题。
 *
 * 起不来就照原样走普通通知：`start()` 里 `runCatching`，服务本体里也 `runCatching`，
 * 两处都把"降级了"这句话留在 `ClassReminder.lastLiveWhy` 里 —— 加了护栏就必须读它落没落，
 * 不能绿着当成功。
 */
class ClassLiveService : Service() {

    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Default)

    /** 最近一次 onStartCommand 的 startId；到点自停时用它挡掉"旧协程收掉新启动"的窗口。 */
    @Volatile
    private var latestStartId: Int = 0

    /** 到点自停那一条；每次新启动都换掉旧的，避免多条到点协程抢着停。 */
    private var stopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        // 空 intent = 系统重建（START_NOT_STICKY 下基本不会发生）；没有参数就没法刷，直接收
        val startMs = intent?.getLongExtra(ClassReminder.EXTRA_START_MS, 0L) ?: 0L
        val lead = intent?.getIntExtra(ClassReminder.EXTRA_LEAD, 0) ?: 0
        val course = intent?.getStringExtra(ClassReminder.EXTRA_COURSE).orEmpty()
        val room = intent?.getStringExtra(ClassReminder.EXTRA_ROOM).orEmpty()
        val at = intent?.getStringExtra(ClassReminder.EXTRA_AT).orEmpty()
        val period = intent?.getIntExtra(ClassReminder.EXTRA_PERIOD, 0) ?: 0
        if (startMs <= 0L) {
            stopSelf()
            return START_NOT_STICKY
        }
        ClassReminder.ensureChannel(this)
        val left = ClassReminder.minutesLeft(startMs, Calendar.getInstance().timeInMillis)
        val ok = runCatching {
            startForeground(ClassReminder.NOTE_ID, ClassReminder.build(this, course, room, period, at, left, lead))
        }.isSuccess
        ClassReminder.liveHeld = ok
        android.util.Log.i("LxClass", if (ok) "前台服务已挂住这条倒计时（活到 $at 那一刻）" else "前台服务没挂住：startForeground 被顶回来，走普通通知")
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 到点自己收：上课那一刻之后这条就不该再挂着（那一发是划得掉的"现在上课"）
        // 先掐掉上一次的到点自停，再起这一条：到点时刻对同一节课是同一个数，多条并存只会
        // 让它们一起醒、一起 stopSelf()。换成单条 + startId 护栏后，旧协程即便侥幸没被取消，
        // 也会在 stopIfLatest 里被挡下。
        stopJob?.cancel()
        stopJob = scope.launch {
            val wait = (startMs - System.currentTimeMillis() + 1_500L).coerceAtLeast(1_000L)
            delay(wait)
            stopIfLatest(startId)
        }
        return START_NOT_STICKY
    }

    /**
     * 到点自停的收口：只有"排这条自停时的那次启动仍是最新一次"才收前台、停服务。
     *
     * 为什么不能像原来那样直接 stopForeground+stopSelf：`stopSelf()` 不带 startId 等价于
     * `stopSelf(-1)`，是**无条件**停掉整个服务、销毁所有 startId。于是同节课每分钟递一发
     * `start`（ClassReminder.tick:416），若某条旧的到点协程晚醒、或被新启动换下后仍抢跑一次，
     * 它的 stopSelf 就会把"更新一次通知的那次新启动"连带拆掉——倒计时数字停在一分钟不翻，
     * 直到下一发 tick 才把服务捞回来。用 startId 自比一次，只有最新那次才有资格收。
     */
    private suspend fun stopIfLatest(mineStartId: Int) {
        // 让出一帧再判：等可能并发的 onStartCommand 把 latestStartId 写完。
        // 两个 startId 相等时，系统认的就是这次——直接收。
        if (!LiveStopPolicy.shouldStop(mineStartId, latestStartId)) return
        // 把可能还没跑完的旧自停一并收掉，避免它随后再进这里二次 stop。
        stopJob?.takeIf { it != coroutineContext[Job] }?.cancelAndJoin()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // 只停"这一次"：若判后又有更新的启动进来，stopSelf(startId) 会因 startId 不再最新而作废，
        // 不会误停更新的那条。
        stopSelf(mineStartId)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** 把这一节课的倒计时挂到前台服务上。回 false = 起不动，调用方照普通通知那条路走。 */
        fun start(
            context: Context, course: String, room: String, period: Int, at: String, startMs: Long, lead: Int,
        ): Boolean = runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ClassLiveService::class.java)
                    .putExtra(ClassReminder.EXTRA_COURSE, course)
                    .putExtra(ClassReminder.EXTRA_ROOM, room)
                    .putExtra(ClassReminder.EXTRA_PERIOD, period)
                    .putExtra(ClassReminder.EXTRA_AT, at)
                    .putExtra(ClassReminder.EXTRA_START_MS, startMs)
                    .putExtra(ClassReminder.EXTRA_LEAD, lead),
            )
            true
        }.getOrElse {
            ClassReminder.liveHeld = false
            android.util.Log.i("LxClass", "前台服务起不动：${it.javaClass.simpleName} ${it.message?.take(60)}")
            false
        }

        /** 收掉：开关被他拨到"关"、或者这一节已经上完。 */
        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ClassLiveService::class.java)) }
        }
    }
}
