package com.shaku.hero

import android.content.Context

/**
 * Simple holder for Android application context
 * This should be initialized from the MainActivity when the app starts
 */
object AndroidContextHolder {
    private var context: Context? = null

    fun initialize(context: Context) {
        this.context = context.applicationContext
    }

    fun getContext(): Context {
        return context
            ?: throw IllegalStateException(
                "AndroidContextHolder not initialized. Call initialize() from your Application or Activity first.",
            )
    }

    fun isInitialized(): Boolean = context != null
}
