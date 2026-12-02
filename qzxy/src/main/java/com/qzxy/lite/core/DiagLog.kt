package com.qzxy.lite.core

import com.qzxy.lite.BuildConfig
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Metadata-only diagnostic log; exports require an explicit user action. */
object DiagLog {

    private const val MAX_MEMORY_LINES = 1500
    private const val MAX_FILE_BYTES = 2L * 1024 * 1024
    private const val DIR_NAME = "qzxy/diag"
    private const val FILE_NAME = "qzxy-diag.log"

    private val timeFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.CHINA)

    private fun timestamp(): String = synchronized(timeFmt) { timeFmt.format(Date()) }

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    @Volatile private var appContext: Context? = null
    @Volatile private var enabled = false

    /** 是否已初始化（UI 用来决定要不要显示诊断入口）。 */
    val isEnabled: Boolean get() = enabled

    fun init(context: Context) {
        if (!BuildConfig.DIAG_LOG || enabled) return
        appContext = context.applicationContext
        enabled = true
        d("boot", "start")
    }

    fun d(tag: String, message: String) {
        if (!enabled) return
        writeLine("${timestamp()} ${DiagnosticPrivacy.event(tag, message)}")
    }

    /** Record bounded transport metadata only. */
    fun http(
        method: String,
        url: String,
        requestBody: String?,
        code: Int?,
        responseBody: String?,
        durationMs: Long,
    ) {
        if (!enabled) return
        // Persist only bounded transport metadata. URL and body values are discarded.
        writeLine("${timestamp()} [http] ${DiagnosticPrivacy.http(method, code, durationMs)}")
    }

    /** Raw text is suppressed entirely as a defense-in-depth compatibility entrypoint. */
    fun redact(text: String): String = DiagnosticPrivacy.redact(text)

    private fun logFile(context: Context): File =
        File(context.filesDir, "$DIR_NAME/$FILE_NAME").also { it.parentFile?.mkdirs() }

    @Synchronized
    private fun writeLine(line: String) {
        if (!enabled) return
        _lines.value = (_lines.value + line).takeLast(MAX_MEMORY_LINES)
        runCatching {
            val f = logFile(appContext ?: return@runCatching)
            if (f.length() > MAX_FILE_BYTES) f.writeText(line + "\n") else f.appendText(line + "\n")
        }
    }

    /** 当前完整日志文本（导出/分享用）。 */
    fun dump(): String = _lines.value.joinToString("\n")

    fun clear(context: Context) {
        _lines.value = emptyList()
        runCatching { logFile(context).delete() }
        d("diag", "log cleared")
    }

    /** API 29+: Downloads; older versions: private, sanitized FileProvider snapshot. */
    fun exportToDownloads(context: Context, userInitiated: Boolean = false): Uri? {
        if (!userInitiated) return null
        val content = dump().ifBlank { "（无日志）" }
        val name = "qzxy-diag-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())}.log"
        return runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = android.content.ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                try {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("Diagnostic export stream unavailable")
                    stream.use { it.write(content.toByteArray()) }
                    val published = android.content.ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    check(context.contentResolver.update(uri, published, null, null) == 1)
                    uri
                } catch (_: Exception) {
                    // This URI belongs only to the row inserted by this export attempt.
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    null
                }
            } else {
                val dir = File(context.filesDir, DIR_NAME).also { it.mkdirs() }
                val file = File.createTempFile("qzxy-export-", ".log", dir)
                file.writeText(content)
                FileProvider.getUriForFile(context, "${context.packageName}.qzxy.fileprovider", file)
            }
        }.getOrNull()
    }

    /** 把日志文件用系统分享面板发出去（微信/邮件等），方便用户回传。 */
    fun share(context: Context, userInitiated: Boolean = false) {
        if (!userInitiated) return
        runCatching {
            val dir = File(context.filesDir, DIR_NAME).also { it.mkdirs() }
            val file = File.createTempFile("qzxy-share-", ".log", dir)
            file.writeText(dump().ifBlank { "（无日志）" })
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.qzxy.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "qzxy-lite 诊断日志")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(send, "发送诊断日志").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

}
