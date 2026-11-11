package com.shaku.hero.di

import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.ExpectedNoteDetector
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.YinPitchDetector
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.PrintedScoreImportService
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.viewmodel.AnnotationViewModel
import com.shaku.hero.viewmodel.BeginnerCourseViewModel
import com.shaku.hero.viewmodel.ChallengeViewModel
import com.shaku.hero.viewmodel.HeroViewModel
import com.shaku.hero.viewmodel.SettingsViewModel
import com.shaku.hero.viewmodel.TunerViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

fun initKoin(appDeclaration: KoinAppDeclaration = {}) =
  startKoin {
    appDeclaration()
    modules(commonModule, platformModule())
  }

val commonModule =
  module {
    singleOf(::MidiParser)
    single { MidiShakuConverter(get(), ShakuhachiLength.L_1_8) }
    singleOf(::ShakuhachiSongDatabase)
    singleOf(::PrintedScoreImportService)
    single<ExpectedNoteDetector> { GoertzelNoteDetector() }
    single<PitchDetector> { YinPitchDetector() }
    factory {
      HeroViewModel(
        get(),
        get(),
        get(),
        get(),
        get(),
        get(),
        get(),
        get(),
        getOrNull<TonePlayer>(),
        performanceTakeStorage = getOrNull(),
      )
    }
    factory { ChallengeViewModel(get(), get(), get(), get(), get(), get(), get(), get(), getOrNull<TonePlayer>()) }
    factory { TunerViewModel(get(), get(), get()) }
    factory { SettingsViewModel(get()) }
    factory { BeginnerCourseViewModel(get()) }
    factory { AnnotationViewModel(get(), getOrNull<AnnotationAudioPlayer>()) }
  }

expect fun platformModule(): Module
