# Dependencies

The project uses Kotlin Multiplatform with Android and JVM desktop targets. Versions are centralized in [`gradle/libs.versions.toml`](../../gradle/libs.versions.toml); build plugins and per-source-set dependency declarations are in the Gradle build files.

## Main libraries

| Dependency | Use in this project |
|---|---|
| Compose Multiplatform | Shared UI, layout, and resources. |
| Kotlin Coroutines and Flow | Asynchronous work and observable screen state. |
| kotlinx.serialization | Structured song and preference data. |
| ONNX Runtime | CPU inference for the desktop YAMNet audio-screening CLI. |
| Koin | Dependency injection across shared and platform code. |
| AndroidX DataStore | Android preference persistence. |
| FileKit | Platform file selection. |

The version catalog is the source of truth for exact versions. This page describes direct project dependencies, not the full transitive dependency tree. Audio input and output use the JVM Java Sound APIs and Android platform audio APIs rather than a shared cross-platform audio library.
