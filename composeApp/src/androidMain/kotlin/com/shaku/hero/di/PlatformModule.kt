package com.shaku.hero.di

import com.shaku.hero.audio.AndroidAnnotationAudioPlayer
import com.shaku.hero.audio.AndroidAudioCapture
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerAndroid
import com.shaku.hero.data.AndroidAnnotationDraftStorage
import com.shaku.hero.data.AndroidAppPreferences
import com.shaku.hero.data.AndroidAudioFileReader
import com.shaku.hero.data.AndroidBeginnerCourseProgressStorage
import com.shaku.hero.data.AndroidMidiExportService
import com.shaku.hero.data.AndroidMidiResourceReader
import com.shaku.hero.data.AndroidNotationImageExportService
import com.shaku.hero.data.AndroidNotationSettingsRepository
import com.shaku.hero.data.AndroidPerformanceTakeStorage
import com.shaku.hero.data.AndroidSavedSongStorage
import com.shaku.hero.data.AndroidSongShareService
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.BeginnerCourseProgressStorage
import com.shaku.hero.data.MidiExportService
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.NotationImageExportService
import com.shaku.hero.data.NotationSettingsRepository
import com.shaku.hero.data.PerformanceTakeStorage
import com.shaku.hero.data.SavedSongStorage
import com.shaku.hero.data.SongShareService
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module =
  module {
    single<AppPreferences> { AndroidAppPreferences(androidContext()) }
    single<NotationSettingsRepository> { AndroidNotationSettingsRepository(androidContext()) }
    single<SavedSongStorage> { AndroidSavedSongStorage(androidContext()) }
    single<BeginnerCourseProgressStorage> { AndroidBeginnerCourseProgressStorage(androidContext()) }
    single<PerformanceTakeStorage> { AndroidPerformanceTakeStorage(androidContext()) }
    single<AnnotationDraftStorage> { AndroidAnnotationDraftStorage(androidContext()) }
    single<NotationImageExportService> { AndroidNotationImageExportService(androidContext()) }
    single<MidiExportService> { AndroidMidiExportService(androidContext()) }
    single<SongShareService> { AndroidSongShareService(androidContext()) }
    single<MidiResourceReader> { AndroidMidiResourceReader(androidContext()) }
    single<AudioCapture> { AndroidAudioCapture(androidContext()) }
    single<TonePlayer> { TonePlayerAndroid() }
    single<AnnotationAudioPlayer> { AndroidAnnotationAudioPlayer(androidContext()) }
    single<AudioFileReader> { AndroidAudioFileReader(androidContext()) }
  }
