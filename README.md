# MagisMenu Kiosk

Lightweight Android kiosk app for opening MagisMenu in full screen, with navigation restricted to the `magismenu.com` domain and access protected by a PIN.

## Goal

This app is designed for tablets and phones used as a kiosk. The goals are:

- always open `https://magismenu.com/pair`
- keep the screen awake
- reduce Android system exposure as much as possible
- allow exit only with a 6-digit numeric PIN

## Features

- full-screen WebView
- fixed start URL at `https://magismenu.com/pair`
- navigation blocked outside `magismenu.com`
- automatic redirect back to `https://magismenu.com/pair` when the user tries to leave the allowed domain
- best-effort kiosk mode via `startLockTask()`
- system bars hidden
- screen kept on
- 6-digit exit PIN
- PIN setup on first use
- exit panel opened with 10 quick taps on the screen

## How It Works

### Navigation

The `WebView` only allows pages inside:

- `magismenu.com`

If the user tries to open another host, the app sends them back to:

- `https://magismenu.com/pair`

### Exiting Kiosk Mode

The current flow is:

1. tap the screen quickly 10 times
2. open the PIN dialog
3. on first use, create a 6-digit PIN
4. on later uses, enter the stored PIN to exit

### System Locking

The app makes the best effort possible on a normal device:

- `FLAG_KEEP_SCREEN_ON`
- `FLAG_SECURE`
- hiding system bars
- `startLockTask()`

Important: on devices without `device owner`/MDM, Android may still show the screen pinning/unpin instructions, and some system actions may remain available depending on the manufacturer and ROM. This is an Android limitation, not just an app limitation.

## Requirements

- up-to-date Android Studio
- Android SDK installed
- Java configured through Android Studio/Gradle
- a physical Android device or an emulator

## Run in Android Studio

1. Open the project folder in Android Studio.
2. Wait for Gradle Sync.
3. Connect a phone with USB debugging enabled, or open an emulator.
4. Click `Run` on the `app` module.
5. On first launch, perform 10 quick taps on the screen to create the PIN.

## Generate a Release APK

To generate an installable APK:

1. Go to `Build > Generate Signed Bundle / APK`
2. Select `APK`
3. Choose or create a `keystore`
4. Select the `release` variant
5. Finish the wizard

The release APK will usually be generated under:

- `app/build/outputs/apk/release/`

## Generate an AAB for the Play Store

To publish on Google Play:

1. Go to `Build > Generate Signed Bundle / APK`
2. Select `Android App Bundle`
3. Choose the `keystore`
4. Select `release`
5. Finish the wizard

The release bundle will usually be generated under:

- `app/build/outputs/bundle/release/`

## Keystore

When creating the `keystore`, fill in:

- `Key store path`: path for the `.jks` file
- `Password`: keystore password
- `Alias`: key name
- `Password` for the key: key password
- `Validity`: 25 years or more

Keep the file and passwords safe. Without the same `keystore`, you cannot update the app with the same signing identity.

## App Configuration

The main implementation lives in:

- `app/src/main/java/com/example/magismenu/MainActivity.kt`
- `app/src/main/AndroidManifest.xml`

The app icon uses the file at the repository root:

- `logo2.jpg`

## Main Structure

- `app/src/main/java/com/example/magismenu/MainActivity.kt` - main screen, WebView, and PIN logic
- `app/src/main/AndroidManifest.xml` - permissions and activity configuration
- `app/src/main/res/` - app resources, theme, and icon

## Known Limitations

- Without `device owner`/MDM, the lock is "lightweight", not a full corporate kiosk.
- Android may still show the system pinning/unpin interface.
- Protection depends on the device manufacturer and Android version.

## Possible Next Steps

- add an initial PIN setup screen
- add a kiosk diagnostics screen
- add a flow to update the kiosk URL
- prepare a signed version for the Play Store

