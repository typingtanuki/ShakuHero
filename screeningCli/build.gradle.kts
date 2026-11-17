plugins {
  alias(libs.plugins.kotlinJvm)
  alias(libs.plugins.ktlint)
}

kotlin {
  jvmToolchain(25)
}

dependencies {
  implementation(project(":composeApp"))
  implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")

  testImplementation(kotlin("test"))
}

tasks.test {
  useJUnit()
}
