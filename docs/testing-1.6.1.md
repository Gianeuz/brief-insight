# Now Brief v1.6.1 stability checks

Update Now Brief through **More → Settings → Software update** or install the [signed v1.6.1 APK](https://github.com/Gianeuz/brief-insight/releases/tag/v1.6.1). The separate **Now Brief Test** app keeps its own settings. Use the same app throughout these checks.

## Offline recovery

1. Choose a forecast city, refresh Today and wait for weather and news to load.
2. Turn off the network, close the app and reopen it. Check that the saved brief opens and shows its previous update times.
3. Restore the connection and pull down on Today. Confirm the offline message clears after a successful refresh.

The cache reader checks news, weather and the summary separately. Automated tests cover a corrupt forecast alongside valid headlines and a missing article URL. You do not need to edit or clear app data.

## Calendar and reminders

- Start the live brief and allow notifications. Set a weekday reminder for 11:59 PM. If Android runs the check just after midnight, the five-minute window should still use the original weekday. A reminder already delivered before midnight should stay silent after midnight.
- Test the bedtime routine after being offline for more than 90 minutes. An old forecast should fall back to the schedule reminder.

## Weather and news

- Choose cities in different time zones. On Weather, verify the sunrise and sunset display changes with the selected city. During daylight, leave the card visible for a minute and check the countdown.
- In News, start a search and dismiss the answer while it is loading. Ask a different question. The first answer should stay dismissed.
- In Philippine updates, try the Weather and Suspensions filters. Flood control budget stories and roadwork suspensions should no longer match those terms alone.

## Activity and battery

- On a phone using the built-in step counter, compare Today and Vitals before and after midnight. The first sensor reading of the day establishes a baseline. Subsequent readings count the difference. Health Connect records take priority when available.
- Background the app, then return and walk a short distance. Verify that step updates resume. A missing sensor reading should not appear as a measured zero.
- Check the rotating widget after a storm forecast hour ends. On refresh, that expired hour should no longer be presented as upcoming.

For a repeatable issue, record the phone model, Android or One UI version, screen, steps to reproduce and expected result. Omit private event titles, locations and API keys.
