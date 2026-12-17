---
type: Reference
title: Issues
description: The ledger of Potli Zip's issues, each with its ID, when it was found, its fix and the regression test that keeps it fixed.
tags: [issues, regression, testing]
---

# Issues

Rules: [Issue tracking and regression tests](https://github.com/kumasumit/KS-Suite/blob/main/specs/issue-tracking.md). Prefix `ZE`, newest first.

| ID | Found | Platform | Issue | Status | Fixed in | Test |
|---|---|---|---|---|---|---|
| ZE-008 | 2026-12-17 06:00 | Windows | On a display scaled above 100% the window could not be made as small as it should: at 125% the minimum was 600 x 450 dp (750 x 562 pixels) instead of 480 x 360, at 200% it would be 960 x 720. The minimum was multiplied by the display scale, but Java's window sizes are already scaled on Windows too (measured on a real Windows 11 laptop). Found by the self-test step `u3.window` | fixed | next release | `FullScreenMemoryTest.theMinimumIs480By360DpAndNoDisplayScaleEnlargesIt`, self-test step `u3.window` at a scale above 100% |
| ZE-007 | 2026-12-17 05:57 | Windows (self-test only) | The self-test failed at `u1.language` in a normal Windows account: the temporary folder is inside the home folder there, so the recent archives show it as `~\AppData\...`, which the check for English text did not know as a path. The app was right | fixed | next release | `ShortLocationTest.aFolderInsideTheHomeFolderIsShownFromTheTilde`, self-test step `u1.language` on a real Windows account |
| ZE-006 | 2026-12-14 19:50 | macOS | RAR does not open in any packaged macOS build, PROD 1.0.0 included ("native library unavailable"): Compose packaging re-signs `libks_unrar.dylib` inside the archive-engine jar, so it no longer matches its `.sha256` sidecar and the engine refuses it. Unit tests and `gradle run` never see a packaged jar. Fix: ks-utility (KU-046) ships the library as `.dylib.bin`, verified and staged as `.dylib`; the app also checks every packaged native library against its sidecar before a `.dmg` is made (`checkPackagedNatives`) | fixed | 1.1.0 | `BundledNativesTest`, `checkPackagedNatives` |
| ZE-005 | 2026-12-14 19:31 | macOS | On a Retina Mac the smallest window was 960x720 instead of 480x360: the minimum was multiplied by the display scale, which is right only where the window unit is a physical pixel (Windows). Fix: macOS windows use points, scale 1 | fixed | 1.1.0 | `FullScreenMemoryTest` |
| ZE-004 | 2026-12-14 19:20 | All | Create 7z with a password offers "Encrypt file names" (ticked by default), but archive-engine ignores `encryptHeaders`: names stay readable without the password (seen with bsdtar and in the app). Fix: ks-utility (KU-044) encrypts the 7z end header, so even the listing needs the password | fixed | 1.1.0 | `CreatedArchivesInteropTest` |
| ZE-003 | 2026-12-14 19:15 | All | ZIPs the app creates carry garbage Unix modes (archive-engine `ZipWriter` writes octal 040755/0100644 as hex 0x40755/0x80644), so macOS `unzip` extracts files as `---x---r--` (unreadable); 7z folders are stored without the x bit. Fix: ks-utility (KU-043, KU-045) writes 040755/0100644 and 7z Unix modes | fixed | 1.1.0 | `CreatedArchivesInteropTest` |
| ZE-002 | 2026-12-14 18:38 | Windows | The test of 1.0.0 saw no decompression-bomb question for a 300 MB ZIP bomb: the click on Extract could not be confirmed (no scriptable path), so the guard was unproven. Fix: tests prove it (asks once for extract and Test Integrity, abort stops before the whole bomb is written), and the DEV automation hook (`dev-automation.md`) lets the device test confirm the dialog | fixed | 1.1.0 | `SafetyAndFormatsGatewayTest` |
| ZE-001 | 2026-12-14 18:38 | Windows | Settings opened from Help, then Check for updates, scrolls straight to App updates with no visible scrollbar, so Language and Appearance, then Theme, looked missing. Fix: a visible scrollbar on the Settings dialog | fixed | 1.1.0 | `SettingsThemeLanguageTest` |
