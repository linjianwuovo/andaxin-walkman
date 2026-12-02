package com.qzxy.lite.ui.bath

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qzxy.lite.core.ApiException
import com.qzxy.lite.core.ApiResponse
import com.qzxy.lite.core.DiagLog
import com.qzxy.lite.core.asYuanOrNull
import com.qzxy.lite.core.formatYuan
import com.qzxy.lite.core.isDeviceOfflineMessage
import com.qzxy.lite.data.bath.BathPhase
import com.qzxy.lite.data.bath.BathSessionStore
import com.qzxy.lite.data.bath.BathSnapshot
import com.qzxy.lite.data.repository.BathRepository
import com.qzxy.lite.ui.common.toUserMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

data class BathUiState(
    val deviceLabel: String = "",
    val phase: BathPhase = BathPhase.IDLE,
    val orderNo: String? = null,
    val message: String? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

/**
 * 洗澡控制（2026-11-13 原版抓包 + 本人账号实测定稿）：
 * ① query/rateOrder/using 防重复（307=设备使用中，data.orderNo 为进行中订单）
 * ② downRate/rateOrder 开阀下单（成功时 data 可能为空）
 * ③ query/downRateResult 轮询（orderNo 在这里返回；errorCode=1"设备通讯中"=继续等）
 * ④ closeOrder → closeOrder/result/query → consumeOrder/result/query
 *
 * 交互原则一（2026-11-17）：**服务端接受指令即视为阀门已动作**，UI 立刻切态，
 * orderNo 与结算金额放后台补——否则水已出来、界面还挂"正在开阀"。
 *
 * 交互原则二（2026-11-17）：**状态跟着设备走，不跟着页面走**。
 * 页面出栈会 clear 本 ViewModel；进入时先从 [BathSessionStore] 恢复快照，
 * 再向服务端对账（using 接口 307=在用），供水期间每 5s 轻量对账一次。
 */
class BathViewModel(
    private val bath: BathRepository,
    private val sessionStore: BathSessionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(BathUiState())
    val state: StateFlow<BathUiState> = _state.asStateFlow()

    private var snCode: String? = null

    /** 设备第二标识（原版开阀请求与 snCode 同发；缺省时用 snCode 顶替）。 */
    private var deviceSncode: String? = null

    fun bindDevice(label: String, sn: String?, deviceSncode: String? = null) {
        if (_state.value.deviceLabel.isNotEmpty()) return
        val target = sn?.takeIf { it.isNotBlank() }
        snCode = target
        this.deviceSncode = deviceSncode?.takeIf { it.isNotBlank() } ?: target
        DiagLog.d("bath", "bind label=$label sn=$target deviceSncode=${this.deviceSncode}")

        // 先恢复上次会话（不闪回"待机"），再交给服务端对账。
        val snapshot = target?.let { sessionStore.get(it) }
        // CLOSED 是"一次性结果提示"，不是可恢复的运行态：
        // 若把它也恢复出来，每次进页面都显示"已完成/本次消费…"，用户永远开不了阀（看似死循环）。
        val restoredPhase = when (snapshot?.phase) {
            BathPhase.OPENING, BathPhase.SHOWERING, BathPhase.CLOSING -> snapshot.phase
            else -> BathPhase.IDLE
        }
        _state.value = BathUiState(
            deviceLabel = label,
            phase = restoredPhase,
            orderNo = if (restoredPhase == BathPhase.IDLE) null else snapshot?.orderNo,
            message = if (snapshot?.phase == BathPhase.CLOSED) "上次洗浴已结束，可再次开阀" else snapshot?.message,
        )
        if (restoredPhase == BathPhase.IDLE && snapshot?.phase == BathPhase.CLOSED) {
            sessionStore.remove(target!!)
        }

        if (target != null) {
            viewModelScope.launch {
                reconcile(target)
                // 页面存活期间持续对账：别处（原版 App/另一次进入）关阀后这里能跟上。
                while (isActive) {
                    delay(RECONCILE_INTERVAL_MS)
                    if (_state.value.phase == BathPhase.SHOWERING) reconcile(target)
                }
            }
        }
    }

    /** 与服务端对账：using 返回 307 = 有进行中订单；errorCode=0 且无订单 = 设备空闲。 */
    private suspend fun reconcile(sn: String) {
        if (_state.value.busy) return
        val rsp = runCatching { bath.usingOrderRaw(sn, deviceSncode ?: sn) }.getOrNull() ?: return
        when {
            rsp.errorCode == 307 -> {
                val orderNo = rsp.orderNoOrNull() ?: return
                if (_state.value.phase != BathPhase.SHOWERING || _state.value.orderNo != orderNo) {
                    setState {
                        it.copy(
                            phase = BathPhase.SHOWERING,
                            orderNo = orderNo,
                            message = "设备正在用水中，已接管订单 $orderNo",
                        )
                    }
                }
            }

            rsp.errorCode == 0 -> {
                // 服务端说没有进行中订单：本地若还停在"在用"，以服务端为准纠正。
                // 但刚开阀的几秒内订单可能尚未落库，给一个宽限期，避免刚开就被打回待机。
                val snapshot = sessionStore.get(sn)
                val fresh = snapshot != null &&
                    System.currentTimeMillis() - snapshot.updatedAt < RECONCILE_GRACE_MS
                if (!fresh && _state.value.phase in ACTIVE_PHASES) {
                    setState {
                        it.copy(
                            phase = BathPhase.IDLE,
                            orderNo = null,
                            message = "设备当前没有进行中的订单，已回到待机",
                        )
                    }
                }
            }

            // 其它错误（网络/业务）：保留本地快照，不打扰用户。
            else -> Unit
        }
    }

    fun open() {
        val sn = snCode
        if (sn.isNullOrBlank()) {
            setState { it.copy(error = "设备 SN 缺失：请从扫描/列表进入并确认设备标识字段") }
            return
        }
        if (_state.value.busy) return
        if (_state.value.phase in BUSY_PHASES) return
        viewModelScope.launch {
            setState { it.copy(busy = true, error = null, message = null, phase = BathPhase.OPENING) }
            try {
                // ① 防重复：设备使用中(307)则接管进行中的订单。
                //    这一步只是省一次失败下单，超时就跳过，绝不让它拖慢开阀。
                val using = withTimeoutOrNull(PRE_CHECK_TIMEOUT_MS) {
                    runCatching { bath.usingOrderRaw(sn, deviceSncode ?: sn) }.getOrNull()
                }
                if (using?.errorCode == 307) {
                    val existing = using.orderNoOrNull()
                        ?: throw ApiException(ApiException.DATA_ERROR_CODE, "设备使用中但未返回 orderNo")
                    setState {
                        it.copy(
                            busy = false,
                            phase = BathPhase.SHOWERING,
                            orderNo = existing,
                            message = "设备已在用水中，接管订单 $existing",
                        )
                    }
                    return@launch
                }

                // ② 开阀下单：errorCode=0 即服务端已受理，设备随即动作。
                val openResp = bath.openRaw(sn, deviceSncode ?: sn)
                if (openResp.errorCode == 307) {
                    val existing = resolveByUsing(sn)
                        ?: throw ApiException(ApiException.DATA_ERROR_CODE, "设备使用中但未返回 orderNo")
                    setState {
                        it.copy(
                            busy = false,
                            phase = BathPhase.SHOWERING,
                            orderNo = existing,
                            message = "设备已在用水中，接管订单 $existing",
                        )
                    }
                    return@launch
                }
                if (openResp.errorCode != 0) {
                    throw ApiException(openResp.errorCode, openResp.effectiveMessage)
                }

                // ③ 立即切到供水态：水阀已经开了，界面不能再挂着"正在开阀"。
                val hinted = openResp.data?.orderNo?.takeIf { it.isNotBlank() }
                setState {
                    it.copy(
                        busy = false,
                        phase = BathPhase.SHOWERING,
                        orderNo = hinted ?: it.orderNo,
                        message = if (hinted != null) "已开阀，供水开始" else "已开阀，供水开始（订单确认中…）",
                    )
                }

                // ④ 后台补 orderNo（关阀要用）；用户已关阀/离页就停下。
                if (hinted == null) {
                    val resolved = resolveOrderNo(sn, onlyWhileShowering = true)
                    if (_state.value.phase == BathPhase.SHOWERING) {
                        setState {
                            it.copy(
                                orderNo = resolved ?: it.orderNo,
                                message = if (resolved != null) {
                                    "已开阀，供水进行中"
                                } else {
                                    // 服务端受理了、但没等到设备回执：水大概率已出，提示用户核实。
                                    "已开阀，但未收到设备回执（请确认是否出水）"
                                },
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                DiagLog.d("bath", "open FAILED sn=$sn deviceSncode=${deviceSncode ?: sn} err=${t.message}")
                // 306 时把本次下发的标识一并显示：便于判断是"SN 取错"还是"设备真离线"。
                val extra = if (t is ApiException && t.code == ApiException.DEVICE_OFFLINE_CODE) {
                    "\n本次下发 snCode=$sn / deviceSncode=${deviceSncode ?: sn}"
                } else {
                    ""
                }
                setState {
                    it.copy(
                        busy = false,
                        phase = BathPhase.IDLE,
                        error = t.toUserMessage() + extra,
                        message = null,
                    )
                }
            }
        }
    }

    /** 关阀：closeOrder → （后台）closeOrder/result/query → consumeOrder/result/query。 */
    fun close() {
        val sn = snCode
        if (_state.value.busy) return
        viewModelScope.launch {
            setState { it.copy(busy = true, error = null, phase = BathPhase.CLOSING) }
            try {
                if (sn.isNullOrBlank()) {
                    throw ApiException(ApiException.DATA_ERROR_CODE, "设备 SN 缺失，无法关阀")
                }
                // 开阀后 orderNo 尚在确认中也能关：这里再取一次（先查 using，再回退轮询）。
                val orderNo = _state.value.orderNo
                    ?: resolveByUsing(sn)
                    ?: resolveOrderNo(sn, onlyWhileShowering = false)
                    ?: throw ApiException(ApiException.DATA_ERROR_CODE, "未拿到订单号，无法关阀（请稍后重试）")

                bath.close(sn, orderNo)

                // 关阀指令已受理：立即切"已关阀"，结算金额后台补，不让界面卡在"正在关阀"。
                setState {
                    it.copy(
                        busy = false,
                        phase = BathPhase.CLOSED,
                        orderNo = orderNo,
                        message = "已关阀，正在结算…",
                    )
                }

                val confirmed = confirmClosed(sn, orderNo)
                val consumeYuan = pollSettledYuan(orderNo)
                val consumeText = consumeYuan?.let { "，本次消费 ¥${formatYuan(it)}" }
                    ?: "，账单结算中，稍后请在账单明细查看"
                setState {
                    it.copy(
                        phase = BathPhase.CLOSED,
                        message = (if (confirmed) "已关阀" else "关阀指令已下发（结果未确认）") + consumeText,
                    )
                }
                // 结果停留几秒后自动回到待机：CLOSED 只是提示态，
                // 不自动复位的话页面会一直挂着"完成 · 返回"，用户没法接着洗。
                scheduleClosedReset()
            } catch (t: Throwable) {
                setState { it.copy(busy = false, phase = BathPhase.SHOWERING, error = t.toUserMessage()) }
            }
        }
    }

    /** 展示完"已关阀/本次消费"后复位到待机（可再次开阀）。 */
    private fun scheduleClosedReset() {
        viewModelScope.launch {
            delay(CLOSED_RESET_MS)
            if (_state.value.phase == BathPhase.CLOSED) {
                setState { it.copy(phase = BathPhase.IDLE, orderNo = null, busy = false) }
            }
        }
    }

    // ---- 后台解析（不阻塞 UI）----

    /** 查进行中订单的 orderNo（using 接口在 307 时 data.orderNo 即进行中订单）。 */
    private suspend fun resolveByUsing(sn: String): String? =
        runCatching { bath.usingOrderRaw(sn, deviceSncode ?: sn) }.getOrNull()?.orderNoOrNull()

    private fun ApiResponse<JsonObject>.orderNoOrNull(): String? =
        data?.get("orderNo")?.toString()?.trim('"')?.takeIf { it.isNotBlank() }

    /**
     * 轮询 downRateResult 拿 orderNo（设备回传有延迟，实测常回 errorCode=1）。
     * [onlyWhileShowering] = true 时一旦用户已关阀/离页就提前结束，避免无谓请求。
     */
    private suspend fun resolveOrderNo(sn: String, onlyWhileShowering: Boolean): String? {
        for (i in 0 until POLL_TIMES) {
            if (onlyWhileShowering && _state.value.phase != BathPhase.SHOWERING) return null
            val poll = runCatching { bath.pollOpenRaw(sn, deviceSncode ?: sn) }.getOrNull()
            if (poll != null) {
                // 设备离线时继续轮询毫无意义（水不会出），立即中止让界面回到待机并提示。
                if (poll.errorCode != 0 && isDeviceOfflineMessage(poll.effectiveMessage)) {
                    throw ApiException(poll.errorCode, poll.effectiveMessage)
                }
                val no = poll.takeIf { it.errorCode == 0 }?.data?.orderNo
                if (!no.isNullOrBlank()) return no
            }
            if (i != POLL_TIMES - 1) delay(POLL_INTERVAL_MS)
        }
        return resolveByUsing(sn)
    }

    private suspend fun confirmClosed(sn: String, orderNo: String): Boolean {
        for (i in 0 until POLL_TIMES) {
            val rsp = runCatching { bath.closeResultRaw(sn, orderNo) }.getOrNull()
            if (rsp?.errorCode == 0) return true
            if (i != POLL_TIMES - 1) delay(POLL_INTERVAL_MS)
        }
        return false
    }

    /**
     * 实际消费金额（元）：优先 consumeMoney，其次 consumeMoneyReal。
     * 单位换算交给 [asYuanOrNull]：JSON 整数=0.001 元，JSON 字符串=元。
     * 结算未完成时 consumeMoney=0（表示"尚未结算"，不是"真实消费 0 元"），
     * 此时返回 null 让上层继续等待；dealMoney 在实测样本里恒为 0，不能当实际消费。
     */
    private fun JsonObject.settledConsumeYuan(): Double? =
        listOf("consumeMoney", "consumeMoneyReal")
            .firstNotNullOfOrNull { key -> get(key).asYuanOrNull()?.takeIf { it > 0.0 } }

    private suspend fun pollSettledYuan(orderNo: String): Double? {
        for (i in 0 until SETTLE_POLL_TIMES) {
            val obj = runCatching { bath.consumeResult(orderNo) }.getOrNull()
            obj?.settledConsumeYuan()?.let { return it }
            if (i != SETTLE_POLL_TIMES - 1) delay(SETTLE_INTERVAL_MS)
        }
        return null
    }

    fun clearError() = setState { it.copy(error = null, message = null) }

    /** 统一的写状态入口：同步落进程级快照，页面重建后能恢复。 */
    private fun setState(transform: (BathUiState) -> BathUiState) {
        val next = transform(_state.value)
        _state.value = next
        val sn = snCode ?: return
        // CLOSED 只是结果提示态，不写入快照，避免重进页面又看到"已完成"。
        if (next.phase == BathPhase.CLOSED) return
        sessionStore.put(
            sn,
            BathSnapshot(phase = next.phase, orderNo = next.orderNo, message = next.message),
        )
    }

    private companion object {
        /** 已在开/已开/在关时不重复发起 open。 */
        val BUSY_PHASES = setOf(BathPhase.OPENING, BathPhase.SHOWERING, BathPhase.CLOSING)

        /** 服务端认为"还在用水"的阶段：对账时若服务端说没订单，这些阶段要纠正回待机。 */
        val ACTIVE_PHASES = setOf(BathPhase.OPENING, BathPhase.SHOWERING, BathPhase.CLOSING)

        /** 供水期间的对账间隔（单次 using 查询，很轻）。 */
        const val RECONCILE_INTERVAL_MS = 5_000L

        /** 刚开阀后的宽限期：此期间服务端说"无订单"也不打回待机（订单可能尚未落库）。 */
        const val RECONCILE_GRACE_MS = 10_000L

        /** "已关阀/本次消费"结果停留时长，之后自动回到待机。 */
        const val CLOSED_RESET_MS = 6_000L

        /** 防重复查询最多等这么久，超时按"无进行中订单"处理（它只是优化，不能拖慢开阀）。 */
        const val PRE_CHECK_TIMEOUT_MS = 2_000L

        /** 后台轮询间隔：原 2s 太钝，1s 足够且能更早拿到 orderNo。 */
        const val POLL_TIMES = 15
        const val POLL_INTERVAL_MS = 1_000L

        /** 结算金额轮询。 */
        const val SETTLE_POLL_TIMES = 6
        const val SETTLE_INTERVAL_MS = 1_500L
    }
}
