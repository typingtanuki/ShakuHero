import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.tasks.Copy

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.ktlint)
}

val bundledSongAssets = layout.buildDirectory.dir("generated/bundled-song-assets")

extensions.configure<ApplicationExtension> {
  namespace = "com.shaku.hero"
  sourceSets.getByName("main").assets.setSrcDirs(
    listOf(bundledSongAssets, project(":composeApp").layout.buildDirectory.dir("generated/got-annotation-audio")),
  )
  androidResources {
    noCompress += "wav"
  }
  compileSdk {
    version = release(37)
  }

  defaultConfig {
    applicationId = "com.shaku.hero"
    minSdk {
      version = release(24)
    }
    targetSdk {
      version = release(37)
    }
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    versionCode = 1
    versionName = "1.0.0"
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
      )
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
  }
}

dependencies {
  implementation(project(":composeApp"))
  implementation(libs.compose.foundation)
  implementation(libs.compose.material)
  implementation(libs.compose.ui)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.core.ktx)
  implementation(libs.koin.android)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation("androidx.test:runner:1.7.0")
}

tasks.register<Copy>("copyBundledSongCatalogToAndroidAssets") {
  dependsOn(":composeApp:generateBundledSongs")
  from(project(":composeApp").layout.buildDirectory.file("generated/bundled-songs/midi/bundled-songs.json")) {
    into("midi")
  }
  into(bundledSongAssets)
}

tasks.named("preBuild") {
  dependsOn(":composeApp:copyGotAnnotationAudio")
  dependsOn("copyBundledSongCatalogToAndroidAssets")
}
