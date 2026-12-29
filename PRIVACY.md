# Now Brief privacy guide

[Project](README.md) · [Manage Gemini](docs/api-configuration.md) · [Report a concern](SECURITY.md)

Now Brief uses local Android storage for settings, routines, cached content and activity records. It contacts external providers directly. Those providers can receive connection details such as an IP address in addition to the information below.

## What leaves the device

| Feature | Destination and data |
| --- | --- |
| Weather and city | Open-Meteo receives coordinates for forecasts and air quality. OpenStreetMap Nominatim receives coordinates to look up a city. A saved location can be reused when no new location is available. The last fallback is Howrah. |
| News and local information | Requests go to Philippine publishers, image hosts and public information sources including PAGASA and DOE. Article views can load third-party web content. News searches may send your query to DuckDuckGo and Wikipedia. |
| Optional Gemini | Google receives your API key in a request header. The connection test uses a sample. General briefs can include city, weather, date and hour, writing preferences and up to five headlines. Background refreshes can use quota. Confirming a news explanation sends the selected headline and available excerpt. |
| Updates | By default the app asks GitHub for the latest public release when opened and, with notifications allowed, periodically in the background. Android schedules background checks about every six hours. Opening the download sends a request to GitHub through your browser. Version comparison happens locally. The request does not include your Gemini key or personal brief. Turn this off in **Settings → Software update**. Manual checks still contact GitHub. |
| Other apps | Opening directions can send an event destination to your map app. Music links can open Spotify. Read-aloud uses your configured Android speech engine, which may use a network service. |

## Permissions and on-device data

- Calendar can supply event titles, times and places for cards and reminders. Home Wi-Fi routines may use the network name. Usage access supports local screen-time and sleep estimates.
- Health Connect and activity recognition support steps, sleep, heart rate, exercise duration, activity calories, distance and oxygen readings where available. The app reads Health Connect records. It does not write records back. General Gemini summaries exclude health, calendar, battery and Wi-Fi data.
- Notifications and the foreground service support the ongoing brief and reminders. Optional overlay access displays a floating chip. This build has no notification listener. Battery optimization settings can affect background refreshes.
- Stealth mode changes launcher visibility and may request a launcher refresh. Keep a way to reopen Now Brief before hiding its icon.
- Lock-screen content is visible to people near the device. Disable sensitive cards before sharing your screen or screenshots.

## Personal insights

Each switch in **Settings → AI & personalization** starts off. When enabled, a separate request to Google while the feed is open can include these details alongside weather and writing preferences.

- **Activity** shares today’s steps, step goal and remaining steps, yesterday’s steps when available, recorded exercise minutes and active calories.
- **Calendar** shares the number of upcoming timed events today, tomorrow’s event count and the next start times. Titles, places and notes stay on the device.
- **Battery** shares the current percentage and charging status.

These choices are separate from Android permissions. Personal insights are excluded from the saved brief, notifications, widgets and read-aloud text. The app can reuse replies in memory for 30 minutes. Changing a sharing switch, pausing Gemini or removing the key clears that memory cache. Removing the key also turns off all three sharing options. Daily usage counters store totals on this device.

## Controls and deletion

Android Settings lets you revoke permissions. Revoking location access alone does not erase a saved location. **Stop** ends the ongoing service. Clear app storage to erase local settings, caches and logs you entered, including manually recorded sleep and water. This also resets widgets and preferences.

The optional Gemini key is encrypted using Android Keystore and stored in the no-backup directory. Turn Gemini off to pause use, or select **Remove key** to delete the device copy. Revoke exposed keys in Google AI Studio. Cached summaries may remain until refreshed or cleared. Clearing app data cannot remove records held by external providers.
