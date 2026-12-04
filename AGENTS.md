# AGENTS.md

## Commands

### Build & Run
* **Full Build**: `./gradlew assemble`
* **Desktop App**: `./gradlew :composeApp:run`
* **Android App**: `./gradlew :androidApp:installDebug`

### Testing
* **All Tests**: `./gradlew :composeApp:desktopTest --no-daemon --rerun --info`
* **Single Test**: `./gradlew :composeApp:desktopTest --tests "com.shaku.hero.viewmodel.HeroViewModelTest"`
* **Verification**: Run tests after every change to critical logic (notation, pitch, audio).

### Linting & Formatting
* **Check Style**: `./gradlew ktlintCheck`
* **Fix Style**: `./gradlew ktlintFormat`
* **Conventions**: ktlint is enforced; 2-space indentation is standard.

## Work tracking and completion

- Before starting a unit of work, check `docs/tasks/roadmap.md`. Add the work there if it is not already tracked; keep the entry concise and scoped to the requested change.
- Do not remove an existing roadmap item until its work is complete. On completion, run the relevant tests, `./gradlew ktlintCheck`, and update the relevant documentation (including roadmap changes). Then remove the completed item from the roadmap and add a concise entry to the project's release notes, if a release-notes file exists; if none exists, create or use the project's established release-notes location.
- Do not commit unless the user asks. When explicitly asked, make the requested commit even if checks fail or cannot run; report exact outcomes and blockers, and never claim completion while required checks are failing or blocked.

## Strategy

### Context First
* Always search for existing patterns (`find_usages`, `code_search`) before implementing.
* Check `composeApp/src/commonMain/kotlin/com/shaku/hero/data/notation/` for notation logic patterns.
* Check `composeApp/src/commonMain/kotlin/com/shaku/hero/viewmodel/` for UI state patterns.

### Platform Target (KMP Native)
* Prefer `commonMain` implementation.
* Only use `koin` (and never `expect/actual`) when platform-specific APIs (e.g., AudioRecord, Midi) are strictly necessary.
* Current targets: `androidTarget`, `jvm("desktop")`.

### Audio Processing Constraints
* **Avoid Allocations**: Do not allocate memory (objects, lists, etc.) inside the audio processing loop (e.g., `PitchDetector.detectPitch`).
* **Performance**: Use primitive arrays where possible for sample data.
* **Cleanup**: Always release audio resources (Microphone, TonePlayer) in `onCleared()` or lifecycle-aware hooks.

## Source Code Guidelines

### Architecture (MVVM)
* **Logic**: Keep business and playback logic in `ViewModel`.
* **State**: Use `MutableStateFlow` in `ViewModel` and expose as `StateFlow`.
* **UI**: Keep `Compose UI` stateless or driven by `StateFlow`. Use `collectAsStateWithLifecycle` (or equivalent) in Composables.
* **DI**: Use Koin for dependency injection. Definitions are in `com.shaku.hero.di.Koin`.

### Kotlin Style
* **No Destructuring**: NEVER use Kotlin destructuring (e.g., `val (a, b) = pair`). Access properties by name (`pair.first`, `pair.second`) to prevent bugs when property order changes.
* **Imports**: Use explicit imports; NEVER use wildcard imports (`import com.shaku.*`). Sort imports alphabetically.
* **Naming**:
    * Classes/Objects: `PascalCase`.
    * Functions/Variables: `camelCase`.
    * UI States: `HeroUiState`, `TunerUiState`.
* **Flows**: Use `collectLatest` for preference updates to ensure only the most recent setting is applied.

### Error Handling
* Use `Result<T>` or custom result types for expected failures.
* Propagate error messages to the UI state via `errorTitle` and `errorMessage` fields.
* Handle exceptions in `CoroutineScope` using `try-catch` blocks, especially for MIDI/File I/O.

### Comments
* Add comments only for complex algorithms or "why" something is done.
* Omit comments for self-explanatory code (e.g., standard getters/setters).
* NEVER use comments to communicate with users or describe trivial changes.

## Project agent skills

- For documentation creation or restructuring, load `.agents/skills/diataxis-documentation/SKILL.md`.
- When asked to execute roadmap items, load `.agents/skills/roadmap-execution/SKILL.md` and follow the listed order. Repository instructions here take precedence, including the rule not to commit unless the user asks.

