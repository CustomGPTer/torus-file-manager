# Revision 13 — Argon2id vault passwords

Torus File Manager 1.0.13 · version code 14 · Developed by Jonathan Jackson ©

## What changed

- **Argon2id for the vault password (Argon2.kt).** The key that unlocks the vault is now made with Argon2id (RFC 9106, version 1.3) using 64 MB of memory, 3 passes and a random 16-byte salt, in place of PBKDF2-HMAC-SHA-256 with 310,000 iterations. Every password guess now needs 64 MB of memory, which makes guessing on graphics cards or special hardware far slower, including against an encrypted backup copied off the phone. A phone that cannot spare 64 MB falls back to 32 MB and 4 passes; the setting used is stored with the vault.
- **Argon2id and BLAKE2b are built into the app** (about 16 KB), so no large crypto library was added. Both are checked against the RFC 9106 test vector and against Bouncy Castle across many inputs in the unit tests (Bouncy Castle is used by the tests only, not shipped).
- **New identity format TORUSV04**: salt, memory, passes and lanes, then the AES-256-GCM-wrapped data key (the header is bound into the wrap as authenticated data), then the identity proof. Settings outside safe limits are refused.
- **Existing vaults switch over on the next unlock.** After the right password, the vault writes a new Argon2id identity, checks that it opens with the same password and the same data key, then replaces the old one. Encrypted files and the data key are unchanged; the security-chip seal is kept. The slow work runs outside the vault lock.
- **Older backups still restore** (PBKDF2 identities are still read), and the restored vault is switched to Argon2id when it is first unlocked.
- If the phone runs out of memory while checking a password, it is reported as such and not counted as a wrong password.
- Vault information screen: the password section now describes Argon2id; the standards note lists RFC 9106 (Argon2).

## Verification

216 of 216 JVM tests pass, including 10 new checks in Release113Test (RFC 9106 vector, BLAKE2b and Argon2id against Bouncy Castle, new vault, upgrade of sealed and unsealed older vaults, older backups, password change, tampered settings, low-memory fallback). Lint: 0 errors. On an Android 11 emulator, 1.0.13 installed over 1.0.10 (whose vault used the original PBKDF2 format): the vault opened with its password, its identity was rewritten as a phone-sealed Argon2id identity, a wrong password was refused and counted, the right password reopened it and cleared the count, and the exported file matched the original byte for byte. The information screen shows the new Argon2id wording and RFC 9106.

No new permissions. Package and signing key unchanged.
