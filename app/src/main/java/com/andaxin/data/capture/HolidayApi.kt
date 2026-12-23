package com.andaxin.data.capture

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class HolidayJourney(val startDate:String="",val endDate:String="",val stroke:String="",val reason:String="",val destination:String="",val urgentPhone:String="",val leaveFiles:List<JSONObject> = emptyList(),val stayFiles:List<JSONObject> = emptyList())
data class HolidayConfig(val holidayId:String,val registerId:String,val record:JSONObject,val options:List<Pair<String,String>>,val journeys:List<HolidayJourney>)

class HolidayApi(private val school:School,private val context:Context) {
    suspend fun load(holidayId:String):Result<HolidayConfig> = runCatching {
        val selected = holidayId.trim().ifBlank {
            val root = school.postJson("${School.FDYGL}/app/holiday/queryList", JSONObject()).getOrThrow()
            val data = root.optJSONArray("data") ?: JSONArray()
            require(data.length() == 1) { "请从登记列表选择对应假期" }
            data.optJSONObject(0)?.optString("id").orEmpty().trim()
        }
        require(selected.isNotBlank() && selected != "null") { "假期编号为空" }
        val record = school.getJson("${School.FDYGL}/app/holiday/getHolidaySetById", "holidayId" to selected)
            .getOrThrow().optJSONObject("data")?.takeUnless { it.length() == 0 }
            ?: error("学校未返回该假期的登记配置")
        val dict = school.postJson("${School.FDYGL}/app/dict/list", JSONObject().put("dictType", "app_stroke_type"))
            .getOrThrow().optJSONArray("data") ?: JSONArray()
        val options = (0 until dict.length()).mapNotNull { index ->
            dict.optJSONObject(index)?.let { row ->
                val value = row.optString("value").ifBlank { row.optString("dictValue") }.trim()
                val label = row.optString("label").ifBlank { row.optString("dictLabel") }.trim()
                value to label
            }
        }.filter { (value, label) ->
            value.isNotBlank() && value != "null" && label.isNotBlank() && label != "null" &&
                (record.optString("allowStaySchool") != "0" || label != "留校")
        }
        if (options.isEmpty()) error("学校未返回行程安排选项")
        // 与 H5 一致：data 为 null/空表示还没登记过，注册 ID 为空并默认一条空行程。
        val register = school.getJson(
            "${School.FDYGL}/app/holiday/getHolidayRegister",
            "holidayId" to selected,
            "studentId" to school.userCode(),
        ).getOrThrow().optJSONObject("data") ?: JSONObject()
        val arr = register.optJSONArray("list") ?: JSONArray()
        val journeys = (0 until arr.length()).mapNotNull { index ->
            arr.optJSONObject(index)?.let { j ->
                HolidayJourney(
                    startDate = rawText(j, "startDate"),
                    endDate = rawText(j, "endDate"),
                    stroke = rawText(j, "stroke"),
                    reason = rawText(j, "reason"),
                    destination = rawText(j, "destination"),
                    urgentPhone = rawText(j, "urgentPhone"),
                    leaveFiles = files(j.optJSONArray("enableAttachmentList")),
                    stayFiles = files(j.optJSONArray("requireAttachmentList")),
                )
            }
        }.ifEmpty { listOf(HolidayJourney()) }
        HolidayConfig(
            holidayId = selected,
            registerId = rawText(register, "id"),
            record = record,
            options = options,
            journeys = journeys,
        )
    }

    suspend fun upload(uri:Uri):Result<JSONObject> = runCatching {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> throw IOException("只支持 JPG、PNG 或 WebP 图片")
        }
        val dir = File(context.cacheDir, "holiday-upload").apply { mkdirs() }
        val file = File(dir, "holiday_${System.currentTimeMillis()}_${System.nanoTime()}.$extension")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读取附件")
            input.use { source ->
                FileOutputStream(file).use { target ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 10_240_000L) throw IOException("单张附件不能超过10MB")
                        target.write(buffer, 0, count)
                    }
                }
            }
            if (file.length() <= 0L) throw IOException("附件为空")
            val root = school.postFile("${School.FDYGL}/app/file/uploadFileToFastdfs", file, "file").getOrThrow()
            val data = root.optJSONObject("data") ?: error("附件上传失败：响应缺少 data")
            val path = data.optString("path").takeIf { it.isNotBlank() && it != "null" }
                ?: error("附件上传失败：响应缺少 path")
            JSONObject(data.toString()).put("url", path)
        } finally {
            file.delete()
        }
    }

    suspend fun submit(config:HolidayConfig,journeys:List<HolidayJourney>):Result<String> = runCatching {
        require(journeys.size in 1..10) { "请填写1至10段行程" }
        val list = JSONArray()
        journeys.forEach { j ->
            list.put(JSONObject()
                .put("startDate", j.startDate)
                .put("endDate", j.endDate)
                .put("stroke", j.stroke)
                .put("reason", j.reason)
                .put("destination", j.destination)
                .put("urgentPhone", j.urgentPhone)
                .put("enableAttachmentList", JSONArray(j.leaveFiles))
                .put("requireAttachmentList", JSONArray(j.stayFiles))
            )
        }
        val body = JSONObject()
            .put("id", config.registerId)
            .put("holidayId", config.holidayId)
            .put("studentId", school.userCode())
            .put("list", list)
        school.postJson("${School.FDYGL}/app/holiday/save", body).getOrThrow()
        "已提交"
    }

    private fun files(array:JSONArray?):List<JSONObject> = (0 until (array?.length() ?: 0)).mapNotNull { index ->
        array?.optJSONObject(index)?.let { item ->
            JSONObject(item.toString()).apply {
                val path = optString("path").takeUnless { it.isBlank() || it == "null" }
                val existing = optString("url").takeUnless { it.isBlank() || it == "null" }
                val resolved = path ?: existing
                if (resolved != null) put("url", resolved) else remove("url")
            }
        }
    }
    private fun rawText(o:JSONObject,key:String):String = o.optString(key).takeUnless { it == "null" }.orEmpty()
}
