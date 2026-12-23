# KL Transit Live (Android)

Track **RapidKL Buses**, **MRT Feeder Buses**, **KTM**, and **MRT / LRT / Monorail** in Klang Valley using Malaysia's official open data portal (**data.gov.my**) — **no API keys required** for transit data or maps (powered by OpenStreetMap / `osmdroid`).

## Data Sources & Live Status

| Service | Source Feed (`api.data.gov.my`) | Status |
| :--- | :--- | :--- |
| **RapidKL Bus** | `prasarana?category=rapid-bus-kl` | **LIVE GPS** (~20s polling) + static schedules |
| **MRT Feeder Bus** | `prasarana?category=rapid-bus-mrtfeeder` | **LIVE GPS** (~20s polling) + static schedules |
| **KTM** | `ktmb` | **LIVE GPS** (~20s polling) + static schedules |
| **MRT, LRT & Monorail** | `prasarana?category=rapid-rail-kl` | **SCHEDULED** (official GTFS static timetables & stations; clearly labeled — live rail GPS isn't published on `data.gov.my` yet) |

## Features
- **Interactive Live Map**: Moving solid pills for **LIVE GPS** vehicles vs dashed outlined pills for **SCHEDULED** MRT/LRT/Monorail trains, authentic Klang Valley line colors, route polyline highlighting, station markers, and layer toggles.
- **Explore & Nearby Stops**: Instant search by bus number, rail line (e.g. `T786`, `KGL`, `PYL`, `KJ`, `AG`, `SP`, `MR`), or stop name, plus GPS-sorted nearby stops (falls back to KL Sentral if location permission is denied).
- **Stop Arrival Countdowns**: Tap any stop or station to view live approaching GPS ETAs alongside scheduled arrivals.
- **Favorites**: Save routes and stops locally via Jetpack DataStore with live active vehicle counts and next arrival countdowns.

## How to Get the APK (via GitHub Actions — No Android Studio Needed!)

1. Create a new GitHub repository and push this folder:
   ```bash
   git init
   git add .
   git commit -m "Initial commit: KL Transit Live Android app"
   git branch -M main
   git remote add origin https://github.com/<your-username>/<your-repo>.git
   git push -u origin main
   ```
2. Open your repository on GitHub → go to the **Actions** tab.
3. Click the **Build Android APK** workflow run (it starts automatically on push, or click **Run workflow**).
4. Once green, download **`kl-transit-live-debug-apk`** under **Artifacts**, unzip it, and install `app-debug.apk` on your Android phone (enable *Install unknown apps* if prompted).
5. *(Optional)* Push a tag like `v1.0.0` to automatically attach the APK to a **GitHub Release**.

## Build Locally (Optional)
If you open this project in **Android Studio**, it will automatically configure Gradle and SDK 35. For CLI builds, install **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.9**, then run:
```bash
gradle testDebugUnitTest assembleDebug
```
