package com.shaku.hero.di

import com.shaku.hero.DesktopAudioCapture
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerJvm
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.BeginnerCourseProgressStorage
import com.shaku.hero.data.JvmAppPreferences
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmBeginnerCourseProgressStorage
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.JvmNotationSettingsRepository
import com.shaku.hero.data.JvmPerformanceTakeStorage
import com.shaku.hero.data.JvmPracticeHistoryStorage
import com.shaku.hero.data.JvmPrintedScoreOcr
import com.shaku.hero.data.JvmSavedSongStorage
import com.shaku.hero.data.JvmScoreImageStorage
import com.shaku.hero.data.JvmSongShareService
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.NotationSettingsRepository
import com.shaku.hero.data.PerformanceTakeStorage
import com.shaku.hero.data.PracticeHistoryStorage
import com.shaku.hero.data.PrintedScoreOcr
import com.shaku.hero.data.SavedSongStorage
import com.shaku.hero.data.ScoreImageStorage
import com.shaku.hero.data.SongShareService
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module =
  module {
    single<AppPreferences> { JvmAppPreferences() }
    single<NotationSettingsRepository> { JvmNotationSettingsRepository() }
    single<SavedSongStorage> { JvmSavedSongStorage() }
    single<PracticeHistoryStorage> { JvmPracticeHistoryStorage() }
    single<BeginnerCourseProgressStorage> { JvmBeginnerCourseProgressStorage() }
    single<PerformanceTakeStorage> { JvmPerformanceTakeStorage() }
    single<SongShareService> { JvmSongShareService() }
    single<MidiResourceReader> { JvmMidiResourceReader() }
    single<AudioCapture> { DesktopAudioCapture() }
    single<TonePlayer> { TonePlayerJvm() }
    single<AudioFileReader> { JvmAudioFileReader() }
    single<PrintedScoreOcr> { JvmPrintedScoreOcr() }
    single<ScoreImageStorage> { JvmScoreImageStorage() }
  }
