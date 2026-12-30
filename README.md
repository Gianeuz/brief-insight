<p align="center"><img src="app/src/main/ic_launcher-playstore.png" width="96" alt="Now Brief app icon"></p>

<h1 align="center">Brief Insight</h1>
<p align="center">Check local weather, Philippine headlines, upcoming events and daily activity in one Android app.<br>Look for <strong>Now Brief</strong> on your phone.</p>

<p align="center">
  <img alt="Android 12 and newer" src="https://img.shields.io/badge/Android-12%2B-20765B">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-6846B6">
  <a href="#build-from-source"><img alt="Android build" src="https://img.shields.io/badge/Android-build-2463A3"></a>
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-2865B4"></a>
</p>

<p align="center">
  <a href="https://github.com/Gianeuz/brief-insight/releases/latest"><strong>Latest APK</strong></a> ·
  <a href="#update-now-brief">Update</a> ·
  <a href="#open-your-first-brief">First launch</a> ·
  <a href="#add-a-widget">Widgets</a> ·
  <a href="docs/troubleshooting.md">Troubleshooting</a> ·
  <a href="PRIVACY.md">Privacy</a>
</p>

## What’s new in [v1.3.7](https://github.com/Gianeuz/brief-insight/releases/tag/v1.3.7)

- Personalize your brief with sleep, heart rate, step trends, screen time, alarms, media and notification counts.
- Manage tasks with due dates, track daily habits and set a commute estimate. Add your work schedule and interests in About me.
- Choose whether Gemini should suggest next steps, compare days, flag changes, celebrate progress or vary its advice.
- Preview the personal request on your device and choose what to share. All new sharing switches start off.

Open **Settings → AI & personalization → Personal insights** to get started. Tasks and goals work locally without a Gemini key. With Gemini enabled, your Smart highlight and planner can use the readings you select. For example, your planner can suggest when to finish a task before your usual commute.

[Set up personal insights](docs/api-configuration.md) · [See what each switch shares](PRIVACY.md#personal-insights)

## Update Now Brief

**Already installed?** Keep Now Brief installed and choose **Update** when Android opens the signed APK. This preserves your settings and routines.

Open **Settings → Software update → Check for updates**. On v1.3.3 or later, choose **Download APK**. On v1.3.1 or v1.3.2, choose **Update now** to open GitHub.

You can also download the signed APK from the [latest release](https://github.com/Gianeuz/brief-insight/releases/latest). If Android reports a conflict, [check compatibility](docs/installation.md#check-compatibility) before uninstalling anything.

For background alerts on v1.3.3 or later, open Now Brief once, leave **Automatic update checks** on and allow notifications under **Settings → General**. Android schedules checks about every six hours when connected and may delay them to save power. [How update reminders work](docs/installation.md#update-through-github)

## Open your first brief

1. **Install on Android 12 or newer.** Check [device and app compatibility](docs/installation.md#check-compatibility), then open [Releases](https://github.com/Gianeuz/brief-insight/releases). Under **Assets**, download the signed `.apk` and open it on your phone. If you see only source archives, [build a debug APK](#build-from-source).
2. **Find the feed.** Launch **Now Brief**, scroll past **Home widget** and **Lock screen**, then tap **Open NowBrief**. You can leave the service inactive and use local summaries without a Gemini key.
3. **Get a local forecast.** Allow location when prompted. Tap the landscape to see hourly conditions, or scroll to **Full summary** to switch between **Summary**, **Weather**, **News** and **Vitals**.

## Add a widget

### Home screen

1. In **Now Brief → Home widget**, choose **Original** for a compact greeting or **Landscape** for an illustrated forecast. Tap **Preview widget**.
2. Long-press an empty spot on your home screen. Open **Widgets → Now Brief** and add **Home · Original or Landscape**.
3. Drag the edges to resize it. With **Landscape → Auto**, the artwork adapts to the available space.

### Samsung lock screen

1. Under **Lock screen**, tap **Customize**. Enable at least two cards, choose how long each stays visible and tap **Done**. Use **Next card** to check what others can see while your phone is locked.
2. On a supported Galaxy device, enable **LockStar** in **Good Lock**. Open the lock-screen editor and choose **LockStar → App Widgets → Now Brief**.
3. Select **Rotating highlights** and tap **Add widget**. Older versions call the wide greeting pill **Now Brief Gradient**. Drag it into place, save the layout and wake your phone to check it.

[Widget styles and sizing](docs/customization.md) · [LockStar walkthrough](docs/lockscreen.md) · [Card order and timing](docs/brief/smart-cards.md)

## Show the ongoing brief notification

1. Open **Settings → General → Notifications** and allow notifications.
2. Return to Now Brief. Leave **Lock-screen overlay** off for the standard notification. The optional floating chip requires permission to display over other apps.
3. Tap **Start**. If Android opens permission settings, return and tap **Start** again. Look for **Active** and a **Stop** button. Stopping the service leaves your LockStar widget in place.

## Personalize your brief

Tap the list icon at the top of **Settings** to jump to a section. With Gemini set up, connect your calendar and enable **AI & personalization → Personal insights → Calendar**. The planner matches event times on your phone so titles and locations stay private.

| What you want | Where to go |
| --- | --- |
| Change your greeting or language | In [AI & personalization](docs/customization.md#routines-and-language), set a preferred name and choose English, Filipino or Taglish. Refresh the brief. |
| Track a task or daily habit | Expand **Tasks, goals, commute & profile** under **Personal insights**. Choose **Manage tasks** or **Track daily goals**. Due dates flag overdue items without scheduling alerts. |
| Review your activity | Tap the daily activity card to open **Vitals**. If readings are missing, check [Health Connect access](docs/troubleshooting.md). |
| Read local stories | Open **News** and tap a headline to read the publisher’s story. |
| Get generated suggestions | [Connect a Gemini key](docs/api-configuration.md) and review [what gets shared](PRIVACY.md#personal-insights). |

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

### Optional Rust processing

The default build uses Kotlin. The hybrid build uses the local JNI bridge in `RustCore.kt` for three operations. Each operation falls back to Kotlin if the library or its JNI method is unavailable.

- [Heart rate](rust-core/src/health/heart_rate.rs) uses a histogram for the 10th percentile. Readings outside 0–255 BPM use Kotlin sorting.
- [Sleep](rust-core/src/health/sleep.rs) totals whole minutes per stage. Kotlin handles missing stages, session boundaries and efficiency.
- [Smart cards](rust-core/src/personalization/ranking.rs) orders numeric priorities while preserving ties. Card text, priority rules, filtering and manual order stay in Kotlin.

For a hybrid APK, install Rust with rustup (tested with Rust 1.88.0), then run these commands from the project root with JDK 21 and the Android SDK tools on your PATH.

```bash
sdkmanager "ndk;28.2.13676358"
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
./gradlew -PrustCore=true :app:assembleDebug
```

Gradle builds the four Android libraries with Cargo and the NDK. To enable this for Android Studio builds, set `rustCore=true` in your local Gradle properties.

Run the Rust tests and compare the host JNI and Kotlin implementations on synthetic samples with

```bash
cargo test --locked --manifest-path rust-core/Cargo.toml
./gradlew -PtestRust=true :app:testDebugUnitTest --tests '*HeartRateStatsTest' --tests '*RustCoreTest' --info
```

The timing tests report median nanoseconds after warmup on the development computer. They include JNI calls, sleep stage packing and card rotation. They exclude Health Connect reads, heart-rate sample extraction and UI rendering. Profile on a phone before drawing conclusions about app speed.

</details>
