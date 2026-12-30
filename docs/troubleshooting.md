# Troubleshooting

[All guides](README.md)

| Symptom | What to check |
| --- | --- |
| Android reports a conflict | Check for Kakao T or another build using the same ID. Only matching signatures can update an installed build. Keep apps you depend on. |
| Play Protect blocks the APK | Stop the installation. Verify the release source and checksum. Report the warning with the version and a redacted screenshot. Leave device protections on. |
| Nothing appears in Now Bar | Confirm the service says **Active** and notifications are allowed. Check your Galaxy’s live notification settings. Compatibility varies across One UI releases. |
| LockStar does not list the widget | Open Now Brief once. Reopen LockStar’s **App Widgets** picker and look for the wide pill. A home screen widget picker may show a different list. |
| Cards seem frozen | Wake the display, try **Next card**, enable at least two cards with data and check power saving. Card timing and content refresh are separate. |
| Wrong city | Tap **Change** below the forecast. A selected city stays in use until changed. If the app shows **Last known location**, check device location and refresh or pick a city manually. |
| Missing health data | Review Health Connect access and your fitness app’s sync. Missing records do not mean zero activity. |
| No AI summary | Test the key in Settings. Check the quota, connection and availability of current weather and news. Local summaries remain available. |
| No background alert | Open v1.3.3 or later once. Enable automatic checks and Android notifications, including the Software updates channel. A release already shown in the app won’t send a second alert. |
| No update prompt | Use **Settings → Software update → Check for updates**. The checker requires a newer stable tag with an APK. Network errors and rate limits can delay a check. |
| Launcher icon hidden | Use the **Open NowBrief** Quick Settings tile to reopen the app and disable Stealth mode in Settings. |

For bug reports include the build number, Android and One UI versions, and steps to reproduce. Remove location, health details, notifications and keys from any attachments.
