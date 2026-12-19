# Wingman

An Android bubble that floats over dating apps. Tap it and it reads the screen with Claude and pops up tips:
things to say, a warning when a profile is off your type, a heads-up when your own message reads as desperate,
next moves in chats, scam warnings, profile and photo coaching, and a daily time limit.
You always type and send everything yourself; the app never swipes or sends.

Your type, About me and Claude API key are stored only on your phone, in the app's settings.

## Install
Download `Wingman.apk` from the latest [release](../../releases/latest) on your phone and open it.
After that the app checks this repo for new releases and offers to update itself.

## Build
`./build.sh` (needs `aapt`, `apksigner`, `zipalign`, `dalvik-exchange` and a JDK). Pushing to `main` with a higher
`versionCode` in `AndroidManifest.xml` makes GitHub Actions build, sign and publish a new release
(needs the `KEYSTORE_B64` secret).

## Updating
Open Wingman: it checks this repo's latest release and offers new versions itself.
You can also tap Settings > Check for updates.
