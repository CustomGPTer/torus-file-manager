// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

/** Offline, versioned help content. Illustrations use the same labels as the real interface. */
object HelpContent {
    data class Tip(val label:String,val explanation:String)
    data class Page(val id:String,val eyebrow:String,val title:String,val intro:String,val visual:String,val tips:List<Tip>,val takeaway:String)
    val pages=listOf(
        Page("welcome","01 · PRIVACY BY DESIGN","Meet Torus","Your files, beautifully organised. A powerful file manager that puts you in control.", "welcome",listOf(
            Tip("Local by design","No accounts, ads, analytics or internet permission. Your files stay on your device unless you choose to share or export them."),
            Tip("Built for everyday use","Home, Files, Vault, Tools and Settings are always accessible from the bottom navigation."),
            Tip("You're in control","Choose how much storage access to allow. You can change your choice later.")),"Take a quick tour, or skip and explore at your own pace."),
        Page("storage","02 · LOCATIONS","Choose where to browse","An empty workspace is normal on a fresh install. It is not your entire phone storage.","storage",listOf(
            Tip("Private workspace","A local folder belonging to Torus. It starts empty and needs no broad file permission."),
            Tip("Internal storage","From Home, open Internal storage to browse Downloads, Documents, Pictures and other accessible device folders. Android may ask you to allow shared-file access."),
            Tip("Choose a folder","Use Android's document picker to grant access to only a particular folder or a supported storage provider.")),"Open Home → Locations whenever you want to change storage."),
        Page("navigation","03 · FILES","Tabs and folder paths","The two top navigation rows do different jobs. The first switches tabs; the second shows your location.","navigation",listOf(
            Tip("● Active tab","The dot marks the tab you're using. Tap another tab to switch without losing its folder location."),
            Tip("+ New tab","Open a second independent tab starting in the current folder. Navigate it to another location; use × to close the selected tab."),
            Tip("↑ Parent folder","Move one folder level up. At your storage root, it returns to Home."),
            Tip("Folder path","Tap a folder name in the lower row to jump directly to that part of the current path.")),"Example: keep Downloads in one tab and Documents in another."),
        Page("controls","04 · FILES","Your everyday controls","The buttons at the top are shortcuts to the most useful file management actions.","controls",listOf(
            Tip("Search","Find files by name, extension or tag within the current local folder; provider folders support name filtering."),
            Tip("⋮ More","Open additional actions such as select all, recycle bin, undo, recovery, storage access and refresh."),
            Tip("New","Create a folder or text file, or import a file using Android's picker."),
            Tip("Sort","Change how files are ordered. Grid / List changes their presentation. Supported local images and videos display thumbnails when enabled. Use More → Refresh media thumbnails, or Properties → Thumbnail check if a preview is missing."),
            Tip("Split","Show two folders together for convenient navigation and transfers.")),"The toolbar stays simple; advanced features are in the menus."),
        Page("transfer","05 · ORGANISE","Select, copy and move","First select your files, then choose the action and destination.","transfer",listOf(
            Tip("Select files","Long-press a file to begin selection, then tap additional items. The action menu shows what you can do."),
            Tip("Copy or Cut","Copy keeps the original; Cut prepares a move. Open another folder or tab and choose Paste."),
            Tip("Conflicts and recovery","Torus asks before resolving name conflicts. The recovery ledger records interrupted transfers and verified undo where available."),
            Tip("Recycle bin","Use the recycle bin for recoverable deletions. Permanent deletion cannot be undone.")),"Split view and tabs make transferring between folders easier."),
        Page("tools","06 · POWER TOOLS","Find more. Manage less.","The Tools screen brings useful storage and file utilities together.","tools",listOf(
            Tip("Search and organise","Use search, tags, favourites and recent files. An optional local index can accelerate name searches."),
            Tip("Storage intelligence","Inspect storage, look for large files, compare folders, and review matching SHA-256 duplicate groups before deleting anything."),
            Tip("Archives and previews","Create ZIP, encrypted ZIP, TAR and 7z archives, browse supported archives, and open supported documents, images, audio and video."),
            Tip("Recovery","Review previous file operations and interrupted transfers before taking further action.")),"Tools are on-device and designed to leave originals alone until you choose an action."),
        Page("vault","07 · SECURE VAULT","Protect what matters","The Vault stores authenticated encrypted copies in Torus's private storage.","vault",listOf(
            Tip("Create a vault","Choose a strong, unique password. Longer is better; a lost password cannot be reset by Torus."),
            Tip("Import into vault","Select files in Files and choose Import into encrypted vault. Move (the default) deletes each original once its encrypted copy is checked; Copy keeps the original where it was."),
            Tip("Lock and export","Lock when finished. An exported decrypted copy is an ordinary file, so keep it somewhere safe."),
            Tip("Back up safely","Create a verified encrypted backup before uninstalling or changing phones. Keep the password separately.")),"Tap the information ⓘ button on the Vault banner for the encryption details."),
        Page("customise","08 · MAKE IT YOURS","Your file manager, your style","Torus is fully customisable without changing your files.","customise",listOf(
            Tip("Appearance","Choose a theme or customise individual colours, text size, font, corner shape and interface density."),
            Tip("Motion and accessibility","Adjust animation speed, reduce motion and choose text size, icon size and interface spacing."),
            Tip("Privacy settings","Control history, hidden files, temporary shares, vault timeout and whole-app authentication.")),"Settings → User guide lets you replay this tour at any time."),
        Page("ready","09 · READY","You're ready to explore","Start with Home or choose a storage location. Every feature remains available from the bottom navigation.","ready",listOf(
            Tip("Home","Your locations, storage summary, favourites and recent items."),
            Tip("Files","Browse, search, organise and transfer files."),
            Tip("Vault · Tools · Settings","Protect private copies, use advanced utilities and customise Torus.")),"No permission is required to use the private workspace. You can choose storage access only when you need it.")
    )
    fun page(index:Int)=pages[index.coerceIn(0,pages.lastIndex)]
    fun index(id:String)=pages.indexOfFirst{it.id==id}.coerceAtLeast(0)
}

