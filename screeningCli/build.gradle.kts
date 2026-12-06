plugins {
  alias(libs.plugins.kotlinJvm)
  alias(libs.plugins.ktlint)
  application
}

application {
  mainClass.set("com.shaku.hero.screening.ScreeningCli")
}

kotlin {
  jvmToolchain(25)
}

dependencies {
  implementation(project(":composeApp"))
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.onnxruntime)

  testImplementation(kotlin("test"))

  modules {
    // JetBrains publishes forwarding jars with the same filenames as the AndroidX implementations.
    module("org.jetbrains.compose.runtime:runtime-desktop") {
      replacedBy("androidx.compose.runtime:runtime-desktop")
    }
    module("org.jetbrains.compose.runtime:runtime-saveable-desktop") {
      replacedBy("androidx.compose.runtime:runtime-saveable-desktop")
    }
  }
}

tasks.test {
  useJUnit()
}
