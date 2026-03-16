# AGENTS.md

## Communication

* Use bullet points and very short explanations.
* Use as few words as possible.
* Never use full sentences in chat.

## Strategy

* **Context First**: Always search for existing patterns (`find_usages`, `code_search`) before implementing.
* **KMP Native**: Prefer `commonMain` implementation. Only use `expect/actual` when platform APIs are strictly necessary.
* **Audio Constraints**: Avoid memory allocations in the audio processing loop (e.g., `PitchDetector`).

## Source code

* Use Kotlin Coroutines and Flow for asynchronous data.
* Follow MVVM: Logic in `ViewModel`, state in `Compose UI`.
* **Never use Kotlin destructuring** (e.g. `val (a, b) = pair`). Access properties by name for safety.
* Write comments for complex logic; omit for self-explanatory code.

## Documentation

* Keep Diátaxis-based documentation (`docs/`) up to date.
* Update `architecture.md` if components change.

## Quality

* No "TBD", "TODO", or missing parts.
* Proper error handling (use `Result` or similar for expected failures).
* Resources must be closed (use `.use {}` or lifecycle-aware cleanup).

## Verification

* **Build**: `./gradlew assemble`
* **Tests**: `./gradlew desktoptest --no-daemon --rerun --info`
* If a test fails:
    * Spec change? Update test.
    * Regression? Fix code.

## Cost

* Tool use (reading, searching) is free.
* Chatting and writing code is expensive. Minimize output length.
