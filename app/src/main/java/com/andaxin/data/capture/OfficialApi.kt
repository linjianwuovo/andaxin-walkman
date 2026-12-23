package com.andaxin.data.capture

import org.json.JSONObject

/** 校方要求上报的客户端版本：始终伪装成官方安小信 2.0.5(79)，与 checkVersion 的 currentVersion 同源。 */
object OfficialClientVersion {
    const val NAME = "2.0.5"
    const val CODE = "79"
}

/** 保留的校园服务目录 / 版本检查 / 登录后版本上报接口。 */
class OfficialApi(private val school: School) {
    data class ServiceHit(
        val id: String,
        val name: String,
        val target: String,
        val icon: String,
        val jumpType: Int,
        val parentFlag: String,
    )

    /** 官方首页 getServiceList：服务目录，字段名与常用服务略有不同。 */
    suspend fun officialServices(): Result<List<ServiceHit>> = call(
        "$SC/homePage/getServiceList.do",
    ) { root ->
        School.objects(root).map { o ->
            ServiceHit(
                id = o.optString("serviceId"),
                name = o.optString("infoName").ifBlank { o.optString("name") },
                target = o.optString("sjdfwdz").ifBlank { o.optString("fwdz") },
                icon = o.optString("tpUrl"),
                jumpType = o.optInt("sfysfw", 0),
                parentFlag = o.optString("parentFlag"),
            )
        }
    }

    /** 官方启动计数：AXXFragment 每次刷新上报一次，结果只存本机。 */
    suspend fun arithmetic(): Result<Int> = call("${School.MAIN}/intell-service/tfidf/getArithmetic") { root ->
        root.optString("data", "1").toIntOrNull() ?: 1
    }

    /** checkServiceVersion 的 data 是字符串："0" 表示服务已下线，官方改跳服务指南。 */
    suspend fun checkServiceVersion(serviceId: String): Result<String> = call(
        "$SC/appService/checkServiceVersion.do", "serviceId" to serviceId,
    ) { root -> root.opt("data")?.toString().orEmpty() }

    /** 上报版本/设备信息。version 与 versionCode 固定用官方安小信 2.0.5(79)，不暴露本 App 的版本号。 */
    suspend fun updateUserVersion(
        systemType: String = "1",
        systemVersion: String = android.os.Build.VERSION.RELEASE,
        model: String = android.os.Build.MODEL,
    ): Result<Unit> = callUnit(
        "$SC/userLogin/updateUserVersion.do",
        "version" to OfficialClientVersion.NAME,
        "versionCode" to OfficialClientVersion.CODE,
        "systemType" to systemType,
        "systemVersion" to systemVersion,
        "model" to model,
    )

    private suspend fun <T> call(url: String, vararg fields: Pair<String, String>, parse: (JSONObject) -> T): Result<T> {
        val root = school.post(url, *fields).getOrElse { return Result.failure(it) }
        return runCatching { parse(root) }.recoverCatching { throw Exception("回来的结构不对：${it.message ?: "字段缺失"}") }
    }

    private suspend fun callUnit(url: String, vararg fields: Pair<String, String>): Result<Unit> {
        school.post(url, *fields).getOrElse { return Result.failure(it) }
        return Result.success(Unit)
    }

    private companion object {
        const val SC = School.SCPS
    }
}
