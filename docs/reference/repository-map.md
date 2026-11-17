---

id: "repository-map"
title: "Repository map"
revision: 5
trailingNewlines: 0
description: "Maps repository roots, source sets, and specialized desktop tools to their current responsibilities."
quadrant: reference
---

# Repository map

## Root directories and build files

- `androidApp/` is the Android application host, including the manifest, launcher activity, and Android-specific application configuration.
- `composeApp/` is the Kotlin Multiplatform app module. It contains shared UI, ViewModels, domain/data code, audio abstractions, resources, and tests, plus Android and JVM adapters.
- `gradle/` contains the Gradle wrapper and version catalog; root Gradle files configure the project and included modules.
- `docs/` contains user and contributor documentation, the project index, roadmap, release notes, and detailed task scopes.
- `media/` contains bundled media assets used by the application or its documentation.

## Compose app source sets

- `composeApp/src/commonMain/` contains shared Compose screens and components, ViewModels, notation and pitch logic, data models, and service interfaces.
- `composeApp/src/commonTest/` contains tests that exercise common behavior without a platform runtime.
- `composeApp/src/androidMain/` contains Android navigation, dependency bindings, audio implementations, and Android storage/file adapters.
- `composeApp/src/jvmMain/` contains the desktop entry point and JVM implementations of audio, preferences, resource loading, and storage adapters.
- `composeApp/src/desktopTest/` contains tests for JVM-specific implementations. Android-specific instrumentation tests live under `composeApp/src/androidTest/` when present.

Shared business logic should normally live in `commonMain`; platform source sets implement interfaces where operating-system APIs are required. The Android host depends on `composeApp`; the desktop target is built from the same shared module with JVM-specific implementations.
