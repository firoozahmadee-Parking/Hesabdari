# Hesabdari — Native Android

This directory is the isolated workspace for the Kotlin/Jetpack Compose Android rebuild.

## Preservation rules
- Keep the existing `index.html` web bundle unchanged.
- Do not modify the original `parking-accounting` repository.
- Port and verify all accounting features before calling the native app complete.

## Planned architecture
- Kotlin + Jetpack Compose
- Room for offline-first local data
- Encrypted backup and restore
- Native PDF generation and preview
- Stable release signing for upgrade installs

The APK size target is under 10 MB, but the measured build size and feature completeness take priority over an unverified promise.
