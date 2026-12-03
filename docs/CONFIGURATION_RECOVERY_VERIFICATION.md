# Configuration recovery — 2 December 2026

Cloudbreak 0.1.17 / code 18 implements the four selected improvements. Source inspection confirmed the reported recovery/transfer/rename friction; the reports were not treated as runtime defect evidence.

## Location recovery

Location state now carries a typed cause. A requestable denial offers Allow location; a blocked denial offers App permissions; disabled services offer Turn on location; a timed-out fix offers Try again. The same recovery component is used beside the main notice and in the place picker. App permissions opens app details; services opens Android's location settings. A successful return starts one bounded foreground fix, and canceled repair leaves usable weather/places intact. Approximate access remains supported. Fixes still cancel on backgrounding or another place choice.

The full app was exercised with coarse-only access and phone location disabled on the isolated emulator. Uppsala and its real forecast remained visible; the recovery action opened `com.android.settings/.Settings$LocationSettingsActivity`. Returning while services remained disabled retained the notice, location selection and Saved places. Enabling services and returning started Finding your location without a second Retry action. With no available fix, the actual 25-second bound ended in Couldn’t get a location fix / Try again while Uppsala weather remained usable. A real runtime denial offered Allow location and reopened the permission prompt; a repeated denial offered App permissions and opened the app's Android settings. Returning without changing permission retained the blocked notice and selection.

## Notification Undo and transfer prototype

Undo retains the most recent 30 content changes while the notification settings surface stays open. It includes Clear, Reset, type/options, copies/swaps/moves/reordering and cue/coverage edits. History contains layout/cues/coverage only. Undo merges content into the latest settings and calls the existing normal save path, retaining the current opt-in/clock/due date and generating a fresh configuration identity. It neither restores delivery records nor enqueues Send now. History is session-local and is not retained after closing/recreating the settings surface.

Move/Copy closes the object editor and uses the existing labeled Title/Text/Expanded arrangement as the target surface. The source is marked, occupied Move targets say Swap, and Copy permits empty slots or appending to Expanded. Cancel/Back exits without a content change. The prior detached destination list is removed. This remains a prototype pending personal phone use; scrolling is needed at compact sizes, and labels wrap rather than shrink or truncate.

## Saved-place rename

The pencil changes its own row into a name field, selects its text and shows the keyboard. Valid names persist as typed. Blank text remains an invalid local draft with the previous name active. Done hides the keyboard and returns the row; Back exits editing before dismissing the picker. Search and the picker scroll state remain mounted, the edited row survives filtering while typing, and the saved ID/coordinates/selection stay unchanged. Delete remains contextual and the final saved fallback cannot be removed.

## Executed checks

- **18 focused JVM checks passed**: `NotificationEditingTest` (10) and `LocationsTest` (8). These include full-option transfers/independent occurrences and content restoration over newer delivery settings. Log: `.tools/recovery-build.log`.
- **18 native notification editor checks passed at each size**: normal 1080×2400/420 dpi/1.0× text and compact 864×1536/384 dpi/1.3× text. Actual Compose actions verify immediate persistence, copy/swap and their Undo, Clear/type/Reset Undo, nested time editing/Back, independent copies, transfer cancel, storage reopening, delivery opt-in/time/due preservation, a fresh generation and no Send-now job. Logs: `.tools/recovery-editor-isolated-normal.log`, `.tools/recovery-editor-isolated-compact.log`.
- **15 native location/editor checks passed at each size**: all five typed recovery states invoke their associated handler while saved rows remain available; inline name editing retains search, selection, coordinates and storage. These component checks use explicit local place fixtures, not fabricated weather. Logs: `.tools/recovery-location-isolated-normal.log`, `.tools/recovery-location-isolated-compact.log`.
- `assembleDebug`, `assembleShare`, `assembleDebugAndroidTest`, and `build.ps1 -SkipChecks` passed. Final lint: **0 errors / 27 warnings**. A pre-existing tooltip line-break lint diagnostic was resolved by formatting only. Logs: `.tools/recovery-final-lint.log`, `.tools/recovery-dist.log`, `.tools/recovery-test-build.log`.
- Actual native captures were inspected: [normal keyboard rename](../verification/configuration-recovery/normal/name.png), [compact keyboard rename](../verification/configuration-recovery/compact/name.png), [normal targets](../verification/configuration-recovery/normal/targets.png), [compact targets](../verification/configuration-recovery/compact/targets.png), [compact copy](../verification/configuration-recovery/compact/copy.png), [disabled-service notice with real forecast](../verification/configuration-recovery/normal/service.png), [actual timeout](../verification/configuration-recovery/normal/timeout.png), [blocked permission](../verification/configuration-recovery/normal/blocked.png).

Initial attempts were inconclusive because the shared emulator switched to another app and fresh-emulator System UI stalled. Final passing runs used the separate `CloudbreakRecovery` API 36 AVD on port 5590 after System UI recovered. Tests preserve/restore notification and saved-place preferences. No physical phone was touched, no app was uninstalled, and no public release was published.

Capture review prompted a final shorter blocked-permission label and an explicit 8 dp gap before recovery actions. Lint and APK assembly were rerun; the interaction suites were not repeated for this text/spacing-only correction. Captures retain the preceding label. The isolated emulator was shut down after verification.

## APK and remaining limits

`dist/Cloudbreak.apk`, `Cloudbreak-0.1.17.apk`, `CloudBreaker.apk`, `CloudBreaker-0.1.17.apk` and `DiscgolfDrizzle.apk` match byte for byte: **11,276,292 bytes**, SHA-256 `2fd1f1e88420bcc0cf9b1d05585ccbc36fc706f022394ffc0d213213019007f3`. Existing certificate SHA-256 remains `276b2608bf449d8673691a1d646357115c6984ac902625aed5b3a51116ea78fd`. Share DEX is compressed and debug DEX remains uncompressed. JDK 21 from the neighboring project's existing tool directory and installed Android SDK 36 were used.

Physical Samsung keyboard/permission variants, real-world weak-signal recovery, actual TalkBack navigation and overnight notification reliability remain pending. The 25-second location bound and cancellation paths are retained; emulator checks do not establish phone signal quality. No broader weather-provider, radar or overnight release sweep was repeated for this configuration change.
