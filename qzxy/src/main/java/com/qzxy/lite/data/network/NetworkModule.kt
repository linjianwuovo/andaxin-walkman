package com.qzxy.lite.data.network

import com.qzxy.lite.core.ApiConstants
import com.qzxy.lite.data.session.Session
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 会话失效拦截器：仅对 v3-api 的响应生效（wfwapi 不认 v3 会话，其 errorCode=8 不应清掉本地会话）。
 * 响应体出现 errorCode=8 时回调 onExpired（清会话 → UI 跳登录）。
 */
class SessionExpiredInterceptor(
    private val onExpired: () -> Unit,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.isSuccessful && request.url.host == SESSION_HOST) {
            runCatching {
                val text = response.peekBody(16 * 1024).string()
                if (ERROR_CODE_8.containsMatchIn(text)) onExpired()
            }
        }
        return response
    }

    private companion object {
        const val SESSION_HOST = "v3-api.china-qzxy.cn"
        // 精确匹配 errorCode":8，避免误伤 80/81 等数值。
        val ERROR_CODE_8 = Regex("\"errorCode\"\\s*:\\s*8(?![0-9])")
    }
}

/** Diagnostic builds record only method, origin, status and elapsed time. */
class DiagHttpInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        val response = chain.proceed(request)
        com.qzxy.lite.core.DiagLog.http(
            method = request.method,
            url = request.url.scheme + "://" + request.url.host,
            requestBody = null,
            code = response.code,
            responseBody = null,
            durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
        )
        return response
    }
}

/**
 * 网络层装配：统一超时（连接 10s / 读取 30s）、公共参数拦截器、kotlinx-serialization 转换器。
 */
object NetworkModule {

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    fun okHttp(
        sessionResolver: (host: String) -> Session?,
        diag: Boolean = false,
        onSessionExpired: () -> Unit = {},
    ): OkHttpClient =
        QzxyRequestPolicy.newClientBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(CommonParamsInterceptor(sessionResolver, json))
            .addInterceptor(SessionExpiredInterceptor(onSessionExpired))
            .apply {
                if (diag) addInterceptor(DiagHttpInterceptor())
            }
            .build()

    fun retrofit(client: OkHttpClient, baseUrl: String = ApiConstants.WFW_API): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(
                json.asConverterFactory("application/json; charset=utf-8".toMediaType())
            )
            .build()
}
