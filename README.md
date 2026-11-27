# UltraScreenPet (v4)

Floating desktop pet for Android (3D-styled cat-girl sprite, 1024 procedural animations, touch zones).

## Get the APK (no setup needed)
1. Create a new GitHub repo and upload everything in this folder (keep the `.github` folder).
2. Open the **Actions** tab -> **Build APK** -> wait ~3 min (or press *Run workflow*).
3. Download the `UltraScreenPet-debug-apk` artifact, unzip, install `app-debug.apk`.

## Or build locally
Open this folder in Android Studio, then Build > Build APK(s). Or run `./gradlew assembleDebug`.
APK: `app/build/outputs/apk/debug/app-debug.apk`

## First run
Tap **Summon / Reset Pet**, allow "Display over other apps" and notifications.

## Changes in v4
- Repaired holes in the sprite's hair/shirt (best effort; replace `pet_sprite.png` with a clean cutout for best look)
- Notification works on Android 7+ (NotificationCompat, proper icon, FGS type on Android 14+)
- Notification permission prompt, launcher icon, Gradle wrapper, GitHub Actions build
- Overlay only re-layouts when position changes (smoother)
