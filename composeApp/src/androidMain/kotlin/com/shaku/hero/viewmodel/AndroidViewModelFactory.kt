package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModelProvider
import com.shaku.hero.audio.AudioCapture

/**
 * Factory for creating ViewModels with audio capture dependency
 */
class AndroidViewModelFactory(private val audioCapture: AudioCapture) : ViewModelProvider.Factory {
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HeroViewModel::class.java) -> {
                @Suppress("UNCHECKED_CAST")
                HeroViewModel(audioCapture) as T
            }
            modelClass.isAssignableFrom(TunerViewModel::class.java) -> {
                @Suppress("UNCHECKED_CAST")
                TunerViewModel(audioCapture) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
