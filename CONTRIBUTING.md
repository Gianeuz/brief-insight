# Contributing to Brief Insight

Use a short topic branch. Explain the user-visible change, include a focused test where practical and mention which devices you tested. Keep screenshots free of private data and label sample content.

Use JDK 21 and Android SDK 36. Before opening a pull request run

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Never include signing files, API keys, raw device captures or private development records. Preserve notices on inherited files and identify modifications. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

## Project structure

Start in [the Android source folder](app/src/main/kotlin/com/kakao/taxi/). The top level contains the daily feed, routines and widgets. The app uses Jetpack Compose for the interface, ViewModels and StateFlow for screen state, and DataStore for preferences.

| Folder | What lives there |
| --- | --- |
| `data/` | Models, repositories and the offline cache |
| `di/` | Koin dependency configuration |
| `service/` | Background refresh, ongoing notifications, the overlay and Quick Settings tile |
| `ui/` | Settings, Health Connect screens and themes |
| `updates/` | GitHub release checks and the update dialog |
| `util/` | Service and launcher helpers |

Find [unit tests](app/src/test/kotlin/com/kakao/taxi/), [Android resources](app/src/main/res/), [brief artwork](docs/brief/) and [artwork tools](tools/) in their respective directories. For changes to Now Bar, the Quick Settings tile or the overlay, test on a Samsung Galaxy and record the One UI version.

## Release conventions

Stable releases use numeric tags like `v1.3.1`. Keep the app version in sync and increase Android’s version code. Put up to four short bullets at the top of the release notes for the update dialog. Publish a signed APK with a checksum only after review. Drafts, prereleases and source-only releases do not trigger an install prompt. The Android workflow only verifies builds.
