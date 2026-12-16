---
okf_version: "0.2"
---

# Plans

* [Progress](progress.md) - KS ZipExtractor's checkpoint: phase, work done, pending tasks, blockers and the next action.
* [Per-platform plan](plan-per-platform.md) - How the macOS and Windows desktop builds are configured, packaged, and verified.

# Playbooks

* [DEV automation hook](dev-automation.md) - How device tests drive a KS ZipExtractor DEV build on Windows and macOS without pixel clicks, through command files and a state report.

# Specifications

* [Built-in self-test](self-test.md) - How a KS ZipExtractor DEV build tests itself (`KS_SELFTEST=1`), what each step checks, how to run it, and how production builds are kept free of it.

# Policies

* [Dependencies](dependencies.md) - Third-party dependencies kept to the minimum and how ks-utility modules are wired.

# Reference

* [Issues](issues.md) - The ledger of KS ZipExtractor's issues, each with its ID (`ZE-`), when found, fix, and regression test.
* [Size budgets](budgets.json) - Baseline installer size targets for DEV and release verification.
