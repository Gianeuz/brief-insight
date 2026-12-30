# Now Brief v1.3.10 phone test

Use the signed **Now Brief** APK from [GitHub Releases](https://github.com/Gianeuz/brief-insight/releases/tag/v1.3.10). If you previously installed **Now Brief Test**, that separate build has its own storage and permissions. Use **Open NowBrief** below the widget previews. A Gemini key is optional.

| Check | Expected result |
| --- | --- |
| Open the brief twice on a clean install | No location prompt on launch. Headlines load even if you skip weather setup. |
| Tap **Choose location → Use device location** and decline | You can still search for a city. Reopening the brief does not prompt again. |
| Search for Cebu and select the intended result | The city, temperature and hourly forecast load. Tap the landscape and confirm the same city in Weather. |
| Switch cities using **Change** under the forecast | The old forecast disappears. Check the new city after closing and reopening the app. |
| Turn on airplane mode and reopen | Saved content shows its timestamps and an offline message. Restore connectivity and tap retry. |
| Choose **Use device location**, or **Allow in Settings** after a denial | Approximate access works. If no fix is available, you can still select a city. |
| Change between Light, Dark and System, then enable OLED in Dark | Check the opening feed, expanded weather, calendar, Philippine updates, activity labels, bottom controls and system icons for contrast. |
| Add the weather widget and switch cities | The widget refreshes with the selected city's conditions. Test manual mode with Android location permission off. |
| On a supported Galaxy, check LockStar and the ongoing notification | Confirm the weather agrees with the feed. Keep your existing layout if you prefer. |

If something fails, note the phone model, Android or One UI version, theme, location mode, network state, steps and expected versus actual result. Omit private readings, exact coordinates, keys and calendar details.
