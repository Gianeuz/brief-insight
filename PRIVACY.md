# Now Brief privacy guide

[Project](README.md) · [Manage Gemini](docs/api-configuration.md) · [Report a concern](SECURITY.md)

Now Brief uses local Android storage for settings, routines, cached content and activity records. It contacts external providers directly. Those providers can receive connection details such as an IP address in addition to the information below.

## What leaves the device

| Feature | Destination and data |
| --- | --- |
| Weather and city | Open-Meteo receives your submitted city search and the coordinates used for forecasts and air quality. The selected city is stored locally and works without device permission. With device location, OpenStreetMap Nominatim receives coordinates to look up a city. Device fixes are reused for up to 30 minutes. If a new fix is unavailable, the app can reuse the last fix for up to 24 hours while it has permission. Offline forecasts show their update time. |
| News and local information | Requests go to Philippine publishers, image hosts and public information sources including PAGASA and DOE. Article views can load third-party web content. News searches may send your query to DuckDuckGo and Wikipedia. |
| Optional Gemini | Google receives your API key in a request header. The connection test uses a sample. General briefs can include city, weather, date and hour, writing preferences and up to five headlines. Background refreshes can use quota. Confirming a news explanation sends the selected headline and available excerpt. **Ask Gemini** sends the typed question, forecast context and enabled personal insights. Anything you type into that question is shared, even if its category is disabled. **Ask locally** uses on-device rules. |
| Updates | By default the app asks GitHub for the latest public release when opened and, with notifications allowed, periodically in the background. Android schedules background checks about every six hours. Opening the download sends a request to GitHub through your browser. Version comparison happens locally. The request does not include your Gemini key or personal brief. Turn this off in **Settings → Software update**. Manual checks still contact GitHub. |
| Other apps | Opening directions can send an event destination to your map app. Music links can open Spotify. Read-aloud uses your configured Android speech engine, which may use a network service. |

## Permissions and on-device data

- With photo access, Memorable moments can browse up to 30 matching images on the device. The collage shows a selection. Now Brief does not upload them to Gemini. Tapping **Open in Samsung Gallery** lets Samsung Gallery or an available image viewer read the selected photo.
- Calendar can supply event titles, times and places for cards and reminders. Home Wi-Fi routines may use the network name. Usage access supports local screen-time and sleep estimates.
- Health Connect and activity recognition support steps, sleep, heart rate, exercise duration, activity calories, distance and oxygen readings where available. The app reads Health Connect records. It does not write records back. General Gemini summaries exclude health, calendar, battery and Wi-Fi data.
- Notifications and the foreground service support the ongoing brief and reminders. Optional overlay access displays a floating chip. An optional notification listener supports counts and gives Android media session access for optional Spotify controls. The Spotify card keeps recent track labels in memory while open. Android grants broad access to notifications, including their contents. The app counts dismissible entries without reading message text or saving notifications. You can revoke notification access in Android settings. Battery optimization settings can affect background refreshes.
- Stealth mode changes launcher visibility and may request a launcher refresh. Keep a way to reopen Now Brief before hiding its icon.
- Lock-screen content is visible to people near the device. Disable sensitive cards before sharing your screen or screenshots.

## Personal insights

Each switch in **Settings → AI & personalization** starts off. When enabled, a separate request to Google while the feed is open can include these details alongside weather and writing preferences.

- **Activity** shares today’s steps, step goal and remaining steps, yesterday’s steps when available, recorded exercise minutes and active calories.
- **Calendar** shares the number of upcoming timed events today, tomorrow’s event count and the next start times. Titles, places and notes stay on the device.
- **Battery** shares the current percentage and charging status.

- **Sleep** shares the longest recorded overnight session’s start, end and sleep minutes. **Health** shares available daily averages for heart rate and resting heart rate. **Daily trends** shares today’s step count and the average and number of recorded days in the preceding six days. Each uses its own switch.
- **Screen time** shares screen-on minutes, unlock count and the average and number of recorded days in the previous three days. App names stay private. **Alarms** shares the next alarm date, time and minutes remaining without labels.
- **Media** shares playback status and minutes observed while the brief is open today. The timer lives in memory and resets when the app process ends. **Notifications** shares the count of active dismissible notifications excluding group summaries. Android does not indicate whether each was read.
- **Tasks & reminders** shares separate pending, overdue and completed counts. Task titles and due dates stay local. **Personal goals** shares goal names, daily targets and progress.
- **Commute** shares the schedule and estimated duration you enter. **About me** shares nonempty occupation, sleep schedule, work schedule, interests and custom instructions. Your preferred greeting name remains local. Avoid putting sensitive information in shared fields.

In v1.5.0, **My tasks** displays task titles and due dates on Today. Hide the card in the feed editor to keep titles off the feed. The separate **Weekly recap** shows task counts and can read up to 15 calendar days of authorized step and sleep totals for local comparisons. The comparison history is not sent to Gemini. The **Daily trends** sharing switch still uses its existing six-day baseline.

Profile, commute, checklist and goal entries are saved in app-private preferences. Turn sharing off to keep entries locally. Clear fields or remove list items and save to delete them. **Preview shared data** builds the current personal prompt locally, without contacting Google. Readings can change before the next request.

These choices are separate from Android permissions. Personal insights are excluded from the saved brief, notifications, widgets and read-aloud text. The app can reuse replies in memory for 30 minutes. Changing a sharing switch, pausing Gemini or removing the key clears that memory cache. Removing the key also turns off all personal sharing options. Daily usage counters store totals on this device.

## Local cards and exports

- **History** is opt-in. Opening the brief can save a daily summary, steps and completed task counts in private storage. The app keeps up to 62 days, trimming older records when it updates the archive. Turning off **Save briefing history** clears the archive. Monthly photos are read from the device library.
- **Follow last night’s sleep** can save recent wake and bedtime values for local scheduling. Usage access can show your most-used apps locally. Battery estimates use available device readings.
- Class reminders, upcoming celebrations and **Next event** use your calendar. Event titles, times and locations can be visible on the home screen. Reminder notifications may appear on the lock screen.
- **Backup and restore** saves selected settings and layouts in an unencrypted JSON file at the location you choose. It excludes API keys, history, personal records and sharing permissions. The selected storage provider may sync files. Delete exported copies separately.
- **Offline only** blocks new app requests, including update checks and Gemini. It cannot stop a browser, map, music player or speech engine you open from connecting independently.

## Controls and deletion

In v1.6.0, the Philippine headline filter matches text on the device. Checking official sources contacts PAGASA and DOE without the filter text. The optional rain allowance compares event times against the selected city’s saved forecast locally. The event location is not sent to the forecast provider. Opening a map separately can share the place with the maps app. The optional Tasks widget and Tasks due routine show counts without titles. Counts on a home widget are visible to people who can see your home screen.

Android Settings lets you revoke permissions. Revoking location access stops use of device coordinates for new forecasts. It does not erase the saved fix or disable a manually selected city. **Stop** ends the ongoing service. Clear app storage to erase local settings, caches and logs you entered, including manually recorded sleep and water. This also resets widgets and preferences.

The optional Gemini key is encrypted using Android Keystore and stored in the no-backup directory. Turn Gemini off to pause use, or select **Remove key** to delete the device copy. Revoke exposed keys in Google AI Studio. Cached summaries may remain until refreshed or cleared. Clearing app data cannot remove records held by external providers.
