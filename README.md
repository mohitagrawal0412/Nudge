# Nudge

Nudge is an Android reminder app that keeps active tasks visible on your home-screen wallpaper. Tasks and preferences are stored locally on the device.

## Features

- **Manage reminders:** add, edit, complete, undo, and delete tasks. Tap a task to change its text, mark it Important, or set or clear its due date and time.
- **Schedule home-screen appearance:** keep a task off the active wallpaper until a chosen date and time. Scheduled items can be edited or shown immediately. On Android 12+, allow **Alarms & reminders** for closer timing; battery saving may still delay delivery.
- **Swipe actions and Deleted list:** swipe right to complete or left to move a task to Deleted. Restore deleted tasks or clear the list when ready.
- **Important tasks:** Important items appear first in the app and stand out on the reminder wallpaper.
- **Due-time notifications:** schedule a notification for a task. Notifications require permission on Android 13 and later. On Android 12+, allow **Alarms & reminders** for closer timing.
- **Type or speak:** use the main entry field to type a task or tap **Speak**. Nudge fills the same editable field with the transcript; review it and tap **Add** to save. Android's spell checker may correct likely typos. Speech recognition uses the phone's selected recognition service, which may send audio online.
- **Completed history:** completed items remain in **Completed**, where they can be reopened or deleted.
- **Reminder wallpaper:** with the feature enabled, active tasks are rendered on the home wallpaper and refreshed as the list changes. Important items are emphasized. The wallpaper is sized to one screen to avoid horizontal movement between home pages.
- **Wallpaper style:** choose text size, alignment, text color, and background style in **Settings → Customize reminder wallpaper**.
- **Restore your wallpaper:** choose the home wallpaper image in Settings. Nudge restores that saved still image when the active list becomes empty. The lock screen is unchanged.
- **Home-screen widget:** the widget shows up to four active reminders and lets you complete an item. An empty widget shows no reminder rows.
- **Quick Settings tile:** add **Nudge add** to Quick Settings for a compact text-entry dialog.
- **App icon:** the launcher uses the supplied Nudge checklist artwork.

## Privacy

Reminder text and app preferences are stored locally. The app does not declare Android's `INTERNET` permission and has no account, analytics service, or backend. Voice recognition is performed by Android's selected speech service; that service may process audio online. Microphone access is requested only when you tap **Speak**.

## Open and run

1. Open this `nudge/` directory in Android Studio.
2. Let Gradle sync, then run the `app` configuration on an Android 8.0+ device or emulator.
3. Grant microphone permission when prompted if you want to use voice input.
4. To add the Quick Settings tile, open the notification shade, choose **Edit**, and drag **Nudge add** into the active tiles.
5. To add the widget, long-press the home screen, open **Widgets**, and choose **Nudge**.

The project uses Android SDK 36 and Android Studio's JDK 17. Android Studio can configure the local SDK path, or set `ANDROID_HOME` before building from a terminal.

## Build

Build a debug APK from the repository root:

```powershell
.\gradlew.bat :app:assembleDebug
```

To create signed release artifacts, configure a local `keystore.properties` file in the repository root with the release keystore path, alias, and passwords, then run:

```powershell
.\gradlew.bat :app:assembleRelease :app:bundleRelease
```

`keystore.properties` and keystore files are ignored by Git. Keep them private and back them up securely. The release APK is written to `app/build/outputs/apk/release/`; the Play Store bundle is written to `app/build/outputs/bundle/release/`.

Current app version: **1.1.0** (version code **8**).
