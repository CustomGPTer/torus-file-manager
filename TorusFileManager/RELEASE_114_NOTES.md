# Torus File Manager 1.0.14 (code 15)

Settings tidy-up, 7 December 2026. Developed by Jonathan Jackson ©

- Settings › Appearance: the seven custom colour rows (Background, Surface / cards, Accent / folder icons, Primary text, Secondary text, Selected file background, Warning accent) now sit inside a "Custom colours" drop-down row.
- The drop-down is closed each time the app starts. Tapping the row shows or hides the colours in place (▸ closed, ▾ open) without redrawing or scrolling the screen. While Settings is redrawn in the same session (for example after picking a colour) it stays as the user left it.
- TalkBack reads the row as "Custom colours" with its Expanded or Collapsed state.
- The contrast check row, themes and every other setting are unchanged. Saved colours are not touched.

Checks: ./gradlew assembleRelease testReleaseUnitTest lintRelease succeeded; 216 of 216 JVM tests pass (LC_ALL=C.UTF-8); lint 0 errors. Signed with the original key (certificate SHA-256 64fc37f3…76a5d). Not run on an emulator for this revision: the build machine had no hardware acceleration.
