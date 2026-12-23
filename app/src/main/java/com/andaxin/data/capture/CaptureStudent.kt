package com.andaxin.data.capture

import com.andaxin.data.brief.BriefDetail
import com.andaxin.data.brief.BriefRow
import com.andaxin.data.brief.DetailSource
import com.andaxin.data.brief.Flag
import com.andaxin.data.brief.ListSource
import com.andaxin.core.store.SessionStore
import org.json.JSONArray
import org.json.JSONObject

/*
 * 劳动教育工时 与 节假日离返校登记。
 *
 * 这两块以前界面上摆的是**编出来的两行**（"校园清扫 已认定 2.0 小时"、"国庆假期 已登记"），
 * 看着像接上了，其实一条报文都没有 —— 那是最坏的一种"完成"。
 *
 * 【取证 · ③ 目标 App 发出、被我们自己抓到的请求 + ② 我今天拿活 token 原样重发验成的响应】
 * 两条请求都在 `lxtmp/login.flow` 里，当时回的是 `{"flag":false,"result":"非法访问"}` ——
 * **那不是报文错了，是抓包抓在了会话最前面那一段，token 还没落地**。
 * 10-20 上午我把同两份请求体原样重发（只换 token），两条一起回 `flag:true`：
 *
 * - `POST ldjy.aiit.edu.cn/anXiaoXin/queryPersonalTimesTotal.do`
 *   → `data.data{voluntaryTimes, summerTimes, laborTimes, otherTimes, socialTimes}`，
 *   五个都是**字符串**（实样全是 "0"），身份走表单那套原生字段。
 * - `POST fdygl.aiit.edu.cn/app/holiday/getRegistrationPage`，JSON `{"studentId":…,"pageNum":1}`
 *   → `{code:"0", flag:true, rows:[], total:0}` —— 接口通，那次是真的没登记。
 *   身份在**请求头**（`accessToken/userCode/userType/xh`，`role/roleId` 学生端空串），见 `School.postJson`。
 *
 * 【今天又撞出来的一条】`ldjy` 这一族**挑身份形状**，跟 ywlz 一样要 H5 那五个键
 * （`accessToken` 驼峰 + `_userCode` + `_userType` + `userCode` + `xh`）。
 * 10-20 12:2x 我按原生那套（`access_token` + `appId` + `_userName` + `userId`）从 PC 发，
 * 回 `{"flag":false,"result":"非法访问"}`；换成 H5 五键立刻 `flag:true`。
 * 单给 `accessToken` + `studentCode` 也不行 —— 是**那一整组**在验，不是某一个键。
 * 所以这里走 `postH5`，不是 `post`。
 *
 * 一条排雷记录：`queryPersonalTimesTotal.do` 原始请求体里 `userCode`、`xh`、`accessToken`
 * **各出现两次**（跟成绩那一发"同键被清空"那个坑一个形状）。我原样发一遍、去重再发一遍，
 * **两遍结果一模一样** —— 所以这一族不因重复键清空，别把成绩的结论往外推。
 */

/** 服务端只给英文字段名，一个中文都没给。 */
private val LABOR_LABELS = listOf(
    "voluntaryTimes" to "志愿服务",
    "summerTimes" to "暑期社会实践",
    "socialTimes" to "社会实践",
    "laborTimes" to "劳动教育",
    "otherTimes" to "其他",
)

private const val LDJY = "https://ldjy.aiit.edu.cn"

/**
 * 五类工时。
 *
 * 中文名是我按字段名翻的（voluntary/summer/social/labor/other），**服务端没给过显示名**。
 * 所以每一行副标题把原始字段名一起摆出来 —— 万一我把 summer 和 social 翻反了，
 * 他一眼能看出来，不会被我的中文骗过去。
 */
class CaptureLabor(private val school: School) : ListSource {

    override suspend fun rows(): Result<List<BriefRow>> = fetch(school).mapCatching { d ->
        LABOR_LABELS.map { (key, cn) ->
            val hours = d.optString(key, "0")
            BriefRow(
                id = key,
                title = cn,
                right = "$hours 小时",
                flag = if ((hours.toDoubleOrNull() ?: 0.0) > 0.0) Flag.Ok else Flag.None,
            )
        }
    }

    /** 列表和详情共用同一发 —— 这一族没有分项接口，整份就是那五个数。 */
    internal companion object {
        suspend fun fetch(school: School): Result<JSONObject> {
            val id = school.userCode()
            return school
                .postH5("$LDJY/anXiaoXin/queryPersonalTimesTotal.do", "studentCode" to id)
                .mapCatching { root ->
                    root.optJSONObject("data")?.optJSONObject("data") ?: throw serverReason(root)
                }
        }
    }
}

class CaptureLaborDetail(private val school: School) : DetailSource {

    override suspend fun detail(id: String): Result<BriefDetail> =
        CaptureLabor.fetch(school).mapCatching { d ->
            BriefDetail(
                title = LABOR_LABELS.toMap()[id] ?: id,
                fields = listOf(
                    "已认定" to d.optString(id, "0") + " 小时",
                ),
            )
        }
}

