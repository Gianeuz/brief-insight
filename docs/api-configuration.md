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
