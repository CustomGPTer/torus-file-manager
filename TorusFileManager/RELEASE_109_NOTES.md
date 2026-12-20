# Revision 9 — Video thumbnail reliability and diagnostics

Torus File Manager 1.0.9 · version code 10 · Developed by Jonathan Jackson ©

- Video decoding now prefers a read-only file descriptor and advances through alternate native paths on both exceptions and empty results. Alternative routes include the Android platform thumbnail, exact-path indexed local media thumbnail, path-based scaled retriever and a bounded full-frame fallback for modest video dimensions.
- Read-only thumbnail identity checks tolerate unavailable advanced filesystem attributes while still comparing size, modification time and known file identity. The strict normal transfer and recovery checks are unchanged.
- Recognised granted local document providers can use a descriptor preview fallback if they have no advertised native thumbnail. Privacy folder exclusions and explicit grants still apply.
- Visible thumbnail failures receive one retry. Memory trimming releases cached frames without prematurely discarding the active bounded queue. Cache and privacy lifecycle behaviour remain local.
- More → Refresh media thumbnails and Settings → Appearance → Refresh media thumbnails allow immediate retry.
- Media file Properties / checksum → Thumbnail check diagnoses the actual decoder result or the precise setting/exclusion/access reason. It displays the generated frame if available.
- The new 172-test JVM suite passed. The native decoder and asynchronous ImageView-binding test source compiles, using the existing independent portrait and landscape H.264 test fixtures.
- Package name, original signing certificate, vault data, privacy settings, original permissions and Torus discovery filter retained. No new runtime library or INTERNET permission.

The application cache remains memory-only. The Android local MediaStore alternative may use the system's own media cache. Unknown/cloud providers are not automatically fetched.

See QUALITY_AUDIT_109.md for the completed code corrections and the verified test scope.
