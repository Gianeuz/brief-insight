# Install and update Now Brief

[Home](../README.md) · [Customize](customization.md) · [Troubleshooting](troubleshooting.md)

## Check compatibility

- Use Android 12 or newer. Samsung Now Bar generally needs a supported One UI 7 or newer device. Widgets and the standard notification are separate from Now Bar.
- The application ID is `com.kakao.taxi`. Android allows [only one app per ID and checks the signing certificate for updates](https://developer.android.com/google/play/app-updates). If you need official Kakao T, do not install this app.
- Earlier forks and test builds can have different certificates. If Android refuses an update, check the source and signature before making changes. Uninstalling can erase preferences, saved keys and local logs. Do not uninstall another app just to try this one.

## Start with the feed

1. Visit [Brief Insight releases](https://github.com/Gianeuz/brief-insight/releases). Choose a stable release with a signed APK. The source ZIP cannot be installed as an Android app.
2. Compare its SHA-256 checksum with the release checksum when provided. Open the APK and follow Android’s prompts. Keep Play Protect enabled. Stop if you see a security warning.
3. Launch **Now Brief**. Tap **Open NowBrief** below the controls. Allow location for a local forecast or leave it off. The app may reuse a previously saved city or show Howrah as its fallback.
4. Tap the forecast for **Weather** or a news heading for **News**. Use the bottom tabs in the detailed view to explore **Summary**, **Weather**, **News** and **Vitals**.

## Turn on ongoing updates

<img src="screenshots/service.png" width="300" alt="Active service, Stop button, overlay control and Open NowBrief">

1. In **Settings → General Settings**, open **Notification Permission** and allow notifications if needed.
2. Return to the launcher. Turn off **Lock-screen overlay** for the standard live notification. For the optional floating chip, enable the overlay and review Android’s display-over-other-apps permission.
3. Tap **Start**. If Android opens permission settings, return and tap **Start** again. **Active** and **Stop** confirm that the service is running.
4. Use **Stop** to end the service. [LockStar widget placement](lockscreen.md) is managed separately.

## Update through GitHub

**Updating from v1.3.1 or v1.3.2?** These versions check when opened, at most once per day. Use **Settings → Software update → Check for updates** to check immediately. Choose **Update now** to open GitHub, download the release APK and confirm the update on your phone.

### Starting with v1.3.3

Open Now Brief after installation. Under **Settings → Software update**, leave **Automatic update checks** on. The launcher and daily brief check for a newer stable APK when opened, with a 15-minute pause after a successful check. Failed checks can retry on the next open.

Allow notifications under **Settings → General Settings** to get background alerts. Android schedules a check about every six hours when connected and can delay it to save power. The ongoing brief service can stay off. A new release can trigger one notification if the app hasn’t already shown its dialog. Tap the notification to open the release on GitHub.

The in-app dialog shows your installed version, the available version and up to four highlights.

<a href="screenshots/update.png"><img src="screenshots/update.png" width="300" alt="Now Brief update dialog with four release highlights, Download APK, Remind me later and Skip this version"></a>

*The emulator uses a test build with an older version number to show how a real GitHub release appears.*

- **Download APK** opens the GitHub download in your browser. Open the file and confirm the update in Android.
- **Remind me later** pauses the dialog for 24 hours. Dismissing it has the same effect.
- **Skip this version** silences that release. A newer stable release can still appear.

Turn off **Automatic update checks** to stop automatic checks and alerts. **Check for updates** works even if you skipped a release or turned off automatic checks. **What’s new** opens the release history.
