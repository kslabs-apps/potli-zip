# Changelog

All notable changes to Potli Zip. Versions follow [SemVer](https://semver.org/); the version comes from the git tag. Earlier releases are described on their [release pages](https://github.com/kslabs-apps/potli-zip/releases).

## [Unreleased]

## [1.3.1] - 2026-12-24

- **Large archives:** the memory limit is raised from 512 MB to 1536 MB, and if an archive still exceeds it the app shows a clear message instead of crashing.
- **Maker name:** updated to KS Labs.

## [1.3.0] - 2026-12-20

- **Updates that ask first:** the app looks for a new version only when you press Check for updates, or every 3 days if you turn that on. It shows what is new, and Install or Not now is your choice.
- **Safer updates on a Mac:** if a new version cannot start, the previous one comes back by itself, and Settings says so.
- **Smoother updates on Windows:** the app closes before the installer starts, so no file is in use.
- **Install always closes the app:** once an update is handed over, Potli Zip closes by itself even if tidying up its open archives fails or is held up, so the new version can replace it.
