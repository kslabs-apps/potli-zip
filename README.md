# Potli Zip

[हिंदी में पढ़ें](README.hi.md) · English

> Part of the [KS Labs](https://github.com/kslabs-apps).

## What it does

Potli Zip opens, inspects, tests, extracts, and creates archives right on your computer. It supports ZIP (including WinZip AES-256), RAR4 and RAR5 (including multi-volume `.part01.rar` and `.r00`), 7z (including AES-256 and split `.7z.001`), TAR, TAR.GZ, TAR.BZ2, TAR.XZ, and single compressed files (`.gz`, `.bz2`, `.xz`), with smart single-root extraction and security checks against unsafe paths and decompression bombs. It is free, offline-first, and has no ads and no tracking.

## Platforms

| Platform | Notes |
|---|---|
| macOS | Apple silicon (M1 and later) only; disk image (`.dmg`) |
| Windows 10 and 11 | Installer (`.msi`), x64; tested on a real Windows 11 PC |

## Download and install

Every release is on the [Releases page](https://github.com/kslabs-apps/potli-zip/releases). Each release includes a `SHA256SUMS` file. To verify a download, compare its SHA-256 checksum with the matching line in `SHA256SUMS`: on macOS run `shasum -a 256 <file>`; on Windows run `Get-FileHash -Algorithm SHA256 <file>` in PowerShell.

**macOS:** open the `.dmg` and drag **Potli Zip** into **Applications**. Because builds are not signed with an Apple Developer ID, if macOS says it cannot open the app, choose **Done** (not Move to Trash), open **System Settings → Privacy & Security**, click **Open Anyway**, and confirm.

**Windows:** run the `.msi` installer. If SmartScreen shows "Windows protected your PC", choose **More info → Run anyway**.

To look for a new version, choose **Help → Check for updates** or **Settings → Updates → Check for updates**; the app shows what is new and installs it when you choose **Install**. It looks by itself only if you turn on **Check for updates automatically** there (off at first): then at most once every 3 days, when you open the app. Your current version is shown in the same place.

## First-time setup

There is nothing to set up. Open the app, drop an archive (or non-archive files to create one), or pick a file using **Open Archive…**. Everything runs locally with no external tools to install.

## Using it

- **Drag and drop:** drop one or more archives onto the window to open them in tabs; drop non-archive files or folders to open **Create Archive** pre-filled with your selection.
- **Multi-tab browser:** open several archives in tabs inside one window. Browse folders via the collapsible folder tree sidebar (wide windows) or breadcrumbs (compact/medium windows), sort columns, filter entries live, and check items to select them.
- **Extract (Smart):** extracts directly into the archive's folder when everything sits under one root folder or single file, or automatically creates a clean subfolder when an archive has multiple top-level items.
- **Extract To… & Extract Selected:** choose any destination folder for the whole archive or only your selected files and folders.
- **Test Integrity:** verifies archive checksums and encryption tags without writing files to disk.
- **Create Archive:** bundle files and folders into `.zip` (optional WinZip AES-256 password), `.7z` (optional AES-256 password and encrypted file names), or `.tar.gz`, with **Fast**, **Normal**, or **Best** compression.
- **Shortcuts:** `Cmd/Ctrl+O` opens an archive, `Cmd/Ctrl+N` creates an archive, `Cmd/Ctrl+E` runs Smart Extract, `Cmd/Ctrl+Shift+E` opens Extract To…, `Cmd/Ctrl+T` tests integrity, `Cmd/Ctrl+W` closes the active tab, and `F11` (Windows) or `Cmd+Ctrl+F` (macOS) toggles full screen.

## Settings

Open **Settings** (the sliders icon at the top right, or **File → Settings** on Windows / the app menu on macOS). Each choice, except the switch under Updates, is a drop-down that shows its current value; open it with a click, or with Enter or the Down arrow key, and the chosen value is ticked. A choice applies at once and is remembered.
- **Appearance → Language:** Same as the system (shown with the language it uses now), English, or हिंदी. Changes the app and its menus at once, without a restart.
- **Appearance → Theme:** System default (shown with the theme it uses now), Light, or Dark. Changes the window, menus, and Windows title bar at once.
- **Extraction:** Smart extraction On or Off, Keep original file dates On or Off, and what to do when a file already exists (ask every time, auto-rename, overwrite, or skip).
- **Updates:** check for a new version, and turn the automatic check on or off (off at first).

## Privacy

Potli Zip has no ads, no analytics, and no crash reporting. Your archives, extracted files, and passwords never leave your computer. **Passwords are never saved to disk.** Preferences (theme, language, extraction defaults, window position, and recent archive paths) stay locally per OS user. The only network requests are for app updates: the check you ask for (or turn on), and the download when you choose **Install**. Details are in the [privacy policy](PRIVACY.md).

## Troubleshooting

- **macOS says the app cannot be opened:** see the **Open Anyway** steps in Download and install above; never click Move to Trash.
- **Windows SmartScreen warns about the installer:** choose **More info → Run anyway** after verifying `SHA256SUMS`.
- **Archive asks for a password or fails authentication:** re-enter the exact password (use the eye button to verify). WinZip AES-256 rejects damaged or wrong-password data instead of writing corrupted output.
- **Decompression bomb or unsafe entry warning:** Potli Zip automatically blocks path traversal (`../`) and symlink escapes, and pauses on suspiciously high compression ratios so you can abort before filling disk space.
- **Still stuck:** open an issue on the [GitHub Issues page](https://github.com/kslabs-apps/potli-zip/issues).

## Uninstall and where your data lives

- **macOS:** drag **Potli Zip** to the Bin. Preferences are stored in `~/Library/Preferences/com.ks.zipextractor.plist` (or `com.ks.zipextractor.dev.plist` for DEV), and caches in `~/Library/Caches/com.ks.zipextractor/`.
- **Windows:** **Settings → Apps → Installed apps → Potli Zip → Uninstall**. Preferences are stored per user in the Windows Registry under `HKCU\Software\JavaSoft\Prefs\com\ks\zipextractor` (`zipextractor-dev` for DEV), and caches in `%LOCALAPPDATA%\KS ZipExtractor`. Uninstalling never touches your archives or extracted files.

---

# For developers

Kotlin Multiplatform + Compose Desktop archive utility backed by `ks-utility:archive-engine`.

| | |
|---|---|
| **Platforms** | macOS (Apple silicon `arm64`), Windows (`x64`) |
| **Tech stack** | Kotlin Multiplatform, Compose Multiplatform, `com.ks:archive-engine` (clean-room ZIP/AES-256 + Commons Compress + XZ + RARLAB UnRAR JNI), `com.ks:utility*` |

## Getting started

```bash
git clone --recurse-submodules https://github.com/kslabs-apps/potli-zip.git
cd potli-zip
./gradlew :shared:desktopTest :shared:check
./gradlew :desktop:mac:run
```

See [LICENSE](LICENSE) (MIT).
