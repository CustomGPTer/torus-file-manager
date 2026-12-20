# Torus File Manager — thumbnail follow-up and quality audit

**Developed by Jonathan Jackson © · 7 December 2026**

## Result

The exact distributed v1.0.8 APK and its source handback were compared with the retained release. All **164 inherited JVM tests passed**. The report that video thumbnails remain absent was taken seriously: this is not the previous image-only eligibility defect, which revision 8 already addressed. The follow-up inspection found several remaining source-level failure paths through which a readable video could still be left with the generic icon.

Revision 9 corrects those paths and adds a practical diagnostic instead of silently treating every decoding failure as an ordinary icon. The expanded JVM suite passes **172/172 tests**. The precise decoder outcome on the reported phone/file has not been observed in the build environment, so this report does not claim that a particular Android codec failure was reproduced. The new in-app Thumbnail check is designed to identify it if a file still has no frame.

## Verified result

| Verification | Result |
|---|---|
| Original v1.0.8 APK SHA-256 | `a70e1f26b3512bc4223b65effd87252ab59ba9992e2e5cbdee7f3d3be98310a8` |
| Original source/test files | Match retained release |
| Original regression suite | 164/164 |
| Revision 9 expanded suite | 172/172 |
| New APK SHA-256 | `eed0a4feef18c93262cb6ca899a9305e850fa542bf3a3ad58d4c8b745aa734f0` |
| Package/version | uk.jj.torusfilemanager · 1.0.9 · versionCode 10 |
| SDK | minSdk 30, targetSdk 35 |
| APK signature | v2 and v3 verified; original RSA 3072-bit certificate |
| Signing certificate SHA-256 | `64fc37f3a0434c2940bb259bb4bee6be42c1f989cf4a6e630163ce13dcb76a5d` |
| Compiled permissions | MANAGE_EXTERNAL_STORAGE and USE_BIOMETRIC; no INTERNET |
| Backup/discovery | Backup disabled and separate Torus discovery intent-filter present |
| Assembly and alignment | Passed using offline SDK route |
| Normal Gradle/lint | Official Android Gradle Plugin 8.7.3 unavailable in offline dependency cache |
| Android instrumentation source | Compiled, now including native video decode and asynchronous row binding assertions |

The JVM suite exercises deterministic policy, file, archive, recovery and vault behaviour. It does not execute Android's native codec or render the real interface. The supplied Android instrumentation code exercises both the native decoding and row-binding path when run as an Android test; compilation is not presented as an executed decoder test.

## Completed corrections

