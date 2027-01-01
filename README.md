# Mochi Nova Launcher — ColorOS Glass Edition

## Added launcher features
- Swipe down from the top edge of the home screen to open the full-screen Control Centre by itself.
- Opening App Library automatically focuses the app search field and displays the keyboard.
- Optional double-tap on the home screen to lock the device. Android requires the user to explicitly enable Mochi Nova's Device Admin permission first; the app cannot silently grant this.
- Launcher settings include icon-size adjustment, optional icon backgrounds, ColorOS/iOS visual preset selection, and discovery of installed icon-pack packages that expose common launcher theme intents.

## Android limitations
- Android does not let an ordinary launcher replace the system notification shade / Quick Settings panel. The swipe gesture opens Mochi Nova's own full-screen Control Centre.
- Device lock requires the user to approve Device Admin permission.
- Icon pack discovery is provided for common ADW/Nova/Go theme intent conventions. Full appfilter mapping is pack-specific and may not be supported by every third-party pack.
- Wi-Fi, Bluetooth, mobile data, flashlight, and other protected toggles may open Android settings because Android restricts direct control for ordinary apps.

## Build
Open the project in Android Studio or run `./gradlew assembleDebug` in an environment with Android SDK 35 installed. The APK output is `app/build/outputs/apk/debug/app-debug.apk`.

## Advanced settings refresh
- Expanded the interface preset selector to ColorOS, iOS and OxygenOS-inspired visual presets.
- Added a glass-intensity control that changes the translucency of launcher glass cards.
- Added Comfortable and Compact quick-settings grid density choices in the Control Centre.
- Grouped additional home-screen behaviour controls into the settings experience, including haptics and double-tap lock.
- Existing Light, Dark, AMOLED and System appearance modes, accent colours, font selection, icon sizing and icon-pack discovery remain available.

These are launcher-level appearance presets and controls, not replacements for the Android operating system settings app or system Quick Settings.


## Nova Dynamic Island notification integration
- Added an opt-in Android `NotificationListenerService` that receives notification events from installed apps after the user grants Notification access in Android Settings.
- Keeps a recent in-memory list (up to 30 notifications), including app name, title and preview text; removes entries when Android reports their notifications removed.
- Tapping the island attempts to send the original notification's content `PendingIntent`, so it opens the notification's intended destination where the app supplied a valid content intent. Long-press opens notification history; selecting an item uses its original content intent when available, with app-launch fallback.
- Launcher settings now include Dynamic Island master enable/disable, app-name display, notification-text display, and optional expand-on-new-notification behaviour, plus a shortcut to grant/manage Android Notification access.
- When the launcher reconnects to notification access, it imports currently active notifications to repopulate the island.

### Dynamic Island platform boundaries
- Notification access is not automatic: the user must explicitly enable Mochi Nova in Android's Notification access settings. Some apps, notification channels, work profiles, or Android privacy rules may omit or redact content; apps that do not post Android notifications cannot be surfaced.
- The island is rendered inside Mochi Nova while its launcher activity is visible. It is not a system-level overlay over every other app; Android requires separate special overlay permission and additional background/overlay handling for that behaviour. This build does not claim to replace the Android status bar or notification shade.
- The notification history is in-memory and can reset when Android kills the process. Android remains the source of truth for notification delivery and permissions.
