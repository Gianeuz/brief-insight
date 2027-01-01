# Make Now Brief yours

[All guides](README.md) · [LockStar setup](lockscreen.md)

## Today feed

Open the main brief, tap the information button, then choose **Card layout**. Choose the edition at the top. Changes save on this device.

- Drag a handle to change the order. With TalkBack, use the handle’s **Move up** and **Move down** actions.
- Tap the pin to keep a card above unpinned cards. Drag within either group to reorder it.
- Tap the red minus to hide a card. Restore it under **Hidden**. Cards such as departures only appear when there’s something to show.
- **Compact** reduces the space between cards and shortens calendar and summary previews. **Expanded** restores the details.
- **Reset this edition** restores one default layout. **Apply to all editions** replaces all four layouts after confirmation.

The greeting and shortcuts remain available. Hiding a card changes the feed only. Use **Settings** for permissions and Gemini sharing. Home and lock screen widgets have separate controls.

Tap the eye in **Card layout** to preview the saved order. The live brief skips unavailable cards. Under **Smart cards**, **Prioritize urgent cards** can move deadlines, rain, low battery or imminent trips just below pins. **Weekend mode** can also change the order on Saturday and Sunday. Turn both off for strict manual order.

## Timing, cards and history

- **Briefing times** controls the four local start times. Auto defaults to 04:00, 12:00, 17:00 and 22:00. A manual edition overrides Auto. With sleep timing enabled, available Health Connect readings can adjust wake, evening and late night.
- **Smart cards** includes contextual greetings, expandable details, repeated summary handling and optional Spotify controls. Grant notification access to control an active Spotify session. Recent tracks are limited to those observed while the card is open.
- Add course codes and rooms to calendar events and set due dates in **My tasks**. The school card recognizes class titles and shows upcoming deadlines. Enable **Class reminders** in routines with ongoing updates running. Calendar birthdays and anniversaries appear when recognized.
- The evening bedtime suggestion uses tomorrow’s first timed event, the Vitals sleep goal, one hour to prepare and your travel time. Sleep variation, daily comparisons, top apps and battery estimates depend on available readings and permissions.
- Open **History** from the information button to start saving daily records. Weekly and monthly totals cover recorded days only. Turn off **Save briefing history** to delete records.
- **Colors and motion** controls the accent, weather background, animation speed and haptic feedback. **Data and battery** controls offline mode, home rotation on low battery, automatic weather, headline and summary refresh intervals, and the daily Gemini request limit. Zero means unlimited. Failed requests can count. Pull to refresh manually. Automatic checks depend on the app or ongoing service running and Android scheduling.
- **Backup and restore** exports layouts, home style and selected display, timing and refresh settings. Restoring replaces those preferences. See [privacy](../PRIVACY.md#local-cards-and-exports).

## New in v1.6.0

Update from **More → Settings → Software update** or download the [signed APK](https://github.com/Gianeuz/brief-insight/releases/tag/v1.6.0). The separate **Now Brief Test** app keeps its own data.

### Philippine updates

1. On **Today**, find **Across the Philippines**. Pin **Philippine updates** in the feed editor to bring it to the top.
2. Expand the holiday list and tap a date to open its official source. The built-in calendar covers selected nationwide non-working dates through 2027. Break lengths assume a Monday–Friday schedule.
3. Tap **Check again**. PAGASA and DOE show their own last successful checks in Manila time. These times indicate when the app checked each source. A report expires after 30 minutes. If a page is unavailable or its format changes, open the source directly.
4. Choose **Suspensions**, **Weather** or **Fuel**. Type a city or province to filter the headlines already loaded. Clear the field to see the national selection. Check school or local government announcements before relying on suspension coverage.

### Individual widgets

1. Place two Now Brief home widgets on your launcher. Open **More → Home widget → Individual widgets**. Each entry shows its type, ID and size. Tap one to see a preview.
2. Set one layout to **Tasks** and its tap action to **Today**. Set the other to **Weather** and choose the **Weather** tab. Save each one and tap both on the launcher.
3. Check off a task and confirm that the widget shows counts only. Resize it and verify that the selected layout stays in place. **Reset this widget** followed by **Save** restores the default layout and Today shortcut for that copy. Lock screen cards are managed separately.

### Contextual routines

Start the live brief under **More** and allow notifications. Open **More → Settings → Routines & commute**. Android can delay the service.

- Add a routine with **Tasks due** as its notification. Choose a daily time a few minutes ahead. Check that only counts appear for open tasks due today or earlier. If there are none, the notification is skipped.
- For **Departure reminders**, grant calendar access and choose your usual travel time. **Extra time for rain** is off by default. Choose 5, 10, 15 or 30 extra minutes. The app uses the selected forecast city and the ordinary trip window before an in-person event. It does not look up the event address or traffic. A forecast older than 90 minutes or missing hourly data leaves your base time unchanged.
- Compare the departure card with the reminder. For a 9 AM event with 30 minutes of travel and 10 extra minutes, a rainy 8:30–9 AM forecast moves the reminder to 8:20 AM. The event should trigger only once.

## Personal insights in v1.5.0

**My tasks** uses the same checklist as **Personal insights → Manage tasks**. Tap **Add task** or **Add or manage**, enter a title and due date, then save. Tap a row to check it off or reopen it. The soonest unfinished tasks come first. Compact shows two rows and Expanded shows four before **Show all**. Due dates do not schedule notifications. When an upcoming event is within half an hour, the card shows the remaining time alongside your open task count.

**Highlights** appear when the app has relevant local information. Tap the action to open the forecast, Vitals, calendar event, alarms or battery settings. Tap the close icon to dismiss a highlight for this edition in the current session. You can restore dismissed highlights. A new event, impending start, storm or more urgent battery reading can surface again. These controls leave Gemini suggestions and widgets alone.

**Weekly recap** counts tasks by due date. Completing an older task updates its status, without changing the date it was due. The seven-day overview includes today. Comparisons use the seven complete days ending yesterday and the seven before that. Each metric needs at least three weekdays with readings in both weeks. Missing readings are skipped and measured zeros count.

## Phone checks for v1.5.0

1. Update the separate **Now Brief Test** app. Check your pinned cards and find **My tasks** in the feed editor. A previously customized layout may place new cards at the end.
2. Try offline with no Gemini key. Add a task due yesterday and one due today. Complete the first, restart, reopen it and check the order and weekly count.
3. Hide **My tasks**, restore it, and try Compact and Expanded. Verify that the same list appears in Settings.
4. With multiple local highlights, expand, dismiss and restore one. Try its shortcut and return to Today.
5. Check **Weekly recap** with and without Health Connect access. Verify that missing days do not show as zeros. Try large text and dark mode.

## Phone checks for v1.4.0

1. Swipe left through Main, Weather, News and Vitals. Check that the next swipe returns to Main and widget controls remain in Settings.
2. Drag a card, pin another, hide a third, select Compact and reopen the app. Confirm the order, visibility and size persisted.
3. Switch editions in the editor and verify that changes stay separate. Test applying to all editions and resetting one.
4. Pull down from the top of Today, then try offline. Check the retry message, saved content and the detailed tabs.
5. Try large text, dark mode, landscape and the Quick Settings tile. Check the home and lock screen widgets on a supported phone.

## Home screen

1. In **Settings → Home widget**, choose **Classic icon** or **Original**. Select both to rotate. **Switch interval** sets the time between changes for all rotating home widgets, from 1 to 60 seconds. The default is 10 seconds.
2. Turn off **Rotate styles** to keep the first style on screen. Uncheck either style to use the other one by itself.
3. Tap **Preview widget** to check the time-of-day colors. On your launcher, open **Widgets → Now Brief** and add **Home · Classic icon and Original**.
4. Under **Individual widgets**, choose **Default** to follow the home settings or **Rotate** to cycle both styles on that widget. You can set its tap destination separately. **Next event** shows the next timed calendar entry today or tomorrow. Set the home gradient and background opacity in Home widget. Low-battery pause applies at 20% or below while unplugged.

## Lock screen

1. In **More** find **Lock screen** and tap **Customize**. Adjust **Pill height** to leave room for the clock and media controls.
2. The lock screen widget always uses **Classic**. For a moving time-of-day gradient, turn off **Match wallpaper colors** and enable **Animate icon and gradient**. The gradient animates on each wake. The sparkle intro plays at most once every five minutes. Reduce motion and Battery Saver pause the effect.
3. Under **Available cards**, enable what you need. In **Card rotation**, drag the handles or use the arrows. Tap a timer to change how long a card stays visible.
4. Turn **Smart rotation** off to keep manual ordering. Use **Next card** to preview, then **Done**. Changes apply to all copies of the rotating widget.
5. Follow [Add the widget to LockStar](lockscreen.md). See [card timing and permissions](brief/smart-cards.md) for details.

## Appearance

Open **Settings → General**. Choose **System**, **Light** or **Dark**. The sun or moon button in the detail view switches directly between light and dark. Turn on **OLED theme** for deeper blacks in dark mode. **Reduce motion** simplifies the animations. Android Battery Saver can also limit motion.

Cards fade and rise in sequence each time you open the brief, even if you already viewed that edition. Tap **Full summary** to see the opening cards animate there too. Gemini suggestions fade in as they arrive, even after the rest of the brief is visible. When weather or news finishes loading, it won’t restart your personal request. **Reduce motion** and Battery Saver skip the entrance.

The late-night recap runs from 10 PM until 4 AM and stays the same edition across midnight.

The forecast card plays a short sunrise or sunset when it comes into view. The sun settles according to the forecast location’s daylight times. Clouds, rain, snow and mist move with the reported weather. Scrolling the sky off screen pauses it. **Reduce motion** keeps the scene still.

## Routines and language

Use **Settings → Routines & commute** to add a reminder, choose a trigger and set the travel allowance. Start the service to run routines. Android can delay background work. Travel time uses your allowance, without live traffic estimates.

Enter a name, nickname or title in **Settings → AI & personalization → Preferred name**. The greeting preview updates as you type. Clear the field to restore automatic greetings. The brief and read-aloud greeting use this name independently of the lock screen. It works without a Gemini key.

Use **Settings → AI & personalization → Brief language** for English, Filipino or Taglish. Language changes apply on the next summary refresh.
