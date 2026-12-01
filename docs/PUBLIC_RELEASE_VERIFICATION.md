# Cloudbreak 0.1.16 — 1 December 2026

Public source release under MIT, with the exact app/project name **Cloudbreak** and public contact **cloudbreak.contact@gmail.com**. Application ID and signing identity are preserved for installed updates.

## Build checks

- JDK 21.0.12.1, Gradle wrapper 8.13, Android Platform/Build Tools 36.
- Clean `testDebugUnitTest lintDebug assembleDebug assembleShare` passed: **139 tests across 16 suites**, no failures, errors or skipped tests.
- Lint: **0 errors, 27 warnings** (the same warning count as the previous recorded release).
- An incremental build after the project rename reported unresolved Kotlin declarations. A clean build with the build cache and Kotlin incremental compilation disabled passed. The ordinary `build.ps1 -SkipChecks` path then passed as well and refreshed every download copy.
- Local logs: `.tools/cloudbreak-clean-build.log` and `.tools/cloudbreak-dist-build.log` (generated, not published).

## APK checks

- `aapt dump badging`: launcher label **Cloudbreak**, package `dev.kalle.discgolfdrizzle`, version **0.1.16**, code **17**, minimum Android API **28**, target **36**.
- Merged manifest retains upright portrait.
- `apksigner verify --print-certs` passed. Certificate SHA-256 remains `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`, matching the preceding release.
- Share APK: **10,773,198 bytes**, all four DEX entries deflated. Debug APK: **27,091,662 bytes**, all four DEX entries stored uncompressed.
- The public contact email is present in both variants' DEX. Tracked text was checked for unexpected email addresses, credential patterns and private-key markers; no unexpected matches were found.
- `Cloudbreak.apk`, `Cloudbreak-0.1.16.apk`, `CloudBreaker.apk`, `CloudBreaker-0.1.16.apk` and `DiscgolfDrizzle.apk` are byte-identical.
- SHA-256: `4375a065974f29c1563ae95db296c1aa4d19277d54cbb04fb2e81257711d9b78`.

## Source and distribution

- Target repository: [ka2le/Cloudbreak](https://github.com/ka2le/Cloudbreak), public, with an MIT license.
- Release: [v0.1.16](https://github.com/ka2le/Cloudbreak/releases/tag/v0.1.16).
- Stable direct download: [Cloudbreak.apk](https://github.com/ka2le/Cloudbreak/releases/latest/download/Cloudbreak.apk).
- Signing keys, local SDK/MET properties, IDE/build caches, private attachments and generated binaries are excluded from Git. The published Git author email is the new public contact, not the machine's global email.
- The POSIX Gradle wrapper is tracked as executable with LF line endings. README local targets and the two selected historical screenshots were reviewed.

## Device checks and limits

No phone installation, new emulator interaction test, physical Samsung review or overnight notification test was performed for this contact/branding/distribution change. The final launcher label was verified in the compiled APK; no chart or notification interaction was changed. Prior native checks belong to their original versions and remain documented separately.

Regional radar observation playback remains available, but automatic live motion/arrival estimates remain disabled pending verified coverage semantics. The MIT license covers this project's code/artwork; third-party software and weather data retain their own licenses and API terms.
