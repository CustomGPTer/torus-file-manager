# Torus File Manager security

This page explains how Torus File Manager protects files in its vault, in plain terms, with pointers to the code so anyone can check it.

## What the vault protects against

- **Someone picking up your phone.** The vault opens only with its own password, with an optional fingerprint step.
- **Someone copying the vault's files.** Files in the vault are encrypted, and are useless without the password and your phone.
- **Guessing.** After three wrong passwords you must wait before the next try, the waits grow, and you can choose to erase the vault after 10 wrong tries (`VaultGuard.kt`).

## How the vault is encrypted

1. **The vault password is stretched with Argon2id** (64 MiB of memory and 3 passes, or 32 MiB and 4 passes on a phone short of memory) (`Vault.kt`, `HelpContent.kt`).
2. **Files are encrypted with AES-256-GCM**, which also detects any change (`Vault.kt`).
3. **A second lock in the phone's security chip.** The vault is tied to a key in Android Keystore (StrongBox where the phone has one), so copied vault files can't be attacked elsewhere (`VaultDeviceSeal.kt`).
4. **The fingerprint step** releases an extra key from Android Keystore before the password is tried (`VaultPresence.kt`, `VaultBiometrics.kt`).

## Permissions

All-files access (optional, for full file management), fingerprint (optional). No internet permission, no adverts, trackers or analytics. Android backup is switched off.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds Torus File Manager from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "Torus File Manager security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
