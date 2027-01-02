# Changelog

All notable changes to Potli Zip. Versions follow [SemVer](https://semver.org/); the version comes from the git tag. Earlier releases are described on their [release pages](https://github.com/kslabs-apps/potli-zip/releases).

## [Unreleased]

## [1.4.2] - 2027-01-02

- **Safer archive creation (`ZE-010`):** suggests the first free filename (such as `Photos (2).zip`) when creating an archive and asks for confirmation before overwriting an existing file after extension normalization.
- **Origin mark preservation (`ZE-011`):** keeps OS origin marks (`com.apple.quarantine` on macOS, `Zone.Identifier` on Windows) on files extracted from internet-downloaded archives (`ks-core v0.44.4`).
- **Faster large-archive browsing (`ZE-012`):** memoizes visible rows with an O(1) key and moves filtering and sorting for archives with 1,000 or more entries off the UI thread.
- **Offline issue ledger:** adds the local-first issue ledger in Settings and records real archive faults offline without sending data anywhere.
- **Release pipeline:** builds Mac and Windows desktop releases on our own computers by default (`release-build.json`) and wires the 3-OS Gradle verification-metadata workflow input (`B12`).

## [1.4.1] - 2027-01-01

- **Much faster ZIP files:** creating and extracting ZIP archives now uses multiple processor cores at the same time.
- **Responsive Hindi toolbar:** on medium and split-screen windows, long Hindi labels stay clean and readable instead of squeezing or wrapping awkwardly.
- **Smaller Mac app icon:** the macOS app icon is losslessly repacked under 150 KB with no loss in sharpness.
- **Better handling of huge archives:** archives over 20 GiB are checked against your free disk space instead of hitting a fixed size limit, the desktop apps have more memory headroom (1536 MB) for large compression dictionaries, and low-memory or low-disk-space errors show clear messages.
- **Release build update:** builds macOS packages on the updated `ks-core v0.42.1` workflow with Temurin 25 (tag `v1.4.0` could not be deleted after its failed macOS build).

## [1.4.0] - 2026-12-31

- **Much faster ZIP files:** creating and extracting ZIP archives now uses multiple processor cores at the same time.
- **Responsive Hindi toolbar:** on medium and split-screen windows, long Hindi labels stay clean and readable instead of squeezing or wrapping awkwardly.
- **Smaller Mac app icon:** the macOS app icon is losslessly repacked under 150 KB with no loss in sharpness.
- **Better handling of huge archives:** archives over 20 GiB are checked against your free disk space instead of hitting a fixed size limit, the desktop apps have more memory headroom (1536 MB) for large compression dictionaries, and low-memory or low-disk-space errors show clear messages.

## [1.3.0] - 2026-12-20

- **Updates that ask first:** the app looks for a new version only when you press Check for updates, or every 3 days if you turn that on. It shows what is new, and Install or Not now is your choice.
- **Safer updates on a Mac:** if a new version cannot start, the previous one comes back by itself, and Settings says so.
- **Smoother updates on Windows:** the app closes before the installer starts, so no file is in use.
- **Install always closes the app:** once an update is handed over, Potli Zip closes by itself even if tidying up its open archives fails or is held up, so the new version can replace it.
