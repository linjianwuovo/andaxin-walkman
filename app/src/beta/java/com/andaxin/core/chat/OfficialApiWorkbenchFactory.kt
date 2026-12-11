package com.andaxin.core.chat

import androidx.compose.runtime.Composable
import com.andaxin.core.store.SessionStore

internal object OfficialApiWorkbenchFactory {
    const val available: Boolean = true

    @Composable
    fun Screen(session: SessionStore, onBack: () -> Unit) {
        OfficialApiWorkbench.Screen(session, onBack)
    }
}
