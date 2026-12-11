package com.andaxin.core.chat

import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import android.content.Context
import androidx.compose.foundation.layout.padding
import com.andaxin.core.store.SessionStore

internal object BetaRealtimeChatFactory {
    const val available: Boolean = false

    fun initialize(context: Context) = Unit

    @Composable
    fun Screen(session: SessionStore, onBack: () -> Unit) {
        Scaffold { Text("实时聊天仅在 Beta 版本提供。", modifier = Modifier.padding(it)) }
    }
}
