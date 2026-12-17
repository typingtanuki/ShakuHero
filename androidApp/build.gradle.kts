import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.tasks.Copy

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.ktlint)
}

val bundledSongAssets = layout.buildDirectory.dir("generated/bundled-song-assets")
val sdkVersions = libs.versions.android

extensions.configure<ApplicationExtension> {
  namespace = "com.shaku.hero"
  sourceSets.getByName("main").assets.setSrcDirs(
    listOf(bundledSongAssets),
  )
  compileSdk {
    version =
      release(sdkVersions.compileSdk.get().toInt()) {
        minorApiLevel = sdkVersions.compileSdkMinor.get().toInt()
      }
  }

  defaultConfig {
    applicationId = "com.shaku.hero"
    minSdk {
      version = release(sdkVersions.minSdk.get().toInt())
    }
    targetSdk {
      version = release(sdkVersions.targetSdk.get().toInt())
    }
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    versionCode = 1
    versionName = "1.0"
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

  lint {
    abortOnError = true
    warningsAsErrors = true
    checkDependencies = true
    checkTestSources = true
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
  androidTestImplementation(libs.androidx.test.runner)
}

tasks.register<Copy>("copyBundledSongCatalogToAndroidAssets") {
  dependsOn(":composeApp:generateBundledSongs")
  from(project(":composeApp").layout.buildDirectory.file("generated/bundled-songs/midi/bundled-songs.json")) {
    into("midi")
  }
  into(bundledSongAssets)
}

tasks.named("preBuild") {
  dependsOn("copyBundledSongCatalogToAndroidAssets")
}
