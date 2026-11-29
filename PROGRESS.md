# Nudge progress

## Stage 1 — Environment

- Android SDK platform 36 and build tools 35.0.0, 36.0.0, and 36.1.0 are installed.
- Android Studio's bundled JBR is available; Gradle 8.13 and 9.1.0 distributions are cached.
- This repository already contains a separate Recall Android app, so Nudge is being built as an independent project in `nudge/`.

## Stage 2 — Project and architecture

- Added a Kotlin/Compose Android project targeting SDK 36, min SDK 26, using AGP 8.13.2 and Gradle 8.13.
- Added Room-backed reminders, a DataStore dark theme preference, and a shared Room source for the app and Glance widget.
- Added the registered Glance widget receiver and provider metadata, app theme, icon, privacy backup exclusions, and the Gradle wrapper.

## Stages 3–6 — App and widget implementation

- Added the single-screen capture flow, reminder rows, edit dialog, horizontal swipe delete, completion undo, and dark appearance setting.
- Added completed-item history, with reopen and delete actions.
- Added a Quick Settings one-line capture tile and a pin-able home-screen voice shortcut using on-device speech recognition where available.
- The widget displays up to four active reminders plus overflow, provides completion and app-open actions, uses the shared Room DB, and has no explicit background fill.
- Reminder mutations await the widget update request. The app applies the selected theme to system bars and includes status, navigation, and keyboard insets.
- Quick capture writes through the same local reminder repository, then refreshes the widget and reminder wallpaper.
- Added an automatic-by-default home wallpaper mode that renders active reminders into a minimal native bitmap and updates the system wallpaper on add/edit/complete/delete/undo. Its list design uses accent marks and dividers instead of checkbox circles. When no active items remain, it clears Nudge's wallpaper and returns to Android's built-in default. The lock-screen wallpaper remains untouched. On Android 13+, ordinary apps cannot read the previous custom wallpaper, so exact restoration of a custom image requires the user to set that image again.

## Stages 7–8 — Verification

- `gradlew.bat :app:assembleDebug` succeeded and produced `app/build/outputs/apk/debug/app-debug.apk`.
- Android instrumentation tests ran on `Medium_Phone_API_36.1`: 3 passed, 0 failed.
- Android test source compilation succeeded. `:app:lintDebug` succeeded with 0 errors and 15 warnings, mostly dependency-update notices and kapt performance guidance.
- The Glance widget is packaged and registered in the app manifest. On the Android 36 emulator, adding a reminder changed the home wallpaper to show its text; deleting the final reminder restored Android's built-in wallpaper. Build, Android test-source compilation, and lint succeeded.
