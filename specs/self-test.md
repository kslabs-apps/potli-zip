---
type: Specification
title: Built-in self-test
description: How a KS ZipExtractor DEV build tests itself (KS_SELFTEST=1), what each step checks, how to run it on macOS and Windows, and how production builds are kept free of it.
tags: [testing, self-test, dev, macos, windows]
---

# Built-in self-test

A DEV build started with `KS_SELFTEST=1` opens its real window, drives it through the Compose semantics (what a screen reader gets), and ends with one `KS_SELFTEST ks-zipextractor PASS|FAIL …` line. The contract, the variables and the runner are ks-utility's (`ks-utility/specs/self-test.md`, `self-test-kotlin.md`).

## Run it

```bash
./gradlew -PksVariant=dev :desktop:mac:createReleaseDistributable     # the optimized DEV app, as the release workflow makes it
node ks-utility/typescript/tools/run-selftest.mjs \
  "desktop/mac/build/compose/binaries/main-release/app/KS ZipExtractor DEV.app/Contents/MacOS/KS ZipExtractor DEV" \
  --app ks-zipextractor --required selftest-required.json --shots build/selftest
```

On Windows the same, with `:desktop:windows:createReleaseDistributable` and `desktop\windows\build\compose\binaries\main-release\app\KS ZipExtractor DEV\KS ZipExtractor DEV.exe`. The release workflow runs it on both systems on the installed DEV build of the same commit (`self-test: "mac windows"` in `release.yml`); without a PASS nothing is drafted.

## Steps

Every step is in `selftest-required.json`; a PASS that lacks one is a failure, and `SelfTestPlacementTest` keeps the two lists the same.

| Step | What it proves |
|---|---|
| `u4.upgrade` | The app starts on the settings 1.1.0 saved: language, theme, extraction choices, recent archives and window size count, and none is lost |
| `u1.language` | Settings switches Hindi, English, Hindi at once and saves it; no English text in Hindi |
| `u2.theme` | Light, Dark, Light at once, seen in the colour of the drawn text |
| `u3.window` | Smallest (480 x 360) and large window, both languages: home, Settings, Create Archive and an open archive, with nothing outside, squeezed, overlapping or cut off |
| `menu` | The menu bar (the system's on macOS, the app's own on Windows) opens Create Archive |
| `create.zip`, `create.7z`, `create.tar-gz` | Create Archive from a dropped folder (Hindi and empty files, a subfolder); 7z and TAR.GZ are also extracted and compared by SHA-256 |
| `list`, `test`, `extract.all`, `extract.selected` | Entries and filter, Test Integrity, Extract (Smart) and Extract Selected, compared by SHA-256 |
| `rar` | The native RAR library works inside the packaged app ([ZE-006](issues.md)) |
| `password.zip`, `password.7z-names` | A wrong password is refused and said so, the right one works, and it is never in the settings |
| `hostile.zip`, `hostile.rar` | A `../` entry is refused and said so; nothing is written outside the archive's own folder (harmless entries before it stay there) |
| `corrupt` | Test Integrity reports a changed byte |

## What it touches

Files and settings live in one temporary folder and in memory; the folder is deleted at the end, and a failed deletion is a failure. The app's preferences, caches, the single-instance lock and the file pickers are not used. On macOS the app has no Dock icon and its window sits one level below every normal window, never focused; on Windows the window is not focusable and goes to the back. On a failure the present screen is drawn off screen into `KS_SELFTEST_SHOTS`; the desktop is never captured.

## Production builds have none of it

- `-PksVariant=dev` compiles `shared/src/desktopDev` (the self-test, and the only use of `com.ks:utility-selftest`); any other build compiles `shared/src/desktopProd`, whose `DesktopStart` only starts the app.
- What stays in production is `DesktopHarness`, an interface `runDesktopApp` accepts and production never passes.
- `createDistributableSelfTestCheck` and `createReleaseDistributableSelfTestCheck` read every packaged jar before an installer is made: a production app with a self-test class or a mention of one fails the build, and so does a DEV app without it.

## Not covered

The system file pickers, drag and drop from Finder or Explorer, "Open with", the update installer and the title bar's colour; they stay in the device tests ([DEV automation hook](dev-automation.md)).
