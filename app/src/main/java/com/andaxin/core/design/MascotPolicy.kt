package com.andaxin.core.design

enum class MascotMood(
    val description: String,
    val eyeOpen: Float = 1f,
    val tilt: Float = 0f,
    val ringIndex: Int = 0,
) {
    Sleep("夜深了，早点休息", 0.12f),
    WakeUp("早上好，准备开始新一天", 1.15f, -2f),
    Idle("首页已就绪，点击小球刷新"),
    Curious("快到下一节课了", 1.15f, -4f, 1),
    Focus("正在上课，专心一点", 0.8f, 0f, 2),
    Thinking("正在了解今天的安排", 1f, -3f, 1),
    Busy("有未读消息等你查看", 0.9f, 3f, 3),
    Done("今天的课程已结束", 0.75f, -2f, 4),
    Error("更新没有完成，点击小球重试", 0.65f, 6f, 5),
    Waiting("还有待办事项等你处理", 0.85f, -3f, 3),
    Loading("正在加载首页", 1f, -3f, 1),
    Searching("正在刷新首页", 1f, -3f, 1),
}

internal data class HomeMascotFacts(
    val loading: Boolean = false,
    val failed: Boolean = false,
    val hasData: Boolean = false,
    val timetableKnown: Boolean = false,
    val ongoingCourse: Boolean = false,
    val minutesUntilCourse: Int? = null,
    val pending: Int = 0,
    val unread: Int = 0,
    val minuteOfDay: Int = 12 * 60,
    val coursesFinished: Boolean = false,
)

internal fun homeMascotMood(facts: HomeMascotFacts): MascotMood = with(facts) {
    when {
        loading -> if (hasData) MascotMood.Searching else MascotMood.Loading
        failed -> MascotMood.Error
        ongoingCourse -> MascotMood.Focus
        minutesUntilCourse != null && minutesUntilCourse in 0..59 -> MascotMood.Curious
        pending > 0 -> MascotMood.Waiting
        !hasData || !timetableKnown -> MascotMood.Thinking
        unread > 0 -> MascotMood.Busy
        minuteOfDay >= 23 * 60 || minuteOfDay < 6 * 60 -> MascotMood.Sleep
        minuteOfDay < 8 * 60 -> MascotMood.WakeUp
        coursesFinished -> MascotMood.Done
        else -> MascotMood.Idle
    }
}

internal class MascotReadFeedback {
    private var settled = false
    private var reading = false
    private var armed = false
    private var lastResult: Any? = null
    private var beforeRead: Any? = null

    fun observe(loading: Boolean, result: Any?, failed: Boolean, active: Boolean): MascotMood? {
        if (!active) {
            settled = !loading
            reading = false
            armed = false
            lastResult = result
            return null
        }
        if (loading) {
            if (!reading) {
                beforeRead = lastResult
                armed = settled
                reading = true
            }
            return null
        }
        val event = if (reading && armed) {
            when {
                failed -> MascotMood.Error
                result != beforeRead -> MascotMood.Done
                else -> null
            }
        } else null
        settled = true
        reading = false
        armed = false
        lastResult = result
        return event
    }
}
