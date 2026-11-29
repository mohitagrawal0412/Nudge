# Nudge

Nudge is a small, private Android utility for holding everyday reminders in view. It stores everything locally and declares no `INTERNET` permission, account, analytics, or backend.

## Open and run

1. Open this `nudge/` directory in Android Studio.
2. Let Gradle sync, then run the `app` configuration on an Android 8.0+ device or emulator.
3. To add the widget, long-press the launcher home screen, open **Widgets**, and choose **Nudge**.

The project uses Android SDK 36 and Android Studio's JDK 17. Open it in Android Studio to let the IDE configure the local SDK path, or set `ANDROID_HOME` before using Gradle from a terminal.

## MVP behavior

- Capture, edit, complete, undo completion, and swipe left to delete reminders.
- Completed reminders remain in **Completed** history, sorted newest first, with actions to reopen or delete them.
- **Quick Settings capture:** add the Nudge tile to Quick Settings; tapping it opens a one-line capture dialog and saves directly to the reminder list.
- **Voice stamp shortcut:** pin the Voice stamp shortcut from Settings. Long-press its capture bar, speak a short reminder, and release to save a compact stamp of up to four words. It requires microphone permission and Android 12+ on-device speech recognition; voice capture stays unavailable when the device has no on-device recognizer.
- Active reminders persist in Room. Dark appearance is stored in DataStore.
- The Glance widget reads the same Room database, shows up to four reminders plus an overflow count, opens the app when tapped, and lets the user complete an item from the widget.
- An empty widget draws no reminder rows so the launcher wallpaper remains visible.
- On a fresh install, **Reminder wallpaper** is enabled: adding an active reminder replaces the home wallpaper with a warm minimalist reminder layout and refreshes it after changes. The wallpaper uses a slim accent mark and subtle dividers rather than checkbox circles. When the last active reminder is removed, Nudge clears its wallpaper and returns to Android's built-in default. Android 13+ does not let ordinary apps read and save the previous custom wallpaper, so Nudge cannot restore a custom image it never saved. Turn off the setting to stop updates and return to the built-in default; the lock screen is unchanged.
- Reminders are local. The manifest does not request `INTERNET`; there is no network client, account, or backend.
- The app does not intercept hardware volume buttons or provide an iOS Lock Screen control; this project is Android-only.

## Build and checks

From this directory, run `gradlew.bat :app:assembleDebug` to build the debug APK and `gradlew.bat :app:connectedDebugAndroidTest` to run the instrumented tests on a connected device or emulator. The widget's visual blending and launcher sizing should be checked on the target launcher's actual home screen because launchers apply their own padding and tint behavior.

To add the Quick Settings tile, open the notification shade, choose **Edit**, and drag **Nudge add** into the active tiles. To add the voice shortcut, open Nudge **Settings** and tap **Add voice shortcut**.
