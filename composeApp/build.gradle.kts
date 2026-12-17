import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.Sync
import org.gradle.jvm.tasks.Jar
import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.androidMultiplatformLibrary)
  alias(libs.plugins.jetbrainsCompose)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.ktlint)
  alias(libs.plugins.kotlin.serialization)
}

val sdkVersions = libs.versions.android
val screeningCliRuntime =
  configurations.create("screeningCliRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
  }

dependencies {
  add(screeningCliRuntime.name, libs.onnxruntime)
}

abstract class ProguardLibraryRules : DefaultTask() {
  @get:Classpath
  abstract val libraries: ConfigurableFileCollection

  @get:OutputFile
  abstract val outputFile: RegularFileProperty

  @TaskAction
  fun writeRules() {
    outputFile.get().asFile.writeText(
      libraries.joinToString(separator = "\n", postfix = "\n") { library ->
        "-libraryjars \"${library.invariantSeparatorsPath}\""
      },
    )
  }
}

val desktopProguardLibraries =
  tasks.register<ProguardLibraryRules>("writeDesktopProguardLibraryRules") {
    libraries.from(screeningCliRuntime)
    outputFile.set(layout.buildDirectory.file("generated/proguard/desktop-libraries.pro"))
  }

tasks.withType<Test> {
  testLogging {
    showStandardStreams = true
  }
}

kotlin {
  android {
    namespace = "com.shaku.hero.shared"
    compileSdk {
      version =
        release(sdkVersions.compileSdk.get().toInt()) {
          minorApiLevel = sdkVersions.compileSdkMinor.get().toInt()
        }
    }
    minSdk = sdkVersions.minSdk.get().toInt()
    withHostTest {}
    androidResources {
      enable = true
    }
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_25)
    }
  }

  compilerOptions {
    freeCompilerArgs.add("-Xexpect-actual-classes")
  }

  jvm("desktop") {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_25)
    }
  }

  sourceSets {
    getByName("commonMain") {
      dependencies {
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.material)
        implementation(libs.compose.ui)
        implementation(libs.compose.resources)
        implementation(libs.compose.icons.extended)
        implementation(libs.filekit.compose)

        implementation(libs.koin.core)
        implementation(libs.koin.compose)
        implementation(libs.koin.compose.viewmodel)
        implementation(libs.kotlinx.serialization.json)
        implementation(libs.kotlinx.coroutines.core)
      }
    }

    val jvmMain =
      create("jvmMain") {
        dependsOn(getByName("commonMain"))
        dependencies {
          implementation("javazoom:jlayer:1.0.1")
        }
      }

    getByName("commonTest") {
      dependencies {
        implementation(kotlin("test"))
      }
    }

    getByName("desktopTest") {
      dependencies {
        implementation(libs.compose.ui.test)
      }
    }

    getByName("androidMain") {
      dependencies {
        implementation(libs.androidx.datastore.preferences)
        implementation(libs.androidx.core.ktx)
        implementation(libs.koin.android)
      }
    }

    getByName("desktopMain") {
      dependsOn(jvmMain)
      dependencies {
        implementation(libs.kotlinx.coroutines.swing)
        compileOnly(libs.onnxruntime)
      }
    }
  }
}

tasks.register<Copy>("copyLogoToComposeResources") {
  from("src/commonMain/resources/logo.png")
  into("src/commonMain/composeResources/drawable")
}

tasks.configureEach {
  if (name.startsWith("copyNonXmlValueResources")) {
    dependsOn("copyLogoToComposeResources")
  }
}

