<!-- ks-suite:managed:start -->
<!-- Auto-synced from KS-Suite. Read ../AGENTS.md for universal rules; wrap builds with ../scripts/quiet-build.sh. -->
<!-- ks-suite:managed:end -->

# ks-zipextractor (Potli Zip)

Fast, local-first archive extractor and creator for macOS (Apple silicon) and Windows (`com.ks.zipextractor`).

## Stack & Layout
- Kotlin Multiplatform + Compose Multiplatform (Desktop JVM, JDK 17).
- Engine: `com.ks:archive-engine` (`ks-utility/kotlin/archive-engine`): ZIP/ZIP64 (clean-room + WinZip AES-256), RAR4/RAR5 (RARLAB UnRAR JNI streaming), 7z (AES-256 & split `.7z.001`), TAR/TAR.{GZ,BZ2,XZ}, single-file `.{gz,bz2,xz}`.
- **Storage (Class C):** `java.util.prefs` node `com/ks/zipextractor` (PROD) / `com/ks/zipextractor-dev` (DEV). **Passwords are never persisted to disk.**
- **5 platform folders** (never rename/merge/remove): `desktop/mac`, `desktop/windows`, `mobile/android`, `mobile/ios`, `tv/google-tv` (last three `.gitkeep` only).
- Modules: `:shared` (`commonMain`: UI/state/tabs/dialogs/settings/locales; `desktopMain`: `ArchiveEngine` gateway, prefs, `DropTarget`, responsive window bounds & full-screen memory, `AppMenuBar`, updater/theme), `:desktop:mac` (`setOpenFileHandler`, system menu bar, `arm64` `.dmg`, `document-types.plist` `Alternate`), `:desktop:windows` (`SingleInstance`, `WindowsIntegration` DWM theme, COM pickers, `.msi`).

## Invariants
- **`ks-utility`:** pinned submodule at `ks-utility/` (`includeBuild("ks-utility/kotlin")` + `includeBuild("ks-utility/kotlin/archive-engine")`); never edit inside this repo.
- Run `scripts/prepush.sh` before every push.
- **Specs:** OKF v0.2 in `specs/` only (`specs/index.md`, `specs/log.md` `# YYYY-MM-DD`).

## Commands (wrap with `../scripts/quiet-build.sh`)
```bash
./gradlew :shared:desktopTest :shared:check
./gradlew :desktop:mac:run
./gradlew :desktop:mac:packageReleaseDmg      # macOS
./gradlew :desktop:windows:packageReleaseMsi  # Windows
./gradlew -PksVariant=dev <task>              # side-by-side DEV build
```
Use `graphify query` when `graphify-out/graph.json` exists; never read `build/`, `.gradle/`, `graphify-out/graph.json`.
