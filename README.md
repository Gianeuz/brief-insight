<p align="center"><img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Now Brief app icon"></p>

<h1 align="center">Brief Insight</h1>
<p align="center">A daily briefing for Android. Installs as <strong>Now Brief</strong>.</p>

<p align="center">
  <img alt="Android 12 and newer" src="https://img.shields.io/badge/Android-12%2B-20765B">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-6846B6">
  <a href="https://github.com/Gianeuz/brief-insight/actions/workflows/android.yml"><img alt="Android build" src="https://github.com/Gianeuz/brief-insight/actions/workflows/android.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-2865B4"></a>
</p>

<p align="center"><a href="docs/installation.md">Get started</a> · <a href="docs/customization.md">Customize</a> · <a href="docs/lockscreen.md">Set up LockStar</a> · <a href="docs/api-configuration.md">Gemini</a> · <a href="PRIVACY.md">Privacy</a></p>

> [!IMPORTANT]
> This independent app uses `com.kakao.taxi`, the same Android ID as [Kakao T](https://play.google.com/store/apps/details?id=com.kakao.taxi). They cannot coexist. Keep Kakao T if you need it. Samsung Now Bar support is unofficial and varies by device. This project has no affiliation with Samsung, Kakao or Google.

<p align="center">
  <img src="docs/screenshots/launcher.png" width="31%" alt="Home and lock screen widget controls">
  <img src="docs/screenshots/daily.png" width="31%" alt="Daily brief with an illustrative Manila forecast">
  <img src="docs/screenshots/rotation.png" width="31%" alt="Pill height, widget styles and card timing">
</p>

Check whether to bring an umbrella, catch up on Philippine headlines and see your next event. Pick the cards you want on your lock screen. Leave personal details off shared screens.

## First launch

1. Check [Releases](https://github.com/Gianeuz/brief-insight/releases) for a signed APK. Source and APK publication are separate. If no APK is listed, [build locally](#build-from-source) or wait for a release.
2. Open **Now Brief** and tap **Open NowBrief** for the feed. No Gemini key is required.
3. In **Settings**, allow notifications if you want ongoing updates. Turn off **Lock-screen overlay** if you prefer the native notification alone. Tap **Start** for the background service.
4. Tap **Customize** under **Lock screen**. Choose your cards and add the [rotating widget in LockStar](docs/lockscreen.md).

## Explore the app

| Feature | What you can do |
| --- | --- |
| Weather | Tap the landscape to see the hourly forecast, rain outlook and air quality when available. |
| News | Browse Philippine RSS headlines and open stories from their publishers. |
| Widgets | Choose Original or Landscape for Home. Set the lock-screen pill height, style, opacity and rotation. |
| Vitals and routines | Connect supported Health Connect sources, log water or sleep and set optional reminders. |
| Summaries | Use local summaries in English, Filipino or Taglish. [Connect your own Gemini key](docs/api-configuration.md) for generated suggestions. |
| Software updates | Check GitHub from Settings, snooze a new version or skip it. Installation stays manual. |

<p align="center">
  <img src="docs/screenshots/weather.png" width="31%" alt="Weather detail with example conditions">
  <img src="docs/screenshots/news.png" width="31%" alt="News tab with sample headlines">
  <img src="docs/screenshots/dark.png" width="31%" alt="Night appearance on the launcher">
</p>

These are Samsung phone captures. Forecasts, headlines and the update example in the guides use demonstration data. See the [screenshot notes](docs/README.md).

## Build from source

Install JDK 21 and Android SDK 36. Set `ANDROID_HOME` or configure the SDK in Android Studio. From the repository root run

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

The development APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A development signature may require a fresh installation when moving to a production release. Read the [installation guide](docs/installation.md) before changing builds.

## Help and credits

[All guides](docs/README.md) · [Troubleshooting](docs/troubleshooting.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

Developed and enhanced by **Gianeuz**, based on [NowBrief by MukulBolt9](https://github.com/MukulBolt9/xz) and [Pixel Meter by Mystery00](https://github.com/Mystery00/PixelMeter). See [Apache 2.0](LICENSE), [NOTICE](NOTICE) and [bundled licenses](app/src/main/assets/licenses).
