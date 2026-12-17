import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
  alias(libs.plugins.androidApplication) apply false
  alias(libs.plugins.androidLibrary) apply false
  alias(libs.plugins.androidMultiplatformLibrary) apply false
  alias(libs.plugins.jetbrainsCompose) apply false
  alias(libs.plugins.kotlinMultiplatform) apply false
  alias(libs.plugins.kotlinJvm) apply false
  alias(libs.plugins.ktlint)
}

allprojects {
  plugins.withId("org.jlleitschuh.gradle.ktlint") {
    extensions.configure<KtlintExtension> {
      ignoreFailures.set(false)
      filter {
        exclude("**/build/**", "**/.gradle/**", "**/.kotlin/**")
      }
    }
  }
}

tasks.register("do_build") {
  group = "build"
  description = "Build Android release and host desktop packages and CLI distributions."
  dependsOn(
    ":androidApp:assembleRelease",
    ":composeApp:packageReleaseDistributionForCurrentOS",
    ":composeApp:cliJars",
    ":screeningCli:distZip",
  )
}

tasks.register("do_test") {
  group = "verification"
  description = "Run desktop, Android host and connected-device, and CLI tests."
  dependsOn(
    ":composeApp:desktopTest",
    ":composeApp:testAndroidHostTest",
    ":androidApp:test",
    ":androidApp:connectedDebugAndroidTest",
    ":screeningCli:test",
  )
}

tasks.register("do_lint") {
  group = "verification"
  description = "Run strict ktlint on all modules and Android lint on debug and release."
  dependsOn(
    ":ktlintCheck",
    ":composeApp:ktlintCheck",
    ":androidApp:ktlintCheck",
    ":screeningCli:ktlintCheck",
    ":androidApp:lintDebug",
    ":androidApp:lintRelease",
  )
}

// A single task graph can start independent work from later phases early.
val prBuild =
  tasks.register<GradleBuild>("prBuild") {
    buildName = "pr-build"
    setTasks(listOf(":do_build"))
  }

val prTest =
  tasks.register<GradleBuild>("prTest") {
    dependsOn(prBuild)
    buildName = "pr-test"
    setTasks(listOf(":do_test"))
  }

tasks.register<GradleBuild>("do_pr") {
  group = "verification"
  description = "Run do_build, do_test, then do_lint; stop on the first failure."
  dependsOn(prTest)
  buildName = "pr-lint"
  setTasks(listOf(":do_lint"))
}
