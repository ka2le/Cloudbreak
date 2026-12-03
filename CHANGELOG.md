# Changelog

## 0.1.17 — 2 December 2026

- Location failures offer permission, phone-location settings or retry actions according to their cause, retaining saved places and usable weather.
- Notification content has session Undo for Clear, Reset, edits and transfers, independent of delivery settings and Send now.
- Move/Swap/Copy targets use the existing notification arrangement, with explicit target labels and a marked source.
- Saved-place names edit and persist directly in their rows, retaining search and selection.

See [configuration recovery verification](docs/CONFIGURATION_RECOVERY_VERIFICATION.md).

## 0.1.16 — 1 December 2026

- First public source release, under the MIT license.
- Public contact: cloudbreak.contact@gmail.com, also used to identify MET Norway requests.
- Cloudbreak launcher/project name and primary APK filename, with the original application ID and signing identity retained for updates. Older download filenames remain compatibility copies.
- New README with screenshots, a direct APK download, build instructions and current limitations.

## 0.1.15 — 26 November 2026

- Notification object, time, cue and coverage edits persist immediately.
- Move, Swap and Copy work across the six notification positions and expanded list; copies edit independently.
- Invalid rain-coverage drafts retain the last valid active range.
- Editing does not enable notifications or send them.

See [notification editing verification](docs/NOTIFICATION_EDITING_VERIFICATION.md).

Earlier implementation history and verification are preserved in [PLAN.md](PLAN.md) and [docs](docs/).