/** Parameters used by the vault itself, and the same facts shown in its information screen. */
object VaultSecurityInfo {
    const val KEY_BITS=256
    const val TAG_BITS=128
    const val IV_BYTES=12
    /** Argon2id: 64 MB and 3 passes, or 32 MB and 4 passes on a phone short of memory. */
    val KDF_CHOICES=listOf(Argon2.Params(65536,3,1),Argon2.Params(32768,4,1))
    const val KDF_NAME="Argon2id"
    /** Older vaults only, read once to upgrade them. */
    const val LEGACY_KDF_ROUNDS=310_000
    const val SALT_BYTES=16
    const val LEGACY_KDF_NAME="PBKDF2WithHmacSHA256"
    const val CIPHER_NAME="AES/GCM/NoPadding"
    val title="AES-256-GCM"
    val summary="Authenticated encryption · Local protection"
    val sections=listOf(
        HelpContent.Tip("One of the strongest standard encryption choices","AES-256 uses the largest key length defined by the AES standard. A uniformly random 256-bit key has 2²⁵⁶ possible values; exhaustive key search is not practical with current known computing methods. AES-256 is widely trusted for protecting sensitive data."),
        HelpContent.Tip("Confidentiality and integrity","Galois/Counter Mode (GCM) encrypts your data and uses a 128-bit authentication tag to detect altered encrypted records. Torus also encrypts file names and metadata associated with vault items."),
        HelpContent.Tip("Password protection","Torus uses Argon2id with 64 MB of memory, 3 passes and a random salt to derive a 256-bit key. Argon2id needs a large block of memory for every guess, which makes guessing on graphics cards or special hardware far slower. Vaults made with older versions switch over the next time you unlock them. A weak or reused password still makes a vault less secure."),
        HelpContent.Tip("Make your vault harder to access","Use a long, unique passphrase, ideally at least 16 characters, and keep it somewhere safe. The password cannot be recovered or reset by Torus. Optional biometric unlock is bound to the device; keep your password for recovery."),
        HelpContent.Tip("Limits on wrong passwords","After three wrong passwords, Torus makes you wait before the next try: 30 seconds, then 1 minute, rising to 3 hours after nine or more. Restarting the phone or changing its clock does not shorten a wait. You can also choose to erase the vault after 10 wrong passwords in a row; this is off unless you turn it on. If the record of wrong tries is ever deleted, the longest wait applies instead of the count starting again."),
        HelpContent.Tip("Fingerprint step (optional)","Turn this on in the vault and the phone asks for your fingerprint, face or screen lock after you type the password, and only then is the password tried. The phone's security chip enforces it, so passwords cannot be tried without you. If the phone's screen lock is ever removed, the chip deletes the key and the vault can only be restored from a verified encrypted backup, so make a backup first."),
        HelpContent.Tip("Tied to this phone","The vault's key is also sealed with a key held in this phone's security chip, which can never be copied out. Vault files copied off the phone cannot be opened or password-guessed on another device. On Android 15 and later that chip key also works only while the phone is unlocked. Verified encrypted backups are not tied to a phone and restore anywhere with your password, so a copied backup is protected by the password alone: keep backups off the phone."),
        HelpContent.Tip("Know the limits","No encryption should be described as unbreakable. Protection also depends on your passphrase, device security and keeping the vault locked when not in use. Torus does not claim independent cryptographic certification."),
        HelpContent.Tip("Encrypted copies and backups","Importing with Move deletes the original file once its encrypted copy is checked; with Copy the original file stays. Exporting a decrypted copy creates an ordinary file. Keep a verified encrypted backup and your password before uninstalling or replacing the device.")
    )
}
