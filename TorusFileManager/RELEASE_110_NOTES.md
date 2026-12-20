# Torus File Manager — revision 10

Version 1.0.10 · versionCode 11 · Developed by Jonathan Jackson ©

This release addresses the revision 9 full quality audit. It retains the existing application ID, signing key, fully customisable theme, two-second opening screen, first-run guide, docked five-tab navigation, encryption format, user data format and local-only permission policy.

## Audit implementation register

| No. | Implemented change |
|---:|---|
| 1 | Indexed search scope length uses Unicode code points, not UTF-16 units. |
| 2 | Cross-storage source verification propagates cancellation instead of misclassifying it as a verification failure. |
| 3 | Virtual archive listing enforces the total distinct-entry limit at every append. |
| 4 | Recycle restoration uses the actual item's directory status for collision names. |
| 5 | Expanded archive paths have an aggregate UTF-8 metadata budget; browsing is cooperative and off the UI thread. |
| 6 | Copy and cross-storage move show byte-aware source and output verification phases separately from transferred bytes. |
| 7 | Transfer reports summarise committed, verified-copy cleanup pending, unstarted, reversed and review-required items. |
| 8 | Cancellation retains the recovery ledger and explains the recorded retained-copy/source-cleanup status. |
| 9 | Text saving uses the shared owned-stage cleanup and recovery policy. |
| 10 | Archive creation and browsing expose accurate format capabilities and limitations, including GZIP's single-stream handling. |
| 11 | Scaled video decoding advances to other sample positions after ordinary decoder errors; cancellation still stops decoding. |
| 12 | Indexed local media previews compare known media modification timestamps as well as exact path and size. |
| 13 | Missing file-key identities use a short-lived memory cache generation, limiting stale cache reuse. |
| 14 | Displaced preview requests can retry while their original visible row is still valid, within a bounded retry count. |
| 15 | A manual successful thumbnail check can seed a validated memory-only preview for the actual file rather than decoding it again. |
| 16 | Recognised readable local document-provider files have their own preview diagnostic and use-preview action; privacy exclusions remain enforced. |
| 17 | Pending previews use a restrained dimmed placeholder; final unsupported/failed previews return to the ordinary full-strength file icon. Diagnostic text explains the reason where known. |
| 18 | Bitmap scaling failures recycle the owned input; retriever teardown cannot discard an otherwise successful frame. |
| 19 | Appearance includes thumbnail help for format support, memory cache, local system media services, privacy exclusions and refresh. |
| 20 | Preview arrival fades gently when motion is enabled, with consistent video play badges and system reduced-motion compliance. |
| 21 | Indexed result titles include the snapshot timestamp and partial/capped information; Live refresh runs the live search. |
| 22 | Indexed results have stable name/path ordering and previous/next pages within the bounded index; eligible tag-only results are included. |
| 23 | Duplicate groups identify the snapshot time, unavailable items and required content revalidation before recycling. |
| 24 | Folder comparison displays 100 results per page and streams complete reports through a registered staged file. |
| 25 | Storage scans display directory/file counts, exact byte totals and partial/readable completion status. |
| 26 | Text editor can reopen files in explicitly selected UTF or legacy encodings, including BOM-less UTF-16. |
| 27 | Save and Save As present the selected encoding, newline handling and destination before writing. |
| 28 | File properties, folder-size and storage analysis expose exact byte totals alongside readable sizes. |
| 29 | Provider recovery previews finish at complete UTF-8 character boundaries. |
| 30 | Shortened provider-event lines are explicitly labelled rather than silently shortened. |
| 31 | Older provider recovery reports are accessible in pages of 100. |
| 32 | Report clearing returns and displays any remaining undeleted reports. |
| 33 | Vault deletion distinguishes failure to remove encrypted contents from residual encrypted metadata requiring review. |
| 34 | Verified Vault backups explain pre-export integrity requirements and report authenticated records plus archive timestamp-warning count. |
| 35 | Encryption information retains exact AES-256-GCM and PBKDF2 parameters, realistic password guidance and the limits of encryption. |
| 36 | Breadcrumb labels recognise canonical internal/private paths and storage-volume descriptions. |
| 37 | Advanced archive, split-view and provider-recovery workflows have contextual help. |
| 38 | Theme-aware focus outlines, ripple feedback, adaptive card spacing and additional Vault banner separation refine the existing interface without restricting custom colours. |
| 39 | The 12 independent audit checks are now permanent regressions; 11 further JVM tests and an Android SQLite Unicode assertion cover the new fixes. Existing Android media fixtures and row-binding assertions are retained. |
| 40 | Build, signature, manifest and regression gates are documented in the release handover, including actual standard Gradle/lint results. |

Thumbnail previews remain local and memory-only within Torus. Native image/video support depends on Android's media decoders and the actual file, and local system media services may keep their own cache. Torus does not automatically request previews from unknown or remote providers. There are no added runtime libraries or permissions.

### Release verification

The official Gradle 8.10.2 distribution checksum was verified and pinned, and official dependencies were resolved. The standard wrapper completed release assembly, lint, release unit tests and Android instrumentation APK assembly. All 195 JVM tests passed with no skipped tests or errors. Android lint reported zero errors and 42 warnings. The native instrumentation suite was compiled, not claimed as executed. The signed release is byte-aligned and verifies under APK signature schemes v2 and v3 with the original certificate.

- Application ID: uk.jj.torusfilemanager
- Version: 1.0.10 / 11
- Minimum / target SDK: 30 / 35
- Release APK SHA-256: 45d351d2643e94341555d9ba29feb7aedd6386452dac1357217201083dbbcdf7
- Original signing certificate SHA-256: 64fc37f3a0434c2940bb259bb4bee6be42c1f989cf4a6e630163ce13dcb76a5d

### Upgrade

Install the signed APK over revision 9. Back up important files and verify an encrypted Vault backup where applicable. Do not uninstall the existing app merely to upgrade it. The original signer, application ID, private Vault format and application data are retained.
