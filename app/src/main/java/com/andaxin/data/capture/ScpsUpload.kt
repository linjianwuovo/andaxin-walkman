package com.andaxin.data.capture

import com.andaxin.core.net.Http
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject

/** H5 录音桥上传结果：id 与两个地址一起回传给页面。 */
data class ScpsUpload(val id: String, val imgUrl: String, val fileUrl: String)

/** H5 录音桥 callAppRecord 用的匿名文件上传，字段名 uploadFile。 */
suspend fun uploadScpsFileResult(file: File): Result<ScpsUpload> = withContext(Dispatchers.IO) {
    runCatching {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("uploadFile", file.name, file.asRequestBody("application/octet-stream".toMediaType()))
            .build()
        val request = Request.Builder()
            .url("https://in.aiit.edu.cn/zhxy-new-scps/scpsFile/upload.do")
            .post(body)
            .header("Accept", "application/json")
            .build()
        Http.client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("服务器回了 " + resp.code)
            val root = JSONObject(text)
            if (!root.optBoolean("flag", false)) error(root.optString("msg").ifBlank { "文件上传失败" })
            val data = root.optJSONObject("data") ?: JSONObject()
            ScpsUpload(
                id = data.optString("id"),
                imgUrl = data.optString("imgUrl"),
                fileUrl = data.optString("fileUrl"),
            )
        }
    }
}
