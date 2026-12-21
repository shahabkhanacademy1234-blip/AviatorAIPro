# Aviator AI Pro — Android source v0.3

## Implemented in source
- Kotlin + Jetpack Compose dark Android interface.
- User-started Android MediaProjection screen capture (Android consent prompt required).
- On-device Google ML Kit OCR on captured frames.
- Best-effort extraction of visible multiplier-like strings ending in x / ×.
- Local persistence of extracted/manual values using SharedPreferences.
- Historical average, minimum, maximum, below/above 2x counts, recent history and basic command chat.
- Start/stop monitoring controls.

## Limitations and honest status
This is a source implementation, **not a verified installable APK**. It has not been compiled or tested on a physical phone in this environment. OCR may miss, duplicate or misread multipliers, especially during animation or when the relevant text is obscured. Check and correct saved values.
Android requires the user to grant screen-capture consent. It cannot silently start monitoring just because a third-party game opens. Screen OCR reads visible pixels only; it does not connect to 1xBet private servers or access hidden/future results.
Past-round statistics cannot reliably predict the next round's minimum or maximum. No 0%-risk / 100%-win claim. No login, deposits, bets or cash-out automation. Screen images are processed locally, not uploaded.

## Build APK using GitHub Actions from a phone
1. Create a private GitHub repository.
2. Upload the contents of this project folder to the repository root.
3. Add the workflow shown below as `.github/workflows/build-apk.yml`.
4. Open Actions → Build Android APK → Run workflow.
5. Download the workflow artifact `aviator-ai-pro-debug-apk`, extract it, and install `app-debug.apk`.

## Local build
Requires JDK 17, Android SDK Platform 35 and Gradle 8.9. Run `gradle assembleDebug`.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## First test
1. Open app and tap Connect.
2. Accept Android's screen-sharing prompt.
3. Switch to the game and keep multiplier text visible.
4. Return to app to inspect captured OCR candidates.
5. Stop monitoring when finished. Manually correct any false reads.

## v0.3 reliability fix
- Registers the MediaProjection stop callback before creating the virtual display, as required on newer Android versions.
- Stops cleanly if Android does not create the screen-capture display.

## Further work before calling it production-ready
- Calibrate OCR to the exact Aviator screen layout and add a user review/confirm queue.
- Robustly detect round boundaries and test on different Android brands and screen sizes.
- Add floating overlay only after explicit overlay permission and device testing.
- Add secure optional AI backend if a user-supplied API key is provided.
