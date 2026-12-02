package com.qzxy.lite.ble

/**
 * 蓝牙下发抽象层（AGENT-PROMPT 技术要求：协议细节未还原前只留接口，不得伪造实现）。
 *
 * 已知事实（notes/API-洗澡.md §3.2）：
 * - 蓝牙设备开阀先调 `order/downRate/bluetooth/rateOrder`（或 v2/ble 端点）拿服务端指令；
 * - 手机再把指令经 BLE 写入设备；写完后通过 `order/upload/bluetooth/data` 回传、失败走 `order/upload/bluetooth/fail`；
 * - BLE 写入的特征值/密钥在 native 层（Java2C），静态未还原。
 */
interface BleCommandChannel {

    /**
     * 向指定 MAC 的设备写入指令（开阀/关阀/绑定）。
     * @param deviceMac 目标设备蓝牙 MAC
     * @param command 服务端下发的原始指令（含密钥/校验，格式未还原）
     */
    suspend fun send(deviceMac: String, command: ByteArray): Result<Unit>

    /** 读取设备回包（回传给服务端前使用）。 */
    suspend fun read(deviceMac: String): Result<ByteArray>
}

/** 未还原实现：显式标记未支持，避免伪造成功。 */
class BleCommandChannelUnsupported : BleCommandChannel {
    override suspend fun send(deviceMac: String, command: ByteArray): Result<Unit> =
        Result.failure(UnsupportedOperationException("BLE 写入协议未还原（TODO：动态分析补齐特征值/密钥）"))

    override suspend fun read(deviceMac: String): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("BLE 读取协议未还原（TODO）"))
}
