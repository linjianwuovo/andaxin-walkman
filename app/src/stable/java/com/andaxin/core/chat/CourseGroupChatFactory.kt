package com.andaxin.core.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Stable 版没有环信依赖，课程群聊只给占位说明。 */
internal object CourseGroupChatFactory {
    const val available: Boolean = false

    @Composable
    fun Screen(imGroupId: String, title: String, onBack: () -> Unit) {
        Scaffold { inner ->
            Column(
                Modifier.fillMaxSize().padding(inner).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                TextButton(onClick = onBack) { Text("返回") }
                Text(title.ifBlank { "课程群聊" }, style = MaterialTheme.typography.titleLarge)
                Text("群聊在 Beta 版提供，当前稳定版未接入环信。")
            }
        }
    }
}