## Documentation

### Diátaxis and maintenance
* Treat `docs/index.md` as the documentation table of contents and keep README documentation links in sync with it.
* Classify new and moved content using [Diátaxis](https://diataxis.fr/):
    * `docs/tutorials/`: a guided, successful first learning experience.
    * `docs/how-tos/`: task-oriented steps for accomplishing a specific goal.
    * `docs/reference/`: factual descriptions of implemented UI, formats, rules, and limits.
    * `docs/explanations/`: context and reasoning about architecture or behavior.
* Before editing docs, inspect the relevant implementation and links/callers; code is the source of truth. Remove or merge superseded pages and fix every inbound link rather than leaving stale duplicate instructions.
* Do not claim a platform, feature, notation convention, file format, or behavior that is not implemented. Call out approximations and unverified real-instrument or school-specific behavior explicitly. Avoid release snapshots, TODOs, and future-feature promises in user documentation.
* Use Mermaid `C4Context`/`C4Container` diagrams in Markdown for system or architecture diagrams. Keep them consistent with the current module and platform boundaries; do not use hand-drawn ASCII architecture diagrams.
* Update `docs/explanations/architecture.md` when high-level components or data flows change, and update the relevant reference/how-to page whenever user-visible behavior or an input format changes.
* Check relative Markdown links and ensure docs remain reachable from `docs/index.md`. Documentation-only changes do not require app tests; run a Markdown/link check if the repository provides one, otherwise inspect changed links and rendered Mermaid syntax manually.

## Quality Standards

### Integrity
* No "TBD", "TODO", or missing implementations in submitted code.
* Ensure all resources (files, streams, audio) are closed using `.use {}` or explicit cleanup.
* Verify that new UI components follow the project's `Theme` (`com.shaku.hero.ui.theme`).

### Git Safety
* **Drafting**: Analyze all staged changes and draft a concise (1-2 sentences) commit message.
* **Focus**: Focus on "why" (the purpose) rather than "what" (the implementation details).
* **Secrets**: NEVER commit files containing secrets (.env, keys).

## Tool Usage Rules

### Path Construction
* ALWAYS use absolute paths for file system tools (`read`, `write`, `edit`).
* Resolve relative paths against the project root: `/home/tanuq/dev/shaku_hero/`.

### Parallelism
* Call tools in parallel when operations are independent (e.g., searching multiple directories).

### Verification Loop
1. Implement change.
2. Run relevant tests: `./gradlew :composeApp:desktopTest --tests "package.ClassName"`.
3. Run linting: `./gradlew ktlintCheck`.
4. Ensure build succeeds: `./gradlew assemble`.

## Project Context

* **Notation**: Supports Kinko, Chikuho, and Western notation. Logic is centralized in `NotationFactory`.
* **Pitch**: Pitch database is defined in `ShakuhachiPitchDatabase`. Supports different lengths (1.8, 1.6, etc.) and registers (Otsu, Kan, Dai-Kan).
* **MIDI**: Custom MIDI parser and converter to Shakuhachi notation.

(End of AGENTS.md)

<!-- BEGIN BEADS INTEGRATION v:1 profile:minimal hash:46cd31e7 -->
## Beads Issue Tracker

This project uses **bd (beads)** for issue tracking. Run `bd prime` to see full workflow context and commands.

### Quick Reference

```bash
bd ready              # Find available work
bd show <id>          # View issue details
bd update <id> --claim  # Claim work
bd close <id>         # Complete work
```

### Rules

- Use `bd` for ALL task tracking — do NOT use TodoWrite, TaskCreate, or markdown TODO lists
- Run `bd prime` for detailed command reference and session close protocol
- Use `bd remember` for persistent knowledge — do NOT use MEMORY.md files

**Architecture in one line:** issues live in a local Dolt DB; sync uses `refs/dolt/data` on your git remote; `.beads/issues.jsonl` is a passive export. See https://github.com/gastownhall/beads/blob/main/docs/core-concepts/sync-concepts.md for details and anti-patterns.

## Agent Context Profiles

The managed Beads block is task-tracking guidance, not permission to override repository, user, or orchestrator instructions.

- **Conservative (default)**: Use `bd` for task tracking. Do not run git commits, git pushes, or Dolt remote sync unless explicitly asked. At handoff, report changed files, validation, and suggested next commands.
- **Minimal**: Keep tool instruction files as pointers to `bd prime`; use the same conservative git policy unless active instructions say otherwise.
- **Team-maintainer**: Only when the repository explicitly opts in, agents may close beads, run quality gates, commit, and push as part of session close. A current "do not commit" or "do not push" instruction still wins.

## Session Completion

This protocol applies when ending a Beads implementation workflow. It is subordinate to explicit user, repository, and orchestrator instructions.

1. **File issues for remaining work** - Create beads for anything that needs follow-up
2. **Run quality gates** (if code changed) - Tests, linters, builds
3. **Update issue status** - Close finished work, update in-progress items
4. **Handle git/sync by active profile**:
   ```bash
   # Conservative/minimal/default: report status and proposed commands; wait for approval.
   git status

   # Team-maintainer opt-in only, unless current instructions forbid it:
   git pull --rebase
   bd dolt push
   git push
   git status
   ```
5. **Hand off** - Summarize changes, validation, issue status, and any blocked sync/commit/push step

**Critical rules:**
- Explicit user or orchestrator instructions override this Beads block.
- Do not commit or push without clear authority from the active profile or the current user request.
- If a required sync or push is blocked, stop and report the exact command and error.
<!-- END BEADS INTEGRATION -->

<!-- BEGIN BEADS CODEX SETUP: generated by bd setup codex -->
## Beads Issue Tracker

Use Beads (`bd`) for durable task tracking in repositories that include it. Use the `beads` skill at `.agents/skills/beads/SKILL.md` (project install) or `~/.agents/skills/beads/SKILL.md` (global install) for Beads workflow guidance, then use the `bd` CLI for issue operations.

### Quick Reference

```bash
bd ready                # Find available work
bd show <id>            # View issue details
bd update <id> --claim  # Claim work
bd close <id>           # Complete work
bd prime                # Refresh Beads context
```

### Rules

- Use `bd` for all task tracking; do not create markdown TODO lists.
- Run `bd prime` when Beads context is missing or stale. Codex 0.129.0+ can load Beads context automatically through native hooks; use `/hooks` to inspect or toggle them.
- Keep persistent project memory in Beads via `bd remember`; do not create ad hoc memory files.

**Architecture in one line:** issues live in a local Dolt DB; sync uses `refs/dolt/data` on your git remote; `.beads/issues.jsonl` is a passive export. See https://github.com/gastownhall/beads/blob/main/docs/core-concepts/sync-concepts.md for details and anti-patterns.
<!-- END BEADS CODEX SETUP -->

<!-- BEGIN SOURCE-WIKI MANAGED INSTRUCTIONS -->
## Source Wiki

Run `source-wiki init [technology ...]` to initialize the local database and replace its technology-hint list stored in Dolt; rerun it with the desired complete list, or with no names to clear the list. `typescript` and `java` enable their matching prime hints. Then run `source-wiki prime` before answering project questions. Use `source-wiki list` and `source-wiki read` to inspect pages. Manage page and section content only through `source-wiki add`, `update-page`, `delete`, `create-section`, `update-section`, and `delete-section`; read first and pass the current revision. Include a short description when creating or updating a page; ask for one if needed.

Run `source-wiki generate` to render all Source Wiki pages under `docs/` (Diátaxis folders: `tutorials/`, `how-tos/`, `reference/`, `explanations/`). Never directly create, edit, rename, or delete generated Markdown files or frontmatter. `source-wiki update [docs-directory]` imports Markdown with Source Wiki metadata. For metadata-free legacy documents, preview with `source-wiki update --legacy --dry-run [docs-directory]`, then apply with `source-wiki update --legacy [docs-directory]` only when the migration is explicitly requested. Update is never the normal authoring workflow.

Organize links in the root README under the four Diátaxis headings. The root README is for onboarding and navigation; keep each other page mono-thematic. For any folder `aaa` under `docs/` containing more than one Markdown page in its subtree, create the sibling `aaa.md` as a table of contents with links and short descriptions; put topic content in separate pages.
<!-- END SOURCE-WIKI MANAGED INSTRUCTIONS -->
