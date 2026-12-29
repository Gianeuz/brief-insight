# Contributing to Brief Insight

Use a short topic branch. Explain the user-visible change, include a focused test where practical and mention which devices you tested. Keep screenshots free of private data and label sample content.

Use JDK 21 and Android SDK 36. Before opening a pull request run

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Never include signing files, API keys, raw device captures or private development records. Preserve notices on inherited files and identify modifications. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

## Release conventions

Stable releases use numeric tags like `v1.3.1`. Keep the app version in sync and increase Android’s version code. Put up to four short bullets at the top of the release notes for the update dialog. Publish a signed APK with a checksum only after review. Drafts, prereleases and source-only releases do not trigger an install prompt. The Android workflow only verifies builds.