compose.desktop {
  application {
    mainClass = "com.shaku.hero.MainKt"

    buildTypes.release.proguard {
      // ONNX is required to analyze the screening CLI classes, not to run the desktop app.
      configurationFiles.from(desktopProguardLibraries.flatMap { it.outputFile })
    }

    nativeDistributions {
      targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
      modules("jdk.security.auth")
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

val generatedBundledSongs = layout.buildDirectory.dir("generated/bundled-songs")

val generatedImportedNotationIndex = layout.buildDirectory.dir("generated/imported-notation-index")

tasks.register<JavaExec>("generateImportedNotationIndex") {
  group = "build"
  description = "Build a lightweight catalog for bundled text notation files"
  dependsOn("compileKotlinDesktop")
  val notationDirectory = layout.projectDirectory.dir("src/commonMain/resources/midi/import")
  val sourceNamesFile = layout.projectDirectory.file("imported-notation-source-names.json")
  inputs.dir(notationDirectory)
  inputs.file(sourceNamesFile)
  val desktopCompilation = kotlin.targets["desktop"].compilations["main"]
  classpath =
    files(
      desktopCompilation.runtimeDependencyFiles,
      layout.buildDirectory.dir("classes/kotlin/desktop/main"),
      layout.projectDirectory.dir("src/commonMain/resources"),
    )
  mainClass.set("com.shaku.hero.cli.GenerateImportedNotationIndexCli")
  val outputFile = generatedImportedNotationIndex.get().file("midi/imported-notation-index.json").asFile
  args(notationDirectory.asFile.absolutePath, outputFile.absolutePath, sourceNamesFile.asFile.absolutePath)
  outputs.file(outputFile)
}

tasks.register<JavaExec>("generateBundledSongs") {
  group = "build"
  description = "Convert bundled MIDI resources into the runtime song catalog"
  dependsOn("compileKotlinDesktop")
  inputs.dir(layout.projectDirectory.dir("src/commonMain/resources/midi"))
  val songMetadataFile = rootProject.file("shakuhachi_and_catalog_tunes_v2.csv")
  inputs.file(songMetadataFile)
  val desktopCompilation = kotlin.targets["desktop"].compilations["main"]
  classpath =
    files(
      desktopCompilation.runtimeDependencyFiles,
      layout.buildDirectory.dir("classes/kotlin/desktop/main"),
      layout.projectDirectory.dir("src/commonMain/resources"),
    )
  mainClass.set("com.shaku.hero.cli.GenerateBundledSongsCli")
  val outputFile = generatedBundledSongs.get().file("midi/bundled-songs.json").asFile
  args(outputFile.absolutePath, songMetadataFile.absolutePath)
  outputs.file(outputFile)
}

tasks.named<ProcessResources>("desktopProcessResources") {
  dependsOn("generateBundledSongs", "generateImportedNotationIndex")
  exclude("midi/*.mid")
  from(generatedBundledSongs)
  from(generatedImportedNotationIndex)
}

tasks.matching { it.name == "processAndroidMainJavaRes" }.configureEach {
  dependsOn("generateImportedNotationIndex")
  (this as Sync).exclude("midi/*.mid")
  from(generatedImportedNotationIndex)
}

tasks.register<JavaExec>("transcribe") {
  group = "application"
  description = "Convert desktop audio or MIDI files to shakuhachi notation"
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
  val notationOutputFile = project.findProperty("outputFile")?.toString()
  if (!audioFile.isNullOrBlank()) {
    argsList.add(audioFile)
    if (!notationOutputFile.isNullOrBlank()) {
      argsList.add(notationOutputFile)
    }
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
  val metadataOptions =
    listOf(
      "--school" to "school",
      "--song" to "song",
      "--song-japanese" to "songJapanese",
      "--history" to "history",
      "--catalog" to "catalog",
      "--century" to "century",
      "--artist" to "artist",
    )
  metadataOptions.forEach { option ->
    val value = project.findProperty(option.second)?.toString()
    if (!value.isNullOrBlank()) {
      argsList.add(option.first)
      argsList.add(value)
    }
  }

  if (project.findProperty("disableVolume")?.toString()?.toBoolean() == true) {
    argsList.add("--disable-volume")
  }

  if (project.findProperty("lossless")?.toString()?.toBoolean() == true) {
    argsList.add("--lossless")
  }

  if (project.findProperty("multiPass")?.toString()?.toBoolean() == true) {
    argsList.add("--multi-pass")
  }

  if (project.findProperty("continuousMelody")?.toString()?.toBoolean() == true) {
    argsList.add("--continuous-melody")
  }
  project.findProperty("audioPreparationProfile")?.toString()?.takeIf(String::isNotBlank)?.let { profile ->
    argsList.add("--audio-preparation")
    argsList.add(profile)
  }
  project.findProperty("audioChannelSelection")?.toString()?.takeIf(String::isNotBlank)?.let { selection ->
    argsList.add("--audio-channel")
    argsList.add(selection)
  }
  args = argsList
}

tasks.register<JavaExec>("cleanAudio") {
  group = "application"
  description = "Condition a local WAV/MP3 recording and write a cleaned mono WAV"
  dependsOn("compileKotlinDesktop")

  classpath =
    files(
      kotlin.targets["desktop"].compilations["main"].runtimeDependencyFiles,
      kotlin.targets["desktop"]
        .compilations["main"]
        .output.allOutputs,
    )
  mainClass.set("com.shaku.hero.cli.AudioCleaningCli")

  val audioFile = project.findProperty("audioFile")?.toString()
  val cleanedAudioFile = project.findProperty("cleanedAudioFile")?.toString()
  val audioChannelSelection = project.findProperty("audioChannelSelection")?.toString()
  args =
    listOfNotNull(
      audioFile?.takeIf(String::isNotBlank),
      cleanedAudioFile?.takeIf(String::isNotBlank),
    ) +
    listOfNotNull(
      audioChannelSelection?.takeIf(String::isNotBlank)?.let { "--audio-channel" },
      audioChannelSelection?.takeIf(String::isNotBlank),
    )
}

tasks.register<JavaExec>("screenAudio") {
  group = "application"
  description = "Screen local WAV/MP3 files with the generic prototype or an optional recording classifier"
  dependsOn("compileKotlinDesktop")

  classpath =
    files(
      kotlin.targets["desktop"].compilations["main"].runtimeDependencyFiles,
      kotlin.targets["desktop"]
        .compilations["main"]
        .output.allOutputs,
      screeningCliRuntime,
    )
  mainClass.set("com.shaku.hero.cli.ScreenAudioCli")

  val argsList = mutableListOf<String>()
  val screeningInput = project.findProperty("screeningInput")?.toString()
  if (!screeningInput.isNullOrBlank()) argsList.add(screeningInput)
  project.findProperty("screeningReport")?.toString()?.takeIf(String::isNotBlank)?.let {
    argsList.add("--output")
    argsList.add(it)
  }
  project.findProperty("screeningModel")?.toString()?.takeIf(String::isNotBlank)?.let {
    argsList.add("--model")
    argsList.add(it)
  }
  project.findProperty("screeningClassifierModel")?.toString()?.takeIf(String::isNotBlank)?.let {
    argsList.add("--classifier-model")
    argsList.add(it)
  }
  if (project.findProperty("screeningAssumeShakuhachiPresent")?.toString()?.toBoolean() == true) {
    argsList.add("--assume-shakuhachi-present")
  }
  project.findProperty("candidateThreshold")?.toString()?.takeIf(String::isNotBlank)?.let {
    argsList.add("--candidate-threshold")
    argsList.add(it)
  }
  project.findProperty("screeningFilter")?.toString()?.takeIf(String::isNotBlank)?.let {
    argsList.add("--filter")
    argsList.add(it)
  }
  args = argsList
}

tasks.register<JavaExec>("playNotation") {
  group = "application"
  description = "Replay a shakuhachi notation file through the desktop tone generator"
  dependsOn("compileKotlinDesktop")

  classpath =
    files(
      kotlin.targets["desktop"].compilations["main"].runtimeDependencyFiles,
      kotlin.targets["desktop"]
        .compilations["main"]
        .output.allOutputs,
    )
  mainClass.set("com.shaku.hero.cli.PlayNotationCli")

  val argsList = mutableListOf<String>()
  val notationFile = project.findProperty("notationFile")?.toString()
  if (!notationFile.isNullOrBlank()) argsList.add(notationFile)

  val length = project.findProperty("length")?.toString()
  if (!length.isNullOrBlank()) {
    argsList.add("--length")
    argsList.add(length)
  }
  if (project.findProperty("realistic")?.toString()?.toBoolean() == true) {
    argsList.add("--realistic")
  }
  args = argsList
}
tasks.register<JavaExec>("renderNotationPng") {
  group = "application"
  description = "Render a notation file as a PNG using a selected notation pattern"
  dependsOn("compileKotlinDesktop")

  classpath =
    files(
      kotlin.targets["desktop"].compilations["main"].runtimeDependencyFiles,
      kotlin.targets["desktop"]
        .compilations["main"]
        .output.allOutputs,
    )
  mainClass.set("com.shaku.hero.cli.RenderNotationPngCli")

  val argsList = mutableListOf<String>()
  val notationFile = project.findProperty("notationFile")?.toString()
  if (!notationFile.isNullOrBlank()) argsList.add(notationFile)

  val pattern = project.findProperty("pattern")?.toString()
  if (!pattern.isNullOrBlank()) argsList.add(pattern)

  val outputFile = project.findProperty("outputFile")?.toString()
  if (!outputFile.isNullOrBlank()) {
    argsList.add("--output")
    argsList.add(outputFile)
  }
  args = argsList
}

val desktopMainCompilation = kotlin.targets["desktop"].compilations["main"]

fun registerStandaloneCliJar(
  taskName: String,
  toolName: String,
  mainClassName: String,
) = tasks.register<Jar>(taskName) {
  group = "build"
  description = "Build a standalone $toolName CLI JAR"
  dependsOn("compileKotlinDesktop", "desktopProcessResources")
  archiveFileName.set("shaku-hero-$toolName-cli.jar")
  manifest {
    attributes["Main-Class"] = mainClassName
    attributes["Multi-Release"] = "true"
  }
  duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
  from(desktopMainCompilation.output.allOutputs)
  from(
    providers.provider {
      (desktopMainCompilation.runtimeDependencyFiles ?: files()).map { dependency ->
        if (dependency.isDirectory) dependency else zipTree(dependency)
      }
    },
  )
}

val standaloneCliJarTasks =
  listOf(
    registerStandaloneCliJar("transcribeCliJar", "transcribe", "com.shaku.hero.cli.TranscribeCli"),
    registerStandaloneCliJar("playNotationCliJar", "play-notation", "com.shaku.hero.cli.PlayNotationCli"),
    registerStandaloneCliJar("renderNotationPngCliJar", "render-notation-png", "com.shaku.hero.cli.RenderNotationPngCli"),
    registerStandaloneCliJar("screenAudioCliJar", "screen-audio", "com.shaku.hero.cli.ScreenAudioCli"),
    registerStandaloneCliJar("acousticEvidenceCliJar", "acoustic-evidence", "com.shaku.hero.cli.AcousticEvidenceCli"),
    registerStandaloneCliJar("syntheticPhraseCliJar", "synthetic-phrase", "com.shaku.hero.cli.SyntheticPhraseCli"),
  )

tasks.named<Jar>("screenAudioCliJar") {
  from(providers.provider { screeningCliRuntime.map { dependency -> zipTree(dependency) } })
}

tasks.register("cliJars") {
  group = "build"
  description = "Build standalone JARs for the desktop CLI tools"
  dependsOn(standaloneCliJarTasks)
}
