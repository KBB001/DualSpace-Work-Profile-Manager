# Second Space

**Language:** English | [Русский](README.ru.md) | [Қазақша](README.kk.md)

An open-source **Android Work Profile (Managed Profile) & App Cloner** built with **Kotlin 2.x**, **Jetpack Compose**, and **Material 3 Expressive**, targeting **Android 16 (API 36)**.

Second Space uses Android's official enterprise isolation APIs (`DevicePolicyManager`, `DeviceAdminReceiver`, `LauncherApps`, `CrossProfileApps`, and `UserManager`) to create a hardware-backed isolated workspace on your device—no root required.

---

## Features

- **Isolated Second Space (Work Profile):** Provision a dedicated Android Managed Profile named `Second Space` with separate app storage, accounts, and data boundaries.
- **App Cloner & Space Dashboard:** Switch between **Main Space** (Personal) and **Second Space** (Work), search installed apps by name or package ID, and launch Play Store installation inside your Work Profile.
- **Freeze & Unfreeze Apps:** Suspend cloned apps on demand via `DevicePolicyManager.setPackagesSuspended()` to halt background activity and notifications, with clear `Active` / `Frozen` status badges.
- **Privacy & Cross-Profile Isolation:**
  - Block cross-profile clipboard copy/paste (`DISALLOW_CROSS_PROFILE_COPY_PASTE`).
  - Block Work Profile contact & caller ID sharing (`setCrossProfileCallerIdDisabled`).
  - Pause & mute the entire Second Space via Quiet Mode (`requestQuietModeEnabled`).
- **One-Tap Wipe:** Permanently destroy the Work Profile and all cloned app data with `wipeData(0)` behind an explicit confirmation dialog while leaving Main Space untouched.
- **Modern Android Architecture:** Edge-to-edge UI, Predictive Back animations, Dynamic Color (Material You), adaptive `NavigationBar` / `NavigationRail`, and R8 minification.

---

## Requirements

- **Minimum OS:** Android 8.0 Oreo (API 26)
- **Recommended OS:** Android 14 – Android 16 (API 34–36)
- **Device Support:** Requires Android `FEATURE_MANAGED_USERS` (standard on AOSP/Pixel/most OEMs; see OEM notes below).

---

## Download from GitHub Releases

1. Open the [**Releases**](../../releases) page of this repository.
2. Expand **Assets** under the latest release (e.g., `v1.0.0`) and download `SecondSpace-<version>-release.apk`.
3. Open the downloaded `.apk` on your Android device and allow installation from your browser/files app when prompted.

---

## Installation & Setup Guide

1. **Ensure no conflicting Work Profile exists:** Android consumer devices generally allow only one Managed Profile at a time.
2. **Create Second Space:** Launch the app and tap **Create Second Space** to start the system Work Profile setup wizard.
3. **Open the Work Profile copy:** Once provisioning completes, Android creates a badged **Second Space** copy of the app inside your Work Profile. Launch that badged copy to manage freezes, privacy policies, and profile wipe (`ProfileOwner` privileges live inside the Work Profile).
4. **Clone apps:** Switch to **Main Space**, tap **Clone to Space** on any app to open its Play Store / store listing inside your Work Profile, or launch pre-enabled apps directly from **Second Space**.

### OEM Notes

- **Xiaomi HyperOS / MIUI:**
  - HyperOS's built-in **Second Space** and **Dual Apps** occupy the secondary user slot. Remove any existing HyperOS Second Space / Dual Apps profile before provisioning, or Android will report that managed profile creation is not allowed.
  - Keep **MIUI Optimization** enabled during provisioning and exempt the Work Profile copy from aggressive battery saver killing if app states don't refresh promptly.
- **Samsung One UI:**
  - Samsung **Secure Folder** uses Knox's managed user slot. On some One UI builds, you may need to remove or avoid overlapping work profiles in **Settings → Security and privacy → More security settings → Device admin apps** / **Accounts and backup**.
  - Toggling **Quiet Mode** from inside the app may defer to One UI's Quick Settings **Work profile** tile if the app is not the default launcher.

---

## Automated GitHub Releases (CI/CD)

This repository includes `.github/workflows/android-build.yml`, which runs unit/Robolectric tests, builds Debug APKs on `main`, and builds signed **APK** and **AAB** artifacts whenever you push a version tag (e.g., `v1.0.0`).

### Configure Signing Secrets

In your GitHub repository, open **Settings → Secrets and variables → Actions** and add:

| Secret Name | Description |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded upload keystore (`base64 -w 0 my-upload-key.jks`) with key alias `upload` |
| `STORE_PASSWORD` | Keystore password |
| `KEY_PASSWORD` | Key password for alias `upload` |

Then create and push a release tag:

```bash
git tag v1.0.0
git push origin v1.0.0
```

GitHub Actions will automatically build `SecondSpace-1.0.0-release.apk`, `SecondSpace-1.0.0-release.aab`, and `SecondSpace-1.0.0-mapping.txt` and attach them to the GitHub Release.
