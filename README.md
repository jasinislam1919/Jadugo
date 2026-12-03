# Jadugo FB

Jadugo FB is an Android creator assistant for preparing Facebook and Facebook Lite content. It stores drafts locally, schedules publishing reminders, and hands selected media and captions to the installed Facebook app for the user to review and publish.

## Features

- Pick videos and photos with Android's document picker.
- Prepare a Reel handoff for a selected video and caption.
- Share to Facebook / Facebook Lite, with Android Sharesheet fallback.
- Save captions and media references as local drafts.
- Schedule local publishing reminders with Android AlarmManager.
- Restore future reminders after device reboot.
- Optional Accessibility helper that only detects when Facebook or Facebook Lite is foregrounded; it does not inspect screen content or click controls.
- Export local profile labels and draft metadata as a JSON backup.

## Publishing behavior

Jadugo does not silently upload or auto-publish content. It opens the Facebook/Facebook Lite sharing flow; you choose the destination, review the content, and tap Publish yourself. Meta controls which share intents each app version accepts. Some flows may require selecting the media again inside Facebook.

The app does not automate likes, comments, replies, friend requests, follows, or other engagement actions. It does not collect Facebook passwords, cookies, or login tokens.

## Build locally

Requirements: Android Studio or Gradle 8.7, JDK 17, and Android SDK 34.

```bash
gradle --no-daemon :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Build with GitHub Actions

Every push to `main` or `setup/**`, pull request targeting `main`, or manual workflow dispatch runs the Android build.

1. Open the repository's **Actions** tab.
2. Select **Build Jadugo Android APK**.
3. Open the completed run.
4. Under **Artifacts**, download **Jadugo-debug-apk**.
5. Extract the ZIP and install `app-debug.apk` on your Android device. You may need to allow installation from your browser or file manager.

GitHub Actions creates a debug APK for testing. A signed release APK/AAB requires a release keystore and securely configured GitHub Actions secrets.

## Device permissions

- Notifications: requested on Android 13+ for scheduled reminders.
- Exact alarms: optional special access on Android 12+ for closer-to-selected-time reminders.
- Accessibility: optional and user-enabled from Android Settings; it only notes when Facebook or Facebook Lite is foregrounded.

Account profile entries are local labels and app destinations, not Facebook login sessions. Sign in to the matching account inside the Meta app. Test the APK on intended devices before relying on scheduled reminders.
