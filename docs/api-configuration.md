# Optional Gemini summaries

[All guides](README.md) · [Privacy](../PRIVACY.md)

Now Brief starts with local summaries. You can leave Gemini off and still use the feed and widgets. Weather and news need internet access to refresh.

<img src="screenshots/gemini.png" width="320" alt="Gemini settings after setup, with connection test, removal and language choices">

1. Open **Settings → AI & personalization → Add API key**. You can also use the Gemini switch to begin setup.
2. Create a key in [Google AI Studio](https://aistudio.google.com/apikey). Check the project’s quota and billing settings. Keep the key private.
3. Paste it in the masked field and select **Test & enable**. A short sample request goes to Google. A successful test saves the key encrypted on this device and turns on Gemini.
4. Choose **English**, **Filipino** or **Taglish** and refresh the brief with current weather and headlines.
5. **Test connection** checks an existing key. **Replace key** checks a replacement before saving it.

Switch Gemini off to pause automatic requests. **Remove key** deletes the local copy. To revoke a key everywhere, use Google AI Studio. Previously generated content may remain in the cached brief until refreshed.

When enabled, full refreshes can send time, city, weather, language and headlines to Gemini 3.1 Flash-Lite. This includes background refreshes. Requests use your Google project’s quota and may cost money. Five-minute quote rotation stays local. When Gemini is unavailable, the app can use local templates.

## Customize your brief

Choose a friendly, professional, motivational or casual tone and a short, balanced or detailed response. English, Filipino and Taglish are available. Refresh the brief to apply the changes.

- Look for **Gemini** labels on smart highlights, morning or afternoon plans, evening recaps, outfit advice and tomorrow’s preparation tips. Forecast and schedule data determine which suggestions appear. Local alerts remain visible.
- Under **Personal insights**, enable activity, calendar or battery separately. See [the data each option shares](../PRIVACY.md#personal-insights). The app needs access to a data source before it can use those readings. Leave the switches off for a general brief.
- Select **Explain with Gemini** on a headline in the feed or News tab, then confirm. The explanation uses the headline and available excerpt. Open the original story to verify details.

## Requests and usage

A full refresh with current weather and news combines the general summary and focus goal in one request. A separate request can add personal insights while the feed is open. Explanations run on demand. Matching replies can be reused in memory for 30 minutes. Changes to the facts, language or writing style can trigger a new request.

**Gemini usage today** shows attempts, reported tokens and cached replies on this device since local midnight. Tests and failed attempts count as requests. The totals exclude activity on other devices and cannot determine your bill or remaining quota.
