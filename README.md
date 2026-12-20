<p align="center"><img src="screens/torus-file-manager-icon.svg" width="96" height="96" alt="Torus File Manager icon"></p>

<h1 align="center">Torus File Manager</h1>

<p align="center"><b>A private file manager with an encrypted vault.</b><br>A free Android app. No adverts, no tracking, no internet access.</p>

<p align="center"><a href="https://torusapps.com/torus-file-manager/"><b>Download Torus File Manager APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/torus-file-manager/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/torus-file-manager-1.webp" width="220" alt="Torus File Manager screen 1"> <img src="screens/torus-file-manager-2.webp" width="220" alt="Torus File Manager screen 2"> <img src="screens/torus-file-manager-3.webp" width="220" alt="Torus File Manager screen 3"></p>

## Open source

Torus File Manager is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`TorusFileManager/`](TorusFileManager/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds Torus File Manager from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on Torus File Manager by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd TorusFileManager
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
python3 ../.github/verify_apk.py TorusFileManager.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

## About Torus File Manager

Torus File Manager browses your phone, a private workspace, USB drives, SD cards and document providers, with tabs and a split view. Every copy and move is checked with SHA-256 before it is published, deleted files go to a recycle bin, and an encrypted vault keeps private copies. It has no internet permission at all.

### Browsing

- **Every place your files live:** Phone storage, a private workspace, USB drives, SD cards and document providers such as cloud apps you already have.
- **Tabs and split view:** Keep several folders open and move files between two side by side.
- **List or grid:** Thumbnails for photos and videos, file sizes, dates and sorting.
- **Favourites, tags and recents:** Find the folders and files you use most.

### Safe file handling

- **Checked copies and moves:** Files are copied to a temporary file, checked with SHA-256, and only then given their name. An existing file is never overwritten.
- **Recycle bin:** Deleted items are kept for 30 days by default and can go back where they came from.
- **Recovery ledger:** If a transfer is interrupted, the ledger shows what happened and what can be resumed or undone.
- **Batch rename:** Preview new names before anything changes, and roll back if a step fails.

### Archives and previews

- **Archives:** Browse, extract and verify ZIP, 7z and TAR files, create them, including password-protected AES-256 ZIP files, and extract RAR files.
- **Previews:** Photos with pinch to zoom, videos, audio, PDF pages and text files.
- **Text editor:** Edit text files with their encoding and line endings kept, and a review before saving.
- **Share without hidden details:** Share a copy of a photo with its location and camera details removed.

### Tools

- **Storage analysis:** See what is using your space, folder by folder.
- **Clear-out helpers:** Large files, duplicates with matching SHA-256, empty folders and old downloads, all reviewed before anything is removed.
- **Search:** Search by name, type or tag, with an optional on-phone index for speed.
- **Compare and list folders:** Compare two folders, or export a list of what is in one.
- **App backups:** Save a copy of an installed app's APK file.

### Encrypted vault

- **Move or copy in:** Importing asks Move or Copy. Move deletes the original once its encrypted copy has been checked, so no plain copy is left behind.
- **AES-256-GCM:** Private copies are encrypted with a key protected by your password (Argon2id, 64 MB of memory per guess).
- **Tied to this phone:** The vault is also sealed with a key in your phone's security chip, so vault files copied off the phone cannot be opened or guessed anywhere else.
- **Limits on wrong passwords:** After three wrong passwords you wait before the next try, rising to 3 hours. You can also choose to erase the vault after 10 wrong passwords in a row.
- **Fingerprint unlock:** Optional, using your phone's own secure hardware.
- **Fingerprint step:** Optional, in place of fingerprint unlock. After your password, the phone asks for your fingerprint or screen lock, and only then is the password tried.
- **Strength meter:** Shows how long a new vault password would hold, against someone with your phone and against a copied backup.
- **Locks itself:** The vault locks when you leave it or after two minutes of no use, and blocks screenshots.
- **Encrypted backups:** Back up the vault and restore it on any phone with your password, without ever exposing the files.

### Make it yours

- **Themes:** Obsidian, light, AMOLED, ocean, forest or your own colours, saved as presets you can share.
- **Text and layout:** Font, text size, corner shape, icon size and spacing.
- **Motion:** Animation speed, reduced motion and haptic feedback.
- **App lock:** Optional device authentication whenever you return to the app.

## Download the Torus File Manager APK

- **Official download:** [torusapps.com/torus-file-manager](https://torusapps.com/torus-file-manager/), with the app's screens, release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/torus-file-manager/releases).
- **Needs:** Android 11 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | No |

Full details: [privacy policy](https://torusapps.com/torus-file-manager/privacy/) and [terms of use](https://torusapps.com/torus-file-manager/terms/).

---

Torus File Manager is developed by Jonathan Jackson and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
