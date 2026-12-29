# Now Brief privacy guide

[Project](README.md) · [Manage Gemini](docs/api-configuration.md) · [Report a concern](SECURITY.md)

Now Brief uses local Android storage for settings, routines, cached content and activity records. It contacts external providers directly. Those providers can receive connection details such as an IP address in addition to the information below.

## What leaves the device

| Feature | Destination and data |
| --- | --- |
| Weather and city | Open-Meteo receives coordinates for forecasts and air quality. OpenStreetMap Nominatim receives coordinates to look up a city. A saved location can be reused when no new location is available. The last fallback is Howrah. |
| News and local information | Requests go to Philippine publishers, image hosts and public information sources including PAGASA and DOE. Article views can load third-party web content. News searches may send your query to DuckDuckGo and Wikipedia. |
| Optional Gemini | Google receives your API key in a request header. The connection test uses a sample. Generated briefs can include the city, weather, time, selected language and headlines. Background refreshes can use quota. |
| Updates | By default the app asks GitHub for the latest public release when opened, at most once per day automatically. Version comparison happens locally. The request does not include your Gemini key or personal brief. Turn this off in **Settings → Software update**. Manual checks still contact GitHub. |
| Other apps | Opening directions can send an event destination to your map app. Music links can open Spotify. Read-aloud uses your configured Android speech engine, which may use a network service. |

## Permissions and on-device data

- Calendar can supply event titles, times and places for cards and reminders. Home Wi-Fi routines may use the network name. Usage access supports local screen-time and sleep estimates.
- Health Connect and activity recognition support steps, sleep, heart rate, activity calories, distance and oxygen readings where available. The app reads Health Connect records. It does not write records back. The Gemini prompt does not include health readings, calendar details or Wi-Fi names.
- Notifications and the foreground service support the ongoing brief and reminders. Optional overlay access displays a floating chip. This build has no notification listener. Battery optimization settings can affect background refreshes.
- Stealth mode changes launcher visibility and may request a launcher refresh. Keep a way to reopen Now Brief before hiding its icon.
- Lock-screen content is visible to people near the device. Disable sensitive cards before sharing your screen or screenshots.

## Controls and deletion

Android Settings lets you revoke permissions. Revoking location access alone does not erase a saved location. **Stop** ends the ongoing service. Clear app storage to erase local settings, caches and logs you entered, including manually recorded sleep and water. This also resets widgets and preferences.

The optional Gemini key is encrypted using Android Keystore and stored in the no-backup directory. Turn Gemini off to pause use, or select **Remove key** to delete the device copy. Revoke exposed keys in Google AI Studio. Cached summaries may remain until refreshed or cleared. Clearing app data cannot remove records held by external providers.
