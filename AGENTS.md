# ZoneCapture - AGENTS.md

Repo-specific contract for **ZoneCapture**. Workspace rules in [../AGENTS.md](../AGENTS.md) also apply.

## Identity
- **Package ID:** `com.happypuppy.zonecapture` (`cicd/apps.json` alias: `zonecapture`)
- **Stack:** libGDX (Kotlin, JVM 17); `minSdk = 31`, `compileSdk = 36`, `targetSdk = 36`; `portrait` (`ExtendViewport(540f, 960f)`); zero `INTERNET` permission

## Architecture & Invariants
- `core/` (`ZoneGrid`, `ZoneFillAlgorithm`, `ZoneSimulation`, `ZoneCaptureEngine`, `CollisionDetection`, `EnemySpawner`, `EnemyUpdater`, `PlayerController`, `GameModels`) and `ui/StartupSplashController.kt` MUST have zero `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests run deterministically.
- `render/` (`ZoneSprites`, `BoardRenderer`, `BoardLayout`, `SectorTheme`), `input/` (`GameInputController`), `audio/` (`AudioContracts`), `ui/` (`UiContracts`, `UiLayoutGeometry`), and `data/` (`GameRepository`, `GameSettings`) isolate platform drivers (`AndroidHapticDriver`, `AndroidPreferencesStore`).
- Preserve core gameplay invariants: byte-backed `ZoneGrid` (zero per-frame allocations), 75% flood-fill territory claim across 4 looping sectors, Level 3+ `TracerEnemy` border patrols, and swipe-anywhere + bottom touch pad controls.

## Build & Verify
See [README.md](README.md) (`emulator-5564` for `Pixel_10`).

## Agent Execution

- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
