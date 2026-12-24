---
type: Log
title: Log
description: Dated log of changes to Potli Zip specifications.
tags: [log, changelog]
---

# 2026-12-20

* **Update**: [Issues](issues.md) `ZE-009`: the clean-up before an update ends the app never throws and waits at most 2 seconds, so Install always ends it.

# 2026-12-19

* **Shared updater (next version, 1.3.0):** the app's own updater is replaced by ks-utility v0.33.0's (`com.ks:utility-app-update-ui`): off until turned on, at most one check in 3 days, a pop-up with what is new, the previous Mac version back when a new one cannot start. `dependencies.md`, README and privacy policy changed; `CHANGELOG.md` is new (the pop-up's text comes from it).

# 2026-12-16

* **Visible rename to Potli Zip:** Updated the visible app name to `Potli Zip` (`Potli Zip DEV`), English/Hindi strings, `ks-suite.json`, `release.yml` (`display-name`), and Windows Start Menu group to `KS Labs`, while keeping `com.ks.zipextractor` (`com.ks.zipextractor.dev`), Windows `UpgradeCode`s, settings/data folders, and release file names unchanged (`PackagingConfigTest`).
* **Built-in self-test:** new `self-test.md` (DEV builds test themselves with `KS_SELFTEST=1`; required for a release on macOS and Windows; production builds hold none of it); `dependencies.md`: `com.ks:utility-selftest`, DEV only, and JNA on macOS for it. CI runs its macOS job only when started by hand.

# 2026-12-14

* **1.1.0 ready:** `issues.md` ZE-003 to ZE-006 (ZIP modes, 7z name encryption, Retina minimum window, RAR refused in packaged macOS builds) fixed; `progress.md` records the Windows hands-on pass (37/37) and the macOS pass; `plan-per-platform.md`: Windows leaves Beta; `dev-automation.md`: `choice|<key>` opens a Settings drop-down.
* **1.1.0 (Windows leaves Beta):** ZE-001 (Settings scrollbar, so Language and Theme are never hidden) and ZE-002 (bomb guard proven by tests) in `issues.md`; new playbook `dev-automation.md` (DEV-only command files and state report for device tests).

# 2026-12-13

* **Creation:** Initialized `ks-zipextractor` on `dev` with `ks-utility` pinned at `933577e` (`archive-engine` Phase 1+2), mandatory 5 platform folders, custom PROD/DEV icons, Compose Desktop multi-tab UI, EN+HI localization, responsive window and menu bar infrastructure, macOS `.dmg` and Windows `.msi` packaging, CI/release workflows, and user guides (`README.md`, `README.hi.md`).
