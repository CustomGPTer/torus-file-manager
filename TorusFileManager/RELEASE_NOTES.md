# Revision 7 — Guided experience and Vault clarity

Torus File Manager 1.0.7 · version code 8 · Developed by Jonathan Jackson ©

## What changed

- Nine full-window first-run helper screens replace the old text-only popup sequence. Every page includes a themed illustration, clear explanations of the real controls, step progress, back/next, optional skip, and a final storage choice. Content scrolls above a docked control footer, respects appearance and text settings, and has restrained motion.
- The tour explains privacy, the private workspace versus shared phone storage, tabs, folder breadcrumbs, all primary file controls, copy/cut/paste, selection, split view, recycle and recovery, tools, encryption and personalisation.
- First-run progress is retained when the app is interrupted. Already onboarded users can replay the guide from Settings → User guide or use Files → More → Help with file controls. Provider folders also expose storage help.
- Files now separates the active tabs from the current folder location with clear captions, spaced controls, differentiating selected-tab appearance, explicit accessible descriptions, and compact touch targets. The toolbar and header have spacing. An empty private workspace explains why it is empty and offers storage browsing and contextual help. If the person chooses shared storage and grants access, Torus opens internal storage when they return.
- The Vault banner has a 14dp bottom margin before the first action, separate from row spacing; its upper-right circled information button opens a full-window, theme-aware explanation.
- Vault security information describes AES-256-GCM, its 128-bit authentication tag and PBKDF2-HMAC-SHA-256 (310,000 iterations, random salt). It explains the importance of a long unique passphrase, local protection, encrypted copies, backups and recovery. No system promises that encryption is impossible to defeat.
- The existing cryptographic parameters are unchanged; the technical details screen and Vault implementation share the same constants. No vault migration, key replacement, new permission or network SDK.

## Verification

The full Kotlin/JVM regression suite includes new checks for the nine guide pages, tab/location help, storage and control explanations, security facts matching the implemented parameters, and vault round-trip compatibility. The Android instrumentation source includes guided-screen navigation and Vault information screen checks.

For the cryptographic definitions, see NIST FIPS 197 (https://csrc.nist.gov/pubs/fips/197/final), SP 800-38D (https://csrc.nist.gov/pubs/sp/800/38/d/final) and SP 800-132 (https://csrc.nist.gov/pubs/sp/800/132/final). They are references to standard algorithms and techniques, not an independent certification of Torus.

Revision 6's full implementation register remains in IMPLEMENTATION_STATUS.md for historical continuity.
