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

<img src="screenshots/update.png" width="310" alt="Demonstration of an available update with three choices">

*Simulated release for this guide. The example version is not a published release.*

The launcher and daily brief share a check for stable releases, enabled by default and limited to once every 24 hours. A new commit alone does not trigger a popup. A newer numeric release tag and an uploaded APK are required.

- **Update now** opens the tagged release on GitHub. Download and confirm installation yourself.
- **Remind me later** waits 24 hours. Dismissing the dialog has the same effect.
- **Skip this version** suppresses that release. A newer stable version can still appear.

<img src="screenshots/update-settings.png" width="340" alt="Software update settings with automatic checks and a manual button">

In **Settings → Software update**, disable automatic checks or tap **Check for updates** at any time, including after skipping a release. **What’s new** opens the release history. Older versions without the checker need one manual installation first.
