# Notification editing — 26 November 2026

Version 0.1.15 / code 16 implements immediate notification settings persistence and complete configured-object Move, Swap and Copy. Invalid coverage pairs remain drafts while the previous valid range stays active. Opening unchanged controls does not invalidate scheduled delivery; layout-only changes retain its pending due time. Editing never opts in or sends a notification.

## Executed checks

- All **139 JVM tests passed** across 16 suites, including eight new move/copy/occurrence/round-trip checks. Log: `.tools/notification-edit-all-tests.log`.
- **8 editor checks passed at normal size** (864×1920, density 336, text 1.0) and **8 at compact size with larger text** (864×1536, density 384, text 1.3). These operate the actual Compose editor: edit while open, Back, Copy, Swap, independent copy editing, nested time editing/Back, activity closure and no delivery opt-in. Logs: `.tools/notification-editor-final-normal.log` and `notification-editor-final-compact.log`.
- **35 native notification checks passed**, including unchanged-generation preservation, complete object persistence, unchanged scheduled due time and no send during edits, plus the existing delivery/scheduling regression cases. Log: `.tools/notification-runtime-final.log`.
- **22 native notification layout checks passed**. Log: `.tools/notification-layout-final.log`.
- Share and instrumentation APK assembly passed. Lint: **0 errors / 27 warnings**. Logs: `.tools/notification-accessibility-build.log` and `.tools/notification-compact-build.log`.

The final editor and copy-destination screenshots were visually inspected at both sizes. Controls remain reachable and labels fit. Actual captures: [normal editor](../verification/notification-edit/normal/immediate.png), [normal copy](../verification/notification-edit/normal/copy.png), [compact editor](../verification/notification-edit/compact/immediate.png), [compact copy](../verification/notification-edit/compact/copy.png).

Testing found and fixed missing accessible switch names and a compact Copy dialog that displayed unusable occupied destinations. The final Copy dialog lists only valid empty positions and the expanded-list destination; Copy is disabled when no destination has capacity. Move retains explicit Swap choices. Test-only fixes wait for real UI state, use the active time-input field and wait for screenshots to render.

## Artifact and environment

`dist/CloudBreaker.apk`, `dist/CloudBreaker-0.1.15.apk` and `dist/DiscgolfDrizzle.apk` are identical, **11,246,505 bytes**, SHA-256 `EB7F7985DA697C73CC6778247CD53EDF734035FEBD6B1B74C5DA27E269D494A9`. All four DEX entries are compressed. `apksigner verify` passed; existing certificate SHA-256 remains `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`.

Native checks used the dedicated disposable API 36 Google APIs emulator, not a phone. The initial emulator graphics backends failed at the host level; the final checks passed with the isolated 37.3.10 emulator using swangle. Only the test emulator received notification permission and fixture settings. The tests restore notification preferences. Display overrides were restored to the shared normal test configuration afterward. No user AVD, physical phone, real overnight delivery or Samsung-specific behavior is claimed as tested. No publication or installation on a physical phone occurred.

The revised UI was reviewed against Kalles-UI-Design-Pattern, preserving Cloud Breaker's existing visual identity and contextual editor controls.
