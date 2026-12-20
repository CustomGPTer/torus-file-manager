# Torus File Manager — device acceptance matrix

Version 1.0.9, version code 10. Developed by Jonathan Jackson ©.

The JVM suite establishes deterministic file, archive, encryption and editor behaviour. The Android instrumentation suite additionally checks local sharing, a disposable encrypted vault, image/PDF rendering, duplicate scan, session state and layout. Neither a compiled instrumentation package nor JVM tests prove hardware capability or visual acceptance. Run the following on disposable test installations before public distribution.

## Preparation

- Use Android 11 or later; specifically repeat on Samsung Galaxy S23 and S25 with current One UI. Include a large screen/tablet or DeX session when available.
- Back up important device files independently. Do not uninstall or experiment on a personal vault.
- Install the existing v1.0.8 release on a disposable device, make sample files, bookmarks, tags, theme presets, vault entries and recycle records. Update in place to the signed v1.0.9 release; confirm package and signer continuity and data retention.
- The test app is for a separate disposable debug installation. Build with `./gradlew assembleDebug assembleDebugAndroidTest`. Run the instrumentation using Android Studio or the installed SDK's ADB after installing both debug APKs. Do not try to replace a signed release with a debug APK.

## Acceptance checks

| Area | Test and required outcome |
|---|---|
| Launch | Cold and warm launch; two-second branded opening, clear Privacy by design subtitle, no clipping. Repeat with animations disabled. |
| Navigation | Gesture and three-button bars; bottom navigation touches the bottom edge and stays above system navigation; no floating or clipped content. |
| Appearance | Apply very dark/light and contrasting custom surface colours, named presets, export/import, large text, font, corner and spacing changes. Check visible text on every card, row and nav state. |
| Accessibility | TalkBack focus/order, selection announcements, keyboard/DPAD, 48dp common controls, contrast and readable dialog contents. |
| Local files | Copy and move ordinary nested folders, zero-byte files, Unicode names and large documents. Observe progress/pause/cancel. Verify SHA-256 and no overwrite. |
| Recovery | Interrupt a disposable operation, review the ledger and staging ownership. Test safe resume, verified undo, changed-source refusal, recycle recovery states and alternate destination. |
| Search | Combine name/extension/tag/size/date filters, test exclusions, switch scope, refresh after local and external changes. Verify exact result count and explicit destination for transfer/compression. |
| Split workspace | Independent folder navigation and selection, both transfer directions, pane retention after operations and rotation. |
| Provider | Internal document picker, read-only/read/write grants, USB and SD card, nested provider-to-provider transfer, revoked permission, rename, copy, move and partial failure. Check verified output and retained original on ambiguous failure. |
| Vault | Create, import, lock, background, password rotation, wrong password, backup/restore and encrypted recovery copy. Verify with disposable data and separate original backups. |
| Biometrics | Enrol, cancel, background during prompt, unlock, change enrolment, invalidated-key password fallback, and disable authentication. Confirm no stale prompt delivery. |
| Shares | Verified snapshot and live share; receiving app can read intended content only, expired/cleared handles fail. Real JPEG/HEIC/PNG samples: compare original/output size, orientation, location metadata and transparency. |
| Archives | ZIP, encrypted ZIP, TAR, 7z, GZIP and supported RAR; ordinary nested/empty/unicode items, timestamps, wrong password, invalid archive errors and cancellation. |
| Text | UTF-8/16/32 BOMs, legacy encodings, mixed separators, insertion/deletion, conversion, dirty close, Save As, change detection and large-file preview. |
| Media | Device-supported JPEG/PNG/HEIC/GIF/PDF/MP3/WAV/MP4/MKV samples; pause/seek, headset/audio focus interruption, background, unsupported format, zoom/pan/rotation and external fallback. |
| Applications | Inspect ordinary APK version/perms/certificate, export installed app package and a split package. Verify checksums and reinstall compatibility using a supported user-authorised installer. |
| Privacy | Inspect application permissions and traffic in airplane mode, verify no INTERNET permission, no remote analytics. External system providers/viewers act under their own permissions. |
| About | Name, installed version, developer attribution, five links and separate Torus discovery intent. |

Record device model, Android version, pass/fail, evidence, and any reproducible failure for each row. This is a test procedure, not a record of physical tests already performed.
