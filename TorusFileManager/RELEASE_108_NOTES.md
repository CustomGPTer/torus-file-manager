# Revision 8 — Media thumbnail correction

Torus File Manager 1.0.8 · version code 9 · Developed by Jonathan Jackson ©

- Fixed video thumbnail omission in the local Files list and grid; MP4 screen recordings now enter the native video-frame preview pipeline. Common containers and video MIME types are recognised, with a generic icon if the Android codec cannot decode a frame.
- Added previews to split-folder rows and supported local document-provider rows. Unrecognised or cloud providers are not automatically fetched for media thumbnails.
- Two bounded decode workers, unique cancellable row bindings, a 16 MiB memory-only cache, metadata-based invalidation and cancellation on lifecycle/privacy changes. Selected items retain their checkmarks.
- Rounded thumbnail frames, video play indicators, clearer spacing between list cards and friendly storage root labels, including Internal storage and Private workspace.
- Settings → Appearance → Image and video thumbnails uses the previous thumbnail preference; existing exclusions are honoured.
- Added two original H.264 test fixtures (portrait and landscape) only in Android test assets; independent FFmpeg decoding verifies the fixtures. Android instrumentation source includes native decoder assertions.
- The complete 164-test JVM regression suite passes. The source and APK were built using the included offline SDK route. The release key, vault format, package, offline permissions and Torus discovery filter remain unchanged.

Thumbnail reference APIs: Android ThumbnailUtils, MediaMetadataRetriever and ContentResolver. Preview availability is dependent on Android codec support and the selected provider's advertised capability.

Previous revision 7 notes and revision 6 implementation register are retained for continuity.
