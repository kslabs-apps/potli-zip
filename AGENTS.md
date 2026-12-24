# Potli Zip (`ks-zipextractor`)

Fast, local-first archive extractor and creator (`com.ks.zipextractor`, Class C) for macOS (Apple silicon) and Windows built with Kotlin/Compose Multiplatform on `com.ks:archive-engine`.
Read `specs/index.md` first, then open only the spec page you need.

## Where Things Are

- `shared/src/commonMain/` — UI, state, multi-tab browser, dialogs, settings, translations.
- `shared/src/desktopMain/` — `ArchiveEngine` gateway, `java.util.prefs` (`com/ks/zipextractor` PROD, `com/ks/zipextractor-dev` DEV), `DropTarget`, responsive window bounds & full-screen memory, `AppMenuBar`, updater & theme wiring.
- `desktop/mac/` — macOS entry point (`setOpenFileHandler`, system menu bar), `.dmg` (Apple silicon `arm64`), `document-types.plist` (`Alternate`).
- `desktop/windows/` — Windows entry point (`SingleInstance`, `WindowsIntegration` DWM theme, native COM pickers), `.msi`.
- `mobile/android/`, `mobile/ios/`, `tv/google-tv/` — `.gitkeep` placeholders (all 5 platform folders kept).
- `specs/` — OKF v0.2 specs, `progress.md`, `issues.md` (`ZE`), and `log.md`.

## Commands

Wrap heavy Gradle builds with `../scripts/quiet-build.sh` (16 GB RAM build lock):

- Tests, release version rules, language check: `../scripts/quiet-build.sh ./gradlew :shared:desktopTest :shared:check`
- Run on macOS: `../scripts/quiet-build.sh ./gradlew :desktop:mac:run`
- Package macOS `.dmg`: `../scripts/quiet-build.sh ./gradlew :desktop:mac:packageReleaseDmg`
- Package Windows `.msi`: `../scripts/quiet-build.sh ./gradlew :desktop:windows:packageReleaseMsi`
- DEV build side by side: `../scripts/quiet-build.sh ./gradlew -PksVariant=dev <task>`
- Pre-push gate: `scripts/prepush.sh`

## Rules Broken Most Often

1. **Author & zero AI attribution (D60):** Commit with the git name that is already set, with no Co-authored-by or AI attribution lines.
2. **Never edit `ks-utility/` here:** `ks-utility` is a git submodule included via `includeBuild("ks-utility/kotlin")` and `includeBuild("ks-utility/kotlin/archive-engine")`.
3. **Passwords are never persisted to disk:** Archive passwords stay in memory only.
4. **Keep all 5 platform folders:** Never delete `.gitkeep` placeholders under `mobile/` or `tv/`.
5. **OKF specs & DEV self-test:** Add new specs to `specs/index.md` and log edits in `specs/log.md` (`# YYYY-MM-DD`, newest first). Keep `KS_SELFTEST=1` strictly out of production builds (`specs/self-test.md`).
6. **Testing & round limit (D80):** Every bug found in real use or testing gets a small, fast test that shows it, then the fix. The test stays in the suite for good. If it can't be automated, add a short check to the device round. A test round, and the whole suite, takes 20 minutes at most.
