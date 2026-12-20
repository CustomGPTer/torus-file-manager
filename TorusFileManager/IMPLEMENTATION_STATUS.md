# Revision 6 — quality improvement register

Torus File Manager 1.0.6 · versionCode 7 · Developed by Jonathan Jackson ©

Disposition of the 40-point v1.0.5 audit. The original package, original release key, offline permissions and customisable theme system are retained. The register differentiates implemented software changes from acceptance activities and optimisation work; no unperformed verification is represented as passing.

| Audit item | Revision 6 disposition |
|---|---|
| 1. Copy cancellation | Fixed: cancellation is checked after the final publication status and before the destination move. Previous failing regression retained. |
| 2. Archive cancellation | Fixed: equivalent final check for archive publication. Previous failing regression retained. |
| 3. Stage reservation | Fixed: process-wide live reservations are not removed during pending inspection; existing active stages are excluded from user recovery. |
| 4. Commit phase UI | Publishing status disables pause/cancel and distinguishes final commit; a cancellation already requested is still checked before publication. |
| 5. Operation ownership | Application-process coordinator serializes jobs and startup reconciliation across activity instances; shared transfer ledger and registry lock. |
| 6. Retained stages | Cancellation message directs the user to recovery for potentially retained copies/items; recovery only lists inactive stages and refuses uncertain cleanup. |
| 7. Durability | Copy file output is flushed and synced; archives are synced before read-back; extracted file data is synced before publication. Actual power-loss persistence depends on the filesystem. |
| 8. Verification labels | Copy distinguishes content hashing from metadata/length-only checking. |
| 9. Planning performance | Reuse the verified source snapshot for capacity calculation instead of a separate full tree measurement. Further profiling of repeated full-tree hash passes remains an optimisation opportunity. |
| 10. Timestamp detail | Relative paths are retained for copy metadata differences, and item warnings are stored in the ledger. |
| 11. Cross-store progress | Verified-copy and source reconciliation/removal are explicit job stages; partial outcomes preserve recovery evidence. |
| 12. Registry write overhead | Durable per-member ownership writes retained deliberately; batching has not been introduced because recovery evidence must remain durable. Large-tree performance profiling remains distinct from correctness. |
| 13. Archive metadata report | Creation and extraction display affected entries and export the complete warning report. |
| 14. Missing metadata | Reports unavailable extraction timestamps rather than implying preservation. |
| 15. Capacity | TAR preflight allowance includes estimated headers/padding and existing workload bounds; compressed output capacity remains best-effort because ratios differ. |
| 16. Archive browsing | Virtual parent folders for implicit paths, bounded by entry count. |
| 17. Full archive verification | Explicit non-extracting complete stream verification, size checks, cancellation and result bytes. |
| 18. Interoperability | Ordinary external ZIP, concatenated GZIP, TAR and 7z regressions retained, plus full-read and virtual folder checks. Independent encrypted RAR/7z producer fixtures are not available in this environment. |
| 19. Needs-review | Evaluates current evidence and restores a planned state only when the original fingerprint matches and destination is absent. |
| 20. Committed-unverified | Explicitly retained as unverified unless the conservative existing move/rename fingerprint evidence proves the result; no unverified automatic undo. |
| 21. Journal lifetime | Shared application ledger, coordinated jobs and startup reconciliation; read-only incomplete journal policy retained. |
| 22. Recovery summaries | Small size/mtime-keyed summary sidecars for compacted journals; detailed items loaded only for a selected record, with safe fallback for missing/stale summaries. |
| 23. Durable warnings | Per-item timestamp warnings recorded durably in local transfer, resume and reverse transfer history. |
| 24. Provider history | Nested created/verified documents record individual append-only events before next steps, plus top-level verified outcomes. |
| 25. Provider report scale | Bounded append-only private report files, bounded previews and full report export; old preference reports remain readable. |
| 26. Provider stage ownership | Provider snapshots, local imports and restore verification trees claim registered members; uncertain cleanup remains recoverable. |
| 27. Provider folder naming | Dotted folder collisions use folder naming policy for provider snapshots and local workspace import. |
| 28. Provider names | Recovery evidence records requested and actual provider destination names; strict nested tree mismatch still retains original. |
| 29. Provider acceptance | Existing grant checks and expanded recovery code retained; acceptance procedure retained separately. |
| 30. Duplicate scan cleanup | Clean up aged app-owned duplicate database artifacts; opening failure removes its newly allocated database. |
| 31. Duplicate counters | Link skips, identity changes during hashing, unreadable items and partial results are distinguished. |
| 32. Comparison freshness | Recheck both file identities around verified hashing; unstable results reported separately. |
| 33. Comparison scale | 100,000 item and 16 MiB relative-path metadata limits per root; capped roots are explicitly partial and absence on capped roots is unconfirmed. |
| 34. Canonical index upgrade | Schema version increment rebuilds old cached path representations and preserves live search fallback. |
| 35. Search coverage | Live and indexed search distinguish skipped links, result limits and inaccessible counts. |
| 36. Theme/accessibility | Existing custom palette, typography, focus and heading controls preserved. Screen acceptance is separate from JVM tests. |
| 37. Opening/navigation | Existing two-second branded opening, docked bar, motion settings and adaptive launcher icon retained. |
| 38. Privacy/media | No new network permission or library; device smoke source extended for ledger review and warnings. |
| 39. Normal Gradle | Normal pinned Gradle source retained; offline SDK source build verified. Standard Gradle/lint depends on official Android Gradle Plugin 8.7.3 not available in this environment. |
| 40. Update acceptance | Existing release signing key, package and version continuity verified. Acceptance instructions maintained separately. |

The non-destructive regression additions use disposable files. All original source documents are retained when a transfer or archive job is cancelled before commit. The provider app may have its own semantics; Torus never removes provider originals before its required copy verification, and interrupted operations retain review evidence.

Release verification: the supplied JVM regression suite, including the three previous reproducible failures and new independent tests, is the authoritative automated check. The accompanying build handover records exact results, package and signature information.
