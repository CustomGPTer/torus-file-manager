# Revision 12 — vault password protection

Torus File Manager 1.0.12 · version code 13 · Developed by Jonathan Jackson ©

## What changed

- **Limits on wrong vault passwords (VaultGuard.kt).** After three wrong passwords in a row the vault makes you wait before the next try: 30 seconds, 1 minute, 5 minutes, 15 minutes, 30 minutes, 1 hour, then 3 hours for every wrong password from the tenth on. The right password must wait too. Waits are timed with the phone's monotonic clock, so changing the clock does not shorten them, and a restart of the phone starts the current wait again in full. A correct password or fingerprint unlock clears the count. The record is kept in the app's private storage (`vault-guard`), outside the vault folder; a damaged record is treated as the longest wait, never as no limit.
- **Optional erase after 10 wrong passwords.** Off by default. It can only be switched on or off from inside an unlocked vault, so someone without the password cannot turn it off before guessing. When it triggers, every vault record and the fingerprint key are deleted.
- **Vault tied to the phone's security chip (VaultDeviceSeal.kt).** The vault identity (the password-wrapped data key) is now also sealed with an AES-256-GCM key in the Android Keystore, held in StrongBox where the phone has it (Galaxy S23/S25) and otherwise in the trusted execution environment. The key cannot be exported. Vault files copied off the phone cannot be opened or password-guessed elsewhere. New vaults are sealed when created; existing vaults are sealed the first time they are unlocked on 1.0.12, after the new identity is checked to open with the same password and data key. The data key, and every encrypted file, are unchanged.
- **Backups stay portable.** Verified encrypted backups and recovery copies carry the password-only identity, so they restore on any phone with the vault password, and the restored vault is then sealed to that phone. If a sealed vault's phone is reset or replaced, the backup is the way back.
- New vaults now use a random 256-bit data key wrapped by the password (the format already used after a password change) instead of a key derived directly from the password.
- Vault screen: new "Erase after 10 wrong passwords" and "Tied to this phone" rows. The vault information screen explains both.

## Verification

206 of 206 JVM tests pass, including 11 new checks in Release112Test (wait schedule, restart and clock-change handling, damaged record, erase on and off, success reset, sealed vault refused on another device, portable backups, upgrade of existing and original-format vaults, password change and fingerprint unlock). Lint: 0 errors. On an Android 11 emulator, 1.0.12 installed over 1.0.11: four wrong passwords produced the 30-second wait, the right password was refused during it, the existing vault was sealed on unlock with its file intact, relocked and reopened through the Keystore, and the exported file matched the original byte for byte.

No new permissions. Package and signing key unchanged.
