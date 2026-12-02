package com.qzxy.lite

import android.content.Context

private object QzxyFeatureGraph {
    @Volatile private var container: AppContainer? = null

    fun get(context: Context): AppContainer = container ?: synchronized(this) {
        container ?: AppContainer(context.applicationContext).also { container = it }
    }
}

val Context.appContainer: AppContainer
    get() = QzxyFeatureGraph.get(applicationContext)
