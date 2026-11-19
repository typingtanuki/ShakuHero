package com.shaku.hero.di

import com.shaku.hero.DesktopAudioCapture
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.AnnotationAudioPlayerJvm
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerJvm
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.BeginnerCourseProgressStorage
import com.shaku.hero.data.JvmAnnotationDraftStorage
import com.shaku.hero.data.JvmAppPreferences
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmBeginnerCourseProgressStorage
import com.shaku.hero.data.JvmMidiExportService
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.JvmNotationImageExportService
import com.shaku.hero.data.JvmNotationSettingsRepository
import com.shaku.hero.data.JvmPerformanceTakeStorage
import com.shaku.hero.data.JvmSavedSongStorage
import com.shaku.hero.data.JvmSongShareService
import com.shaku.hero.data.MidiExportService
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.NotationImageExportService
import com.shaku.hero.data.NotationSettingsRepository
import com.shaku.hero.data.PerformanceTakeStorage
import com.shaku.hero.data.SavedSongStorage
import com.shaku.hero.data.SongShareService
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module =
  module {
    single<AppPreferences> { JvmAppPreferences() }
    single<NotationSettingsRepository> { JvmNotationSettingsRepository() }
    single<SavedSongStorage> { JvmSavedSongStorage() }
    single<BeginnerCourseProgressStorage> { JvmBeginnerCourseProgressStorage() }
    single<AnnotationDraftStorage> { JvmAnnotationDraftStorage() }
    single<PerformanceTakeStorage> { JvmPerformanceTakeStorage() }
    single<NotationImageExportService> { JvmNotationImageExportService() }
    single<MidiExportService> { JvmMidiExportService() }
    single<SongShareService> { JvmSongShareService() }
    single<MidiResourceReader> { JvmMidiResourceReader() }
    single<AudioCapture> { DesktopAudioCapture() }
    single<TonePlayer> { TonePlayerJvm() }
    single<AnnotationAudioPlayer> { AnnotationAudioPlayerJvm() }
    single<AudioFileReader> { JvmAudioFileReader() }
  }
