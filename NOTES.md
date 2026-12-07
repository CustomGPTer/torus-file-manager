## Torus File Manager 1.0.13

A stronger lock on the vault password.

- The vault password is now protected with Argon2id, the modern standard for password protection. Every guess needs 64 MB of memory, which makes guessing on graphics cards or special hardware far slower, including against an encrypted backup copied off the phone.
- Your existing vault switches over automatically the first time you unlock it on 1.0.13. Nothing to re-import, and your files are untouched.
- Encrypted backups made with older versions still restore.

Download TorusFileManager.apk below, or from https://torusapps.com/torus-file-manager/