/**
 * 假期离返校登记。
 *
 * 字段来自 H5 列表源码：进行中行有 id/registrationType/name/schoolYear/registerEndDate/returnEndTime，
 * 历史行有 holidayId/xh/holidayName/startDate/returnStartDate。
 * 行 id 用 URL-safe Base64 编码成单段路由参数，解码后交给详情/表单页。
 */
internal data class HolidayListItem(val kind:String,val id:String,val type:String,val title:String,val sub:String,val fields:List<Pair<String,String>>)
internal fun encodeHolidayItem(item:HolidayListItem):String {
 val fields=JSONArray().apply{item.fields.forEach{put(JSONObject().put("name",it.first).put("value",it.second))}}
 val o=JSONObject().put("kind",item.kind).put("id",item.id).put("type",item.type).put("title",item.title).put("sub",item.sub).put("fields",fields)
 return android.util.Base64.encodeToString(o.toString().toByteArray(Charsets.UTF_8),android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
}
private fun holidayText(o:JSONObject,key:String):String=o.optString(key).trim().takeUnless{it.isBlank()||it=="null"}.orEmpty()

internal fun decodeHolidayItem(encoded:String):HolidayListItem?=runCatching{
 val o=JSONObject(String(android.util.Base64.decode(encoded,android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING),Charsets.UTF_8));val a=o.optJSONArray("fields")?:JSONArray()
 HolidayListItem(o.optString("kind"),o.optString("id"),o.optString("type"),o.optString("title"),o.optString("sub"),(0 until a.length()).mapNotNull{i->a.optJSONObject(i)?.let{it.optString("name") to it.optString("value")}})
}.getOrNull()

class CaptureHoliday(private val school:School,private val session:SessionStore):ListSource {
 internal val cache=LinkedHashMap<String,BriefDetail>()
 override suspend fun rows():Result<List<BriefRow>> = runCatching {
  val student=session.identity()?.userCode.orEmpty()
  val active=school.postJson("${School.FDYGL}/app/holiday/getRegistrationPage",JSONObject().put("studentId",student).put("pageNum",1)).getOrThrow()
  val history=school.postJson("${School.FDYGL}/app/holiday/historicalRegistrationPage",JSONObject().put("studentId",student).put("pageNum",1)).getOrThrow()
  fun rows(root:JSONObject)=root.optJSONArray("rows")?:root.optJSONObject("data")?.optJSONArray("rows")?:JSONArray()
  val items=mutableListOf<HolidayListItem>();val a=rows(active)
  for(i in 0 until a.length()){val o=a.optJSONObject(i)?:continue;val id=holidayText(o,"id");if(id.isBlank())continue;val type=holidayText(o,"registrationType");val name=holidayText(o,"name").ifBlank{"假期登记"};val year=holidayText(o,"schoolYear");val title=if(year.isBlank())name else "${year}年 ${name}";val mode=if(type=="0")"去向登记" else "返校登记";val end=if(type=="0")holidayText(o,"registerEndDate") else holidayText(o,"returnEndTime");val fields=listOf("登记类型" to mode,"学年" to year,"截止时间" to end).filter{it.second.isNotBlank()};items+=HolidayListItem("active",id,type,title,if(end.isBlank())"" else "截止 $end",fields)}
  val h=rows(history)
  for(i in 0 until h.length()){val o=h.optJSONObject(i)?:continue;val id=holidayText(o,"holidayId");if(id.isBlank())continue;val baseName=holidayText(o,"holidayName").ifBlank{"历史假期登记"};val title=if(baseName.endsWith("登记"))baseName else "${baseName}登记";val start=holidayText(o,"startDate").ifBlank{"--"};val ret=holidayText(o,"returnStartDate").ifBlank{"--"};val xh=holidayText(o,"xh");val fields=listOf("去向登记时间" to start,"返校登记时间" to ret,"学号" to xh).filter{it.second.isNotBlank()};items+=HolidayListItem("history",id,"",title,"去向 $start · 返校 $ret",fields)}
  cache.clear();items.map{item->val key=encodeHolidayItem(item);cache[key]=BriefDetail(item.title,fields=item.fields);BriefRow(key,item.title,item.sub,right=if(item.kind=="history")"历史登记" else if(item.type=="0")"去向登记" else "返校登记",flag=Flag.None)}
 }
 internal suspend fun detail(id:String):Result<BriefDetail> = cache[id]?.let{Result.success(it)}?:runCatching{decodeHolidayItem(id)?.let{BriefDetail(it.title,fields=it.fields)}?:error("无法识别假期登记") }
}
class CaptureHolidayDetail(private val cap:CaptureHoliday):DetailSource {override suspend fun detail(id:String):Result<BriefDetail> = cap.detail(id)}

/** 校方给的那句失败原因原样抛出去，不自己编一句。 */
private fun serverReason(root: JSONObject): Exception =
    Exception(
        root.optString("msg")
            .ifBlank { root.optString("result") }
            .ifBlank { "校方说没通过" },
    )
