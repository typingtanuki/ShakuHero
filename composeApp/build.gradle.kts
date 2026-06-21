import org.gradle.api.tasks.Copy
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.jetbrainsCompose)
  id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
  id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
  alias(libs.plugins.kotlin.serialization)
}

tasks.withType<Test> {
  testLogging {
    showStandardStreams = true
  }
}

ktlint {
  filter {
    exclude("**/build/**/*")
  }
}

kotlin {
  androidTarget {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_25)
    }
  }

  jvm("desktop") {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_25)
    }
  }
}

  sourceSets {
    val commonMain by getting {
      dependencies {
        implementation(compose.runtime)
        implementation(compose.foundation)
        implementation(compose.material)
        implementation(compose.ui)
        implementation(compose.components.resources)
        implementation(compose.materialIconsExtended)
        implementation(libs.filekit.compose)

        implementation(libs.koin.core)
        implementation(libs.koin.compose)
        implementation(libs.koin.compose.viewmodel)
        implementation(libs.androidx.datastore.preferences)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.kotlinx.coroutines.core)
      }
    }

    val jvmMain by creating {
      dependsOn(commonMain)
      dependencies {
        implementation("javazoom:jlayer:1.0.1")
      }
    }

    val commonTest by getting {
      dependencies {
        implementation(kotlin("test"))
      }
    }

    val androidMain by getting {
      dependencies {
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.appcompat)
        implementation(libs.androidx.core.ktx)
        implementation(libs.koin.android)
      }
    }

    val desktopMain by getting {
      dependsOn(jvmMain)
      dependencies {
        implementation(compose.desktop.currentOs)
        implementation(libs.kotlinx.coroutines.swing)
      }
    }
  }
}

android {
  compileSdk = 37
  namespace = "com.shaku.hero"

  sourceSets["main"].assets.srcDir("src/androidMain/assets")

  defaultConfig {
    applicationId = "com.shaku.hero"
    minSdk = 24
    targetSdk = 37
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

// Task to copy MIDI files
tasks.register<Copy>("copyMidiToAndroidAssets") {
  from("src/commonMain/resources/midi")
  into("src/androidMain/assets/midi")
}

// Task to copy logo to Android resources for use as app icon
tasks.register<Copy>("copyLogoToAndroidRes") {
  from("src/commonMain/resources/logo.png")
  into("src/androidMain/res/drawable")
}

// Task to copy logo to Compose Multiplatform resources
tasks.register<Copy>("copyLogoToComposeResources") {
  from("src/commonMain/resources/logo.png")
  into("src/commonMain/composeResources/drawable")
}

// Ensure the copies run before every build and fix implicit dependencies
tasks.named("preBuild") {
  dependsOn("copyMidiToAndroidAssets")
  dependsOn("copyLogoToAndroidRes")
  dependsOn("copyLogoToComposeResources")
}

// Fix Gradle warning about implicit dependency on logo copying
tasks.configureEach {
  if (name.startsWith("copyNonXmlValueResources")) {
    dependsOn("copyLogoToComposeResources")
  }
}

compose.desktop {
  application {
    mainClass = "com.shaku.hero.MainKt"

    nativeDistributions {
      targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
      packageName = "ShakuHero"
      packageVersion = "1.0.0"

      val logoFile = project.file("src/commonMain/resources/logo.png")
      linux {
        iconFile.set(logoFile)
      }
      windows {
        iconFile.set(logoFile)
      }
      macOS {
        iconFile.set(logoFile)
      }
    }
  }
}

tasks.register<JavaExec>("transcribe") {
  group = "application"
  description = "Run audio transcription CLI"
  dependsOn("compileKotlinDesktop")

  classpath =
    files(
      kotlin.targets["desktop"].compilations["main"].runtimeDependencyFiles,
      kotlin.targets["desktop"]
        .compilations["main"]
        .output.allOutputs,
    )
  mainClass.set("com.shaku.hero.cli.TranscribeCli")

  val argsList = mutableListOf<String>()
  val audioFile =
    project.findProperty("audioFile")?.toString()
      ?: project.findProperty("file")?.toString()
  if (!audioFile.isNullOrBlank()) {
    argsList.add(audioFile)
  }
  val bpm = project.findProperty("bpm")?.toString()
  if (!bpm.isNullOrBlank()) {
    argsList.add("--bpm")
    argsList.add(bpm)
  }
  val length = project.findProperty("length")?.toString()
  if (!length.isNullOrBlank()) {
    argsList.add("--length")
    argsList.add(length)
  }
  args = argsList
}
