package com.shaku.hero.di

import com.shaku.hero.DesktopAudioCapture
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerJvm
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.JvmAppPreferences
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.JvmNotationSettingsRepository
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.NotationSettingsRepository
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module =
  module {
    single<AppPreferences> { JvmAppPreferences() }
    single<NotationSettingsRepository> { JvmNotationSettingsRepository() }
    single<MidiResourceReader> { JvmMidiResourceReader() }
    single<AudioCapture> { DesktopAudioCapture() }
    single<TonePlayer> { TonePlayerJvm() }
    single<AudioFileReader> { JvmAudioFileReader() }
  }
