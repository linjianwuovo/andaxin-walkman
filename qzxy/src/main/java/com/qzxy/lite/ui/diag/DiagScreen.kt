package com.qzxy.lite.ui.diag

import com.qzxy.lite.ui.style.*

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qzxy.lite.core.DiagLog

/**
 * 诊断日志查看/导出弹窗（仅 diag 构建显示入口）。
 * 保留导出与分享操作；仅由用户点击生成当前会话的元数据快照。
 */
@Composable
fun DiagLogDialog(onDismiss: () -> Unit, visible: Boolean = true) {
    val context = LocalContext.current
    val lines by DiagLog.lines.collectAsState()

    val exportLog: () -> Unit = {
        val ok = DiagLog.exportToDownloads(context, userInitiated = true) != null
        Toast.makeText(
            context,
            if (!ok) "导出失败" else if (android.os.Build.VERSION.SDK_INT >= 29) "已导出到 Downloads 目录" else "已生成应用内快照，可点击分享发送",
            Toast.LENGTH_LONG,
        ).show()
    }
    QzAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        actions = listOf(
            QzDialogAction(label = "导出", onClick = exportLog),
            QzDialogAction(label = "分享", onClick = { DiagLog.share(context, userInitiated = true) }),
            QzDialogAction(label = "清空", onClick = {
                DiagLog.clear(context)
                Toast.makeText(context, "已清空", Toast.LENGTH_SHORT).show()
            }),
            QzDialogAction(label = "关闭", onClick = onDismiss, dismissive = true),
        ),
        title = { Text("诊断日志（${lines.size} 条）") },
        text = {
            Column(Modifier.heightIn(max = 420.dp)) {
                Text(
                    "仅记录事件、HTTP 方法、状态码与耗时，不记录请求参数、响应正文或错误详情。" +
                        "仅在点击导出或分享时生成当前会话快照。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(lines) { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                    if (lines.isEmpty()) {
                        item { Text("暂无日志", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QzButton(onClick = exportLog) { Text("导出") }
                QzButton(onClick = { DiagLog.share(context, userInitiated = true) }) { Text("分享") }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QzButton(onClick = {
                    DiagLog.clear(context)
                    Toast.makeText(context, "已清空", Toast.LENGTH_SHORT).show()
                }) { Text("清空") }
                QzButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}