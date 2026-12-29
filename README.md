<p align="center"><img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Now Brief app icon"></p>

<h1 align="center">Brief Insight</h1>
<p align="center">Check the forecast, Philippine headlines and your next event in one Android app.<br>Look for <strong>Now Brief</strong> on your phone.</p>

<p align="center">
  <img alt="Android 12 and newer" src="https://img.shields.io/badge/Android-12%2B-20765B">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-6846B6">
  <a href=".github/workflows/android.yml"><img alt="Android build" src="https://img.shields.io/badge/Android-build-2463A3"></a>
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-2865B4"></a>
</p>

<p align="center">
  <a href="https://github.com/Gianeuz/brief-insight/releases"><strong>Find an APK</strong></a> ·
  <a href="#open-your-first-brief">First launch</a> ·
  <a href="#add-a-widget">Widgets</a> ·
  <a href="docs/troubleshooting.md">Troubleshooting</a> ·
  <a href="PRIVACY.md">Privacy</a>
</p>

<p align="center">
  <a href="docs/screenshots/daily.png"><img src="docs/screenshots/daily.png" width="30%" alt="Morning brief with a rain alert, hourly forecast and calendar shortcut"></a>
  <a href="docs/screenshots/weather.png"><img src="docs/screenshots/weather.png" width="30%" alt="Weather in detail with hourly temperatures, humidity and wind speed"></a>
  <a href="docs/screenshots/daily-activity.png"><img src="docs/screenshots/daily-activity.png" width="30%" alt="Daily activity showing progress toward step, active time and calorie goals"></a>
</p>

<p align="center"><em>Morning brief · Weather · Daily activity</em><br>Tap any screenshot to enlarge it. <a href="docs/README.md#screenshot-notes">About the examples</a></p>

## Open your first brief

1. **Install on Android 12 or newer.** Check [device and app compatibility](docs/installation.md#check-compatibility), then open [Releases](https://github.com/Gianeuz/brief-insight/releases). Under **Assets**, download the signed `.apk` and open it on your phone. If you see only source archives, [build a debug APK](#build-from-source).
2. **Find the feed.** Launch **Now Brief**, scroll past **Home widget** and **Lock screen**, then tap **Open NowBrief**. You can leave the service inactive and use local summaries without a Gemini key.
3. **Get a local forecast.** Allow location when prompted. Tap the landscape to see hourly conditions, or scroll to **Full summary** to switch between **Summary**, **Weather**, **News** and **Vitals**.

<p align="center">
  <a href="docs/screenshots/service.png"><img src="docs/screenshots/service.png" width="340" alt="Open NowBrief button below Lock-screen overlay, shown with the optional service active"></a>
  <br><em>Open NowBrief opens the feed. Start and Stop control background updates.</em>
</p>

## Add a widget

### Home screen

1. In **Now Brief → Home widget**, choose **Original** for a compact greeting or **Landscape** for an illustrated forecast. Tap **Preview**.
2. Long-press an empty spot on your home screen. Open **Widgets → Now Brief** and add **Home · Original or Landscape**.
3. Drag the edges to resize it. With **Landscape → Auto**, the artwork adapts to the available space.

### Samsung lock screen

1. Under **Lock screen**, tap **Customize**. Enable at least two cards, choose how long each stays visible and tap **Done**. Use **Next card** to check what others can see while your phone is locked.
2. On a supported Galaxy device, enable **LockStar** in **Good Lock**. Open the lock-screen editor and choose **LockStar → App Widgets → Now Brief**.
3. Select **Rotating highlights** and tap **Add widget**. Older versions call the wide greeting pill **Now Brief Gradient**. Drag it into place, save the layout and wake your phone to check it.

| Choose a widget | Set the card order | Place it in LockStar |
| :---: | :---: | :---: |
| <a href="docs/screenshots/launcher.png"><img src="docs/screenshots/launcher.png" width="260" alt="Choose Landscape at the top or tap Customize under Lock screen"></a> | <a href="docs/screenshots/rotation.png"><img src="docs/screenshots/rotation.png" width="260" alt="Adjust pill height, style and timing for individual cards"></a> | <a href="docs/screenshots/lockstar.png"><img src="docs/screenshots/lockstar.png" width="260" alt="Select App Widgets in the LockStar menu"></a><br><a href="docs/screenshots/add-widget.png"><img src="docs/screenshots/add-widget.png" width="260" alt="Tap Add widget on the greeting pill"></a><br><a href="docs/screenshots/resize.png"><img src="docs/screenshots/resize.png" width="260" alt="Drag the corner handles to resize the widget"></a> |

[Widget styles and sizing](docs/customization.md) · [LockStar walkthrough with pictures](docs/lockscreen.md) · [Card order and timing](docs/brief/smart-cards.md)

## Turn on ongoing notifications

1. Open **Settings → General Settings → Notification Permission** and allow notifications.
2. Return to Now Brief. Leave **Lock-screen overlay** off for the standard notification. The optional floating chip requires permission to display over other apps.
3. Tap **Start**. If Android opens permission settings, return and tap **Start** again. Look for **Active** and a **Stop** button. Stopping the service leaves your LockStar widget in place.

## Personalize your brief

| What you want | Where to go |
| --- | --- |
| Change your greeting or language | In [AI & personalization](docs/customization.md#routines-and-language), set a preferred name and choose English, Filipino or Taglish. Refresh the brief. |
| Review your activity | Tap the daily activity card to open **Vitals**. If readings are missing, check [Health Connect access](docs/troubleshooting.md). |
| Read local stories | Open [News](docs/screenshots/news.png) and tap a headline to read the publisher’s story. |
| Get generated suggestions | [Connect a Gemini key](docs/api-configuration.md) and review [what gets shared](PRIVACY.md#personal-insights). |
| Check for a newer APK | Go to **Settings → Software update → Check for updates**. [Install updates manually from GitHub](docs/installation.md#update-through-github). |

## Help and credits

[All guides](docs/README.md) · [Troubleshooting](docs/troubleshooting.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

Modified by **Gianeuz**, based on [NowBrief by MukulBolt9](https://github.com/MukulBolt9/xz). See [Apache 2.0](LICENSE), [NOTICE](NOTICE) and [bundled licenses](app/src/main/assets/licenses).

<a name="build-from-source"></a>

<details>
<summary><strong>Build from source (Developers)</strong></summary>

Install JDK 21 and Android SDK Platform 36. Set `ANDROID_HOME` or configure the SDK in Android Studio. From the repository root, run

```bash
./gradlew :app:assembleDebug
```

Open `app/build/outputs/apk/debug/app-debug.apk` on your phone. Read the [installation guide](docs/installation.md) before switching between debug and release builds because their signing certificates can differ.

To run unit tests and Android lint, use

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

</details>
