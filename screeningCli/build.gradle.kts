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
  implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")

  testImplementation(kotlin("test"))
}

tasks.test {
  useJUnit()
}