1. **Confirmed source weakness — missing detailed identity attributes.** Revision 8 required FileOps.identity to succeed before submitting any thumbnail job. Readable shared storage can expose less metadata than an ordinary filesystem. A benign injected I/O failure now proves the lightweight File.length/lastModified fallback is used. It is confined to read-only thumbnails; strict file-operation checks are unchanged.
2. **Confirmed source weakness — empty frame handling.** The revision 8 fallback ran only when the platform thumbnail method threw an exception. An empty result could skip all alternatives. The new ordered PreviewAttempts chain advances on either an exception or an empty result and stops on cancellation.
3. **Corrected — file descriptor decoding.** The preferred video route opens the actual readable file in read-only mode and gives its descriptor to Android's media retriever, requesting a scaled frame. It no longer depends exclusively on a path-based native decoder.
4. **Corrected — independent alternative routes.** Android platform video thumbnail generation, the exact-path indexed MediaStore thumbnail, a path-based scaled retriever and a bounded full-frame descriptor fallback are tried when appropriate. The indexed lookup is confined to the currently readable file, checks its size and uses the returned local volume and ID. It does not scan the user's general media catalogue.
5. **Corrected — scale and memory limits.** Multiple representative scaled frame positions are attempted. Full-frame fallback is permitted only for dimensions within 4,000 × 4,000 and at most four million pixels, then resized to the existing bounded thumbnail size. Large video sources are never intentionally decoded as full-size heap bitmaps.
6. **Corrected — local document provider fallback.** Recognised local Android document providers may return a native thumbnail or a readable granted descriptor even if they do not advertise thumbnail support. Other providers still keep generic icons and are not automatically fetched. Existing exclusions and read grants remain enforced.
7. **Corrected — preview identity revalidation.** Size and modification time are checked before showing a preview. Known file-key disagreements reject a stale result; unavailable file keys no longer block a readable file. File operations retain their original stronger verification.
8. **Corrected — unnecessary canonical-path barrier.** The canonical path is evaluated when folder exclusions actually exist; if an exclusion cannot be checked, the preview is withheld. The existing thumbnail toggle, hidden-file policy and symbolic-link policy continue to apply.
9. **Corrected — silent negative cache.** A visible failed request gets one bounded retry. Failure entries are shorter-lived and explicitly refreshable; cancelled or recycled rows do not accept previous results.
10. **Corrected — memory pressure.** The visible decode queue is not discarded merely because the system asks to trim the cache. Cache trimming releases memory while allowing current bounded work to finish. Background and privacy-setting changes still cancel requests.
11. **Added — Refresh media thumbnails.** Available from the local Files menu and Appearance settings. Clears cached success/failure results and resubmits visible previews.
12. **Added — per-file Thumbnail check.** From a media file's Properties / checksum dialog, choose Thumbnail check. It honours your privacy settings, explains if previews are disabled/excluded/unreadable, attempts the local decoder chain, and displays the actual generated frame and successful method or the non-sensitive failure categories.
13. **Updated help.** The guide explains refresh and diagnosis for missing previews. Prior list/grid/split layouts, play badges, selected-item checks and rounded card spacing are retained.

Torus's own thumbnail cache is still memory-only, and no new permissions, persistent thumbnail files or network libraries are introduced. A local system MediaStore/provider may use Android's own media cache when that alternative is called; the app honours its exclusions and does not request previews from unrecognised/cloud providers.

## Regression coverage

All 164 inherited tests passed again, covering the previously fixed historical TAR issue, regular archives, cancellation before publication, encrypted ZIP, same-/cross-store transfer, stage ownership and recovery, editor encodings and line breaks, vault encryption and backups, and help/thumbnail policy.

The eight new JVM cases verify:

1. An empty frame advances to another decoder.
2. A decoder I/O exception advances to a successful alternative.
3. Cancellation aborts the chain rather than starting another decoder.
4. All failed methods give honest explicit diagnostic categories.
5. Readable ordinary files remain eligible if NIO attribute lookup fails.
6. Missing files and directories are rejected.
7. Known changed file identity, length and timestamps reject a stale preview; unavailable file keys are tolerated only when other evidence matches.
8. Oversized or invalid full-frame dimensions are rejected, while typical phone-screen dimensions are eligible.

The Android test source retains independently generated portrait and landscape H.264 fixtures and adds an asynchronous, actual ImageView-binding assertion checking image visibility, fallback visibility and video badge, then resetting the row. The instrumentation source compiles.

## Practical next step if a particular video remains an icon

1. Update to 1.0.9 and verify the installed version in Settings → About.
2. Open Files and choose More → Refresh media thumbnails. Verify Image and video thumbnails is switched on in Appearance.
3. If an affected video still shows an icon, open its Properties / checksum and choose Thumbnail check. The result distinguishes disabled/excluded previews, unreadable files, no-frame responses and decoder exceptions. It also indicates whether a successful fallback generated a frame.

The update hardens the remaining known software failure paths; the diagnostic provides actual evidence if the reported media still cannot be previewed, rather than requiring further guesswork. No other JVM regression failure was observed.

## Android API references

- MediaMetadataRetriever: https://developer.android.com/reference/android/media/MediaMetadataRetriever
- MediaStore.MediaColumns: https://developer.android.com/reference/android/provider/MediaStore.MediaColumns
- ThumbnailUtils: https://developer.android.com/reference/android/media/ThumbnailUtils
