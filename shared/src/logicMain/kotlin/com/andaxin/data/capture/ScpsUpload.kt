package com.andaxin.data.capture

import com.andaxin.core.json.JSONObject
import com.andaxin.core.net.HttpBody
import com.andaxin.core.net.HttpCall
import com.andaxin.core.net.HttpEngine
import com.andaxin.core.net.HttpEngineConfig
import com.andaxin.core.net.createHttpEngine

/** H5 录音桥上传结果：id 与两个地址一起回传给页面。 */
data class ScpsUpload(val id: String, val imgUrl: String, val fileUrl: String)

private val scpsEngine: HttpEngine by lazy {
    createHttpEngine(HttpEngineConfig(connectTimeoutMs = 15_000, readTimeoutMs = 25_000))
}

/** H5 录音桥 callAppRecord 用的匿名文件上传，字段名 uploadFile。 */
suspend fun uploadScpsFileResult(bytes: ByteArray, fileName: String): Result<ScpsUpload> = runCatching {
    val resp = scpsEngine.execute(
        HttpCall(
            url = "https://in.aiit.edu.cn/zhxy-new-scps/scpsFile/upload.do",
            headers = listOf("Accept" to "application/json"),
            body = HttpBody.Upload("uploadFile", fileName, "application/octet-stream", bytes),
        ),
    )
    if (!resp.isSuccessful) error("服务器回了 " + resp.status)
    val root = JSONObject(resp.bodyText)
    if (!root.optBoolean("flag", false)) error(root.optString("msg").ifBlank { "文件上传失败" })
    val data = root.optJSONObject("data") ?: JSONObject()
    ScpsUpload(
        id = data.optString("id"),
        imgUrl = data.optString("imgUrl"),
        fileUrl = data.optString("fileUrl"),
    )
}
