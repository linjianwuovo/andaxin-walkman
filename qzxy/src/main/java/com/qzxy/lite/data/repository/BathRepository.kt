package com.qzxy.lite.data.repository

import com.qzxy.lite.core.ApiResponse
import com.qzxy.lite.core.dataOrThrow
import com.qzxy.lite.core.successOrThrow
import com.qzxy.lite.data.api.OrderApi
import com.qzxy.lite.data.model.MoneyEstimate
import com.qzxy.lite.data.model.OrderResult
import kotlinx.serialization.json.JsonObject

/**
 * 洗澡链路仓库（2026-11-13 原版抓包 + 实测定稿）：
 * 防重复查询 → 开阀下单 → 轮询开机结果（orderNo 在轮询响应里）→ 关阀 → 关阀结果 → 消费账单。
 *
 * 设备标识有两个（原版开阀请求同时下发，见 notes/设备流程.md:78）：
 * - `snCode`：设备 SN（服务端下发，或 MAC 去冒号大写）；
 * - `deviceSncode`：设备列表里的另一标识，缺省时与 snCode 相同。
 * 早期实现只发 snCode、且用本地归一化 MAC 当 SN，服务端找不到在线设备会返回 306「设备不在线」。
 *
 * 特殊码：307 = 设备正在使用中（data 里带进行中的 orderNo）；306 = 设备不在线。
 */
class BathRepository(
    private val orderApi: OrderApi,
) {

    /** 当前使用中订单（原始响应，含 307 时 data.orderNo）。 */
    suspend fun usingOrderRaw(
        snCode: String,
        deviceSncode: String = snCode,
    ): ApiResponse<JsonObject> =
        orderApi.usingRateOrder(xfModel = "0", snCode = snCode, deviceSncode = deviceSncode)

    /** 开阀下单（原始响应；成功时 data 可能为 null，orderNo 要从轮询里取）。 */
    suspend fun openRaw(
        snCode: String,
        deviceSncode: String = snCode,
        xfModel: String = "0",
    ): ApiResponse<OrderResult> =
        orderApi.tcpRateOrder(xfModel = xfModel, snCode = snCode, deviceSncode = deviceSncode)

    /** 开机结果轮询（原始响应；errorCode=1"设备通讯中"=仍在执行，需继续轮询）。 */
    suspend fun pollOpenRaw(
        snCode: String,
        deviceSncode: String = snCode,
        xfModel: String = "0",
    ): ApiResponse<OrderResult> =
        orderApi.tcpDownRateResult(xfModel = xfModel, snCode = snCode, deviceSncode = deviceSncode)

    /** 关阀下单（成功时 data=null，用 successOrThrow，勿用 dataOrThrow）。 */
    suspend fun close(snCode: String, orderNo: String): Unit =
        orderApi.tcpCloseOrder(snCode = snCode, orderNo = orderNo).successOrThrow()

    /** 关阀结果轮询（原始响应）。 */
    suspend fun closeResultRaw(snCode: String, orderNo: String): ApiResponse<OrderResult> =
        orderApi.closeOrderResultQuery(snCode = snCode, orderNo = orderNo)

    /**
     * 消费结果/账单。
     * 金额单位：JSON 整数=0.001 元（190=¥0.19），JSON 字符串=元（"0.39"=¥0.39）；
     * 换算统一在 core/Money.kt，不要在这里或 UI 里按「分」除以 100。
     * 关阀瞬间设备数据未上传时 consumeMoney 可能为 0，表示「尚未结算」而非「消费 0 元」。
     */
    suspend fun consumeResult(orderNo: String): JsonObject =
        orderApi.consumeResult(orderNo = orderNo).dataOrThrow()

    /** 预估消费（原版流程未用，备用）。 */
    suspend fun estimate(snCode: String): MoneyEstimate =
        orderApi.perMoney(snCode = snCode).dataOrThrow()
}