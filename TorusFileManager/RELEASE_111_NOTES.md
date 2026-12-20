# Revision 11 — rename and export fixes

Torus File Manager 1.0.11 · version code 12 · Developed by Jonathan Jackson ©

## What changed

- Renaming an item so that only the letter case changes (for example `Abc.txt` to `abc.txt`) now works on Android's shared phone storage. That storage ignores letter case, so the new name was seen as an existing file and the rename stopped with "Destination already exists". Torus now confirms it is the same item and renames it in two steps through a temporary name in the same folder, putting the original name back if the second step fails. Batch rename and its roll-back use the same route. A genuinely different file with the same name is still never replaced.
- Exports saved through Android's document picker (such as a decrypted copy from the Vault) now tell the picker the real file type from the file name instead of "unknown binary". When a file of the same name already exists, Android now names the copy like `Garden (1).png` instead of `Garden.png (1)`, so it still opens as a photo.

No permissions, settings, Vault data format, package name or signing key have changed.
