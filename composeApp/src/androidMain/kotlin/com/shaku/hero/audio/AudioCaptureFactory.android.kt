package com.shaku.hero.audio

import android.content.Context

/**
 * Android implementation of AudioCaptureFactory
 */
actual fun createAudioCapture(): AudioCapture {
    // Note: In a real app, you would get the Context from the Android environment
    // For now, we'll need to handle this differently since we don't have access to Context here
    // This is a placeholder that would need to be properly implemented in the actual app
    throw IllegalStateException("Android AudioCapture requires Context. Use the constructor directly.")
}

/**
 * Convenience function to create AndroidAudioCapture with Context
 */
fun createAndroidAudioCapture(context: Context): AudioCapture {
    return AndroidAudioCapture(context)
}
