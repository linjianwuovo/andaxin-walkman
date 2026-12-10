package com.andaxin.core.chat

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.andaxin.core.store.SessionStore

internal object OfficialApiWorkbenchFactory {
    const val available: Boolean = false

    @Composable
    fun Screen(session: SessionStore, onBack: () -> Unit) {
        Scaffold { Text("Beta 接口工作台仅在 Beta 版本提供。", modifier = androidx.compose.ui.Modifier.padding(it)) }
    }
}
