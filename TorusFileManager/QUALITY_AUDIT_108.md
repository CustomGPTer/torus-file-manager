# Torus File Manager — thumbnail correction and quality audit

**Developed by Jonathan Jackson © · 7 December 2026**

## Result

The exact distributed v1.0.7 handback was extracted and verified against its retained release build, and all 154 inherited JVM tests passed again. The reported missing video previews are a confirmed implementation omission in v1.0.7: the visible file-row adapter only requests thumbnails for still-image extensions and the decoder only handles an image source. MP4 files therefore never reach a video decoder, independent of their size or whether the image-thumbnail setting is enabled.

The defect is corrected in v1.0.8. The update also addresses the closely related presentation, cache and asynchronous row-binding issues below. The entire expanded suite passes **164/164 tests**. All changes remain on-device; the existing package and signing certificate are preserved.

## Verified evidence

| Verification | Result |
|---|---|
| Original v1.0.7 source/test copy | Matches the retained release source |
| Original v1.0.7 APK SHA-256 | `3af3cf9ea70b5e7673fc6ef2ea79e76ff9f1cf746af8cbe5d15c8c630eb0eaaa` |
| v1.0.7 regression tests | 154/154 |
| v1.0.8 expanded regression tests | 164/164 |
| v1.0.8 APK SHA-256 | `a70e1f26b3512bc4223b65effd87252ab59ba9992e2e5cbdee7f3d3be98310a8` |
| Package/version | uk.jj.torusfilemanager · 1.0.8 · versionCode 9 |
| Android | minSdk 30, targetSdk 35 |
| Signing | v2 and v3 verified with original RSA 3072-bit certificate |
| Certificate SHA-256 | `64fc37f3a0434c2940bb259bb4bee6be42c1f989cf4a6e630163ce13dcb76a5d` |
| Compiled permissions | MANAGE_EXTERNAL_STORAGE and USE_BIOMETRIC; no INTERNET |
| Backup and Torus tag | Backup disabled; separate discovery intent-filter present |
| Offline source build / alignment | Passed |
| Normal Gradle / release lint | Official Android Gradle Plugin 8.7.3 not available in the offline cache |
| Android test source | Compiled; includes independent landscape and portrait H.264 fixtures and assertions for actual native thumbnail decoding |
| Fixture integrity | Both 2-second H.264 videos independently decoded successfully using FFmpeg in the build environment |

The JVM policy and data-integrity checks do not execute Android's native media codec or graphical interface. The supplied Android instrumentation assertions cover native media decoding when run through the Android test runner; their source compilation is not reported as an executed codec test.

## Findings and completed corrections

1. **Confirmed — Missing video thumbnails (v1.0.7).** The local file adapter checks only image extensions and calls ImageDecoder exclusively. MP4 cannot be previewed. v1.0.8 classifies common video containers and MIME types, then uses Android's native ThumbnailUtils.createVideoThumbnail with a scaled MediaMetadataRetriever fallback. Unsupported streams retain the ordinary file icon.
2. **Corrected — Thumbnail format coverage.** Case-insensitive recognition of MP4, M4V, MOV, MKV, WebM, AVI, 3GP, MPEG, TS and other common containers. Recognition means an attempt to decode, not a guarantee of decoder support for every container/codec.
3. **Corrected — Grid and split browsing.** Both local list and grid use the shared media pipeline; split panes also use a compact thumbnail-equipped row instead of text-only items.
4. **Corrected — Video identification.** A compact play indicator overlays successful video previews. Generic media icons remain until a frame is available.
5. **Corrected — Selection state.** The old path-only view tag could still match an earlier request when a row became selected. Every binding now owns its own cancellation token. Selected rows explicitly reset pending thumbnails and continue to display selection indicators.
6. **Corrected — Cached identity.** The previous key was only path and last-modified time. The new key includes identity metadata, file length, modification time, requested pixel size and media kind. Delivery rechecks current file identity.
7. **Corrected — Work queue and lifecycle.** Two workers, a bounded queue and explicit cancellation of discarded work. The memory cache is bounded at 16 MiB and failures are temporarily remembered to avoid repeatedly decoding unsupported files. Settings changes, app background, vault entry and memory-pressure callbacks clear pending previews/cache.
8. **Corrected — Storage-provider privacy.** Thumbnail requests to document providers are restricted to recognised local Android providers with explicit thumbnail support and read permission. When filesystem exclusions exist, provider thumbnails are conservatively withheld because provider document IDs may not map to excluded local paths. Other providers retain icons without automatic media download.
9. **Corrected — Exclusion handling.** Local media previews honour the existing thumbnail toggle, canonical folder exclusions and hidden-item policy. The cache and pending work are cleared on changes. Exclusions match whole folder boundaries rather than similarly named siblings.
10. **Corrected — Read-only thumbnail operation.** Generation reads a scaled frame; no video export, re-encoding, file alteration or persistent thumbnail file is required. The source remains unchanged.
11. **Corrected — Media tap and drag.** Local preview and fallback icon taps invoke normal file opening/selection; long-press continues to use the original drag/selection behaviour.
12. **Corrected — Visual polish from supplied screenshot.** Added a transparent six-dp gap between file cards, rounded thumbnail frames, more space between preview and filename, more useful grid preview height, and friendly labels replacing the internal storage root name “0”. Private workspace also uses its descriptive label.
13. **Corrected — Settings and help consistency.** The thumbnail preference is labelled “Image and video thumbnails”; the walkthrough now explains local media previews. Existing preference values are preserved on update.

## Regression coverage

All inherited file, archive, recovery, editor, vault, provider journal, session authorisation and help-data tests remain green. Important previously fixed behaviours include historical TAR timestamps; cancellation at publication; staging ownership; verified same-volume and cross-volume moves; mixed encodings and line breaks; encrypted ZIP; vault backup, recovery and password rotation; and app/help state definitions.

The ten new JVM cases check Samsung-style MP4 filenames, uppercase extensions and common video/MIME eligibility; image and non-media classification; thumbnail size limits; whole-directory exclusion boundaries and path normalisation; cache identity changes; local-provider restrictions and refresh generations; ordinary TAR/7z full-stream verification; and rejection of an incomplete GZIP without creating output.

The independent source inspection also verifies that the Vault information button and banner spacing, nine-page walkthrough, storage access choices, original encryption parameters and privacy-first manifest remain in place.

## Further refinements (not confirmed defects)

1. Profile time-to-first-thumbnail and memory on very large media libraries; increase the cache budget only if measured benefit justifies the additional RAM.
2. Optionally add video duration and dimensions in detailed file rows using bounded local metadata reads; avoid reading them for every off-screen file.
3. Offer user-selectable fit versus crop presentation for portrait thumbnails, while retaining the current compact default.
4. Improve external-provider thumbnail policy with explicit user-controlled provider consent and mapped folder exclusions, without unintentionally fetching cloud files.
5. Keep the existing generic fallback for unknown codecs; provide a concise optional reason in file properties rather than showing repetitive error prompts.
6. Continue independent archive producer compatibility checks and normal Gradle/lint verification when the required official build inputs are available.

These are enhancements or additional validation, not newly reproduced bugs. No new failure was observed in the 164 executed JVM tests. The APK is built and signed with the original certificate; no claim that automated JVM tests alone exhaust every Android codec, document provider or rendered UI configuration is made.

## References for native API behaviour

- Android ThumbnailUtils: https://developer.android.com/reference/android/media/ThumbnailUtils
- Android MediaMetadataRetriever: https://developer.android.com/reference/android/media/MediaMetadataRetriever
- Android ContentResolver: https://developer.android.com/reference/android/content/ContentResolver
