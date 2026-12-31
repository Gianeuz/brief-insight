<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="88" alt="Now Brief app icon">
</p>

<h1 align="center">Brief Insight</h1>

<p align="center">
  A daily briefing for Android that brings together your forecast, headlines, calendar and activity.<br>
  On your phone, look for <strong>Now Brief</strong>.
</p>

<p align="center">
  <a href="https://github.com/Gianeuz/brief-insight/releases/latest"><strong>Download the latest APK</strong></a> ·
  <a href="#get-started">Get started</a> ·
  <a href="#widgets">Widgets</a> ·
  <a href="docs/README.md">Guides</a> ·
  <a href="PRIVACY.md">Privacy</a> ·
  <a href="#build-from-source">Build from source</a>
</p>

## Your day at a glance

Now Brief changes with your phone’s local time. The greeting, colors and cards shift throughout the day.

| Widget preview | Local time | What you can check |
| --- | --- | --- |
| <img src="docs/brief/brief_morning_greeting.svg" alt="Morning brief" width="180"> | 4 AM – noon | Today’s forecast and your first appointments |
| <img src="docs/brief/brief_afternoon_greeting.svg" alt="Midday brief" width="180"> | Noon – 5 PM | Upcoming events and progress toward your activity goals |
| <img src="docs/brief/brief_evening_greeting.svg" alt="Evening brief" width="180"> | 5 PM – 10 PM | Recent photos and daily activity totals |
| <img src="docs/brief/brief_night_greeting.svg" alt="Late night recap" width="180"> | 10 PM – 4 AM | Highlights from today and tomorrow’s forecast |

## Get started

Requires **Android 12 or newer**. Check [device and app compatibility](docs/installation.md#check-compatibility) before installing. Now Brief shares the application ID `com.kakao.taxi` with Kakao T, so the two apps cannot be installed together.

1. Open the [latest release](https://github.com/Gianeuz/brief-insight/releases/latest) on your phone. Under **Assets**, download the signed `.apk` file.
2. Open the file and follow Android’s installation prompts. Launch **Now Brief** and tap **Start Now brief** if the welcome screen appears.
3. Tap **Choose location** to search for a city or use your device’s approximate location. A saved city works without location permission.
4. Tap the gear to open **Settings**. Use **Content to include** to choose what appears in your brief.

**Already installed?** Open **Settings → Software update → Check for updates**. Download the APK and choose **Update** to keep your settings and routines. If Android reports a conflict, [check the signing requirements](docs/installation.md#check-compatibility) before uninstalling anything.

[Update reminders](docs/installation.md#update-through-github) · [Release notes](https://github.com/Gianeuz/brief-insight/releases) · [Troubleshooting](docs/troubleshooting.md)

## Make it yours

Use the list icon in **Settings** to jump to a section.

- **AI & personalization** lets you set a preferred name, language and writing style. Local summaries work without an API key. For generated highlights and news explanations, [connect your own Gemini key](docs/api-configuration.md).
- **Routines & commute** lets you schedule reminders and choose how early to leave for calendar events. [Enable ongoing updates](docs/installation.md#turn-on-ongoing-updates) to run routines.
- **Health data** lets you choose a source for activity and sleep readings. Available metrics depend on your device and permissions.

For a photo recap, tap **Use my photos** in **Memorable moments**. Tap a photo to see it full screen, then use the gallery button to browse more on your phone.

### Privacy

Your preferences, routines and cached brief are stored on your device. Fresh forecasts, headlines and update checks use the internet. If you enable Gemini, review [what gets shared](PRIVACY.md) before turning on [personal insights](PRIVACY.md#personal-insights). Now Brief never sends your photos to Gemini.

## Widgets

### Home screen

1. In **Settings → Home widget**, choose **Classic icon** or **Original**. To switch between them every 10 seconds, select both and enable **Rotate styles**.
2. Open your launcher’s widget picker and choose **Now Brief → Home · Classic icon and Original**.
3. Under **Individual widgets**, choose the style and tap destination for each widget separately.

### Lock screen

On [supported devices](docs/lockscreen.md), open **Settings → Lock screen widget** to choose cards and set how long each stays visible. Preview the cards before adding **Rotating highlights** to your lock screen. Event titles and personal greetings may be visible while your phone is locked.

With animation enabled, the Classic gradient moves each time the screen wakes. The sparkle intro plays at most once every five minutes.

[Widget customization](docs/customization.md) · [Card order and timing](docs/brief/smart-cards.md) · [Lock-screen setup](docs/lockscreen.md)

## Build from source

Install **JDK 21** and **Android SDK Platform 36**. Set `ANDROID_HOME` or configure the SDK in Android Studio. Run the Gradle wrapper from the repository root.

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug and release builds can have different signing certificates. Check [compatibility](docs/installation.md#check-compatibility) before switching builds.

Run the unit tests and Android lint with the same wrapper.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

<details>
<summary><strong>Optional Rust build and tests</strong></summary>

The default build uses Kotlin. The optional Rust library handles [heart rate percentiles](rust-core/src/health/heart_rate.rs), [sleep stage totals](rust-core/src/health/sleep.rs) and [smart card ranking](rust-core/src/personalization/ranking.rs). Each operation falls back to Kotlin if its native implementation is unavailable.

Install Rust with rustup and add the Android SDK command-line tools to your `PATH`. Gradle uses Cargo and the NDK to build the native libraries for four Android targets.

```bash
sdkmanager "ndk;28.2.13676358"
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
./gradlew -PrustCore=true :app:assembleDebug
```

For Android Studio builds, set `rustCore=true` in your local Gradle properties. Run the Rust tests and compare the JNI and Kotlin implementations on synthetic samples with these commands.

```bash
cargo test --locked --manifest-path rust-core/Cargo.toml
./gradlew -PtestRust=true :app:testDebugUnitTest --tests '*HeartRateStatsTest' --tests '*RustCoreTest' --info
```

The timing tests measure processing on the development computer. They exclude Health Connect reads, sample extraction and UI rendering. Profile on a phone to assess app performance.

</details>

## Contributing and license

Read the [contribution guide](CONTRIBUTING.md) to get started. Report security concerns through the [security policy](SECURITY.md).

Modified by **Gianeuz** and based on [NowBrief by MukulBolt9](https://github.com/MukulBolt9/xz). Licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) and [third-party licenses](app/src/main/assets/licenses/).
