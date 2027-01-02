# Erumi Native — Release Notes

This document contains the release history of **Erumi Native**, including new features, performance improvements, bug fixes, and technical updates.

---

## Version 2.3.0
### Multi-Theme UI Modernization, Library Update Inbox & Reading/Watch Statistics

### New Features & UI Improvements

- **6-Theme Material 3 System**: Added **Monochrome**, **Midnight Teal**, **Arctic Light**, **Graphite**, **Emerald**, and **Crimson** themes with both Dark and Light WCAG AA palettes, **Follow System / Light / Dark** modes, smooth animated transitions, and live mini-UI previews in Settings.
- **In-App Notification Bell & Inbox**: Added a top-bar notification bell with unread badge and dedicated `NotificationsScreen` (Mark all read, Clear all, Check now) backed by DataStore.
- **Library Update Notifications**: Background WorkManager checks for new anime episodes and manhua chapters with system notifications and Settings controls.
- **Advanced Watch & Read Statistics**: Added `StatsScreen` with watch time, completion rate, chapters read, streaks, 14-day/28-day activity charts, and top genres/sources.
- **Reader & Settings Polish**: Added animated show/hide reader HUD bars, moved chapter selection + `< Prev` / `Next >` to the bottom HUD bar, added a toggle switch for Unrestricted Background Downloads, simplified Download group cards, removed the redundant Home History icon (use **See All** on Continue), and removed the guided tour.

### Bug Fixes & Hardening

- **MangaDex Images Fix**: Switched MangaDex image requests to the honest app User-Agent (`ErumiNative/2.3.0 (Android; mobile)`), enabled `respectCacheHeaders(true)` in Coil, and guarded API responses against HTML challenge pages.
- **Codebase Audit Fixes**: Hardened security/networking/updater/download/sync error handling, removed dead legacy screens, and expanded unit tests (53 passing).

---

## Version 1.4.4
### Modern Floating Navigation, Branded Updater & Experience Polish

### New Features & UI Improvements

- **Modern Floating Pill Navigation**: Redesigned `MediaBottomNavBar` as a floating translucent pill dock with animated active pill highlights, spring icon scaling, haptic feedback, and smooth slide/fade transitions.
- **Branded Update Dialog**: Redesigned `UpdateDialog` with the Erumi brand mark (`ic_brand_mark`), teal gradient accent bar, status badge, and an `Installed → Available` version comparison card.
- **Keep Screen Awake in Player**: Added `FLAG_KEEP_SCREEN_ON` in `PlayerScreen` while anime is playing or buffering so the device screen does not sleep mid-episode.

### Behavior & Bug Fixes

- **Direct Bottom-Tab Navigation**: Fixed `BaseNavGraph` so tapping `Home`, `Browse`/`Discover`, `Watchlist`/`Library`, `Downloads`, or `Settings` clears nested detail screens and navigates directly to that tab instead of restoring old detail pages.
- **Automatic Launch Update Check**: Updated `UpdateManager` so the app automatically checks for a new version on every cold launch while keeping the 6-hour throttle for in-session resumes.
- **Always-On Multi-Source Manhua**: Locked Manga/Manhua catalog mode to `Auto` across all sources and removed the redundant Source selector from Manga Settings and its onboarding tour step.
- **Search Input Spacing Fix**: Fixed `SearchViewModel` and `MangaSearchViewModel` trimming spaces out of the search bar while typing multi-word titles.

---

## Version 1.4.3
### Animated Sprite Loader, Smooth Player Scrubbing & Core Architecture Fixes

### New Features & UI Improvements

- **24-Frame Running Sprite Loader**: Replaced the spinning loader in both the Anime Player and Manga Reader with a smooth, vsync-locked 24-frame `RunningSpriteLoader` (`Canvas` + `withFrameMillis`).
- **Cleaner Player Startup**: Player controls now start hidden when opening an anime or switching episodes so only the loading animation is shown until playback is ready.
- **Smooth Player Scrubbing**: Increased progress polling to 200ms and added immediate position state updates on seek so the progress bar glides smoothly without snapping back on release, while keeping controls interactive during buffering.

### Performance & Architecture

- **Shared `AppContainer` DI**: Centralized `AnimeRepository`, `MangaRepository`, `EpisodeResolver`, `UserLibraryRepository`, and `MangaSourceManager` on `ErumiApplication` so in-memory caches are shared across screens.
- **Parallel Manga Loading & Downloads**:
  - `MangaReaderViewModel` now loads reading progress, chapter pages, and chapter lists concurrently.
  - `MangaDownloadWorker` downloads up to 4 chapter pages concurrently using a bounded `Semaphore`.
- **Thread-Safe Resolver Caches**: Switched `EpisodeResolver` in-memory episode and stream caches to `ConcurrentHashMap`.

### Bug Fixes & Build

- **Detail Screen Loading State**: Fixed `DetailViewModel` prematurely clearing `isLoading` when local download flows emitted before details/episodes finished loading.
- **API Retry Backoff**: Fixed `ApiClient` reading `Retry-After` after closing the response and corrected the default retry backoff calculation.
- **Centralized Manga Image Referers**: Unified CDN `Referer` header resolution in `MangaHttpClient.refererForImageUrl()` across Coil and `MangaDownloadWorker`.
- **Home Reload Job Management**: Tracked and cancelled previous `HomeViewModel` fetch jobs on refresh/retry.
- **Unit Tests & Release Signing**: Fixed `FuzzyMatcherTest` (`OtakuCipher` `java.util.Base64` & `FuzzyMatcher` logging), added `MangaSourceAndRefererTest`, and added conditional release `signingConfigs` in `app/build.gradle.kts`.

---

## Version 1.3.0
### Manga Support, Multi-Experience Architecture & Platform Enhancements

### New Features

- **Manga/Manhua Experience**: Full manga reading support with multiple sources (MangaDex, AsuraScans, FlameComics, ManhuaPlus, ManhuaScan, Manganato)
- **Experience Selector**: Choose between Anime and Manga experiences on first launch with persistent preference
- **Manga Reader**: Horizontal/vertical/webtoon reading modes, LTR/RTL direction, image scaling, fullscreen immersion
- **Manga Library**: Downloads, history, bookmarks with offline reading support
- **Manga Discovery**: Browse by genre, status, sort options with pagination
- **Manga Search**: Multi-source search with fuzzy matching and history

### Architecture Improvements

- **Shared UI Components**: Unified `MediaPosterCard`, `ContinueMediaCard`, `SectionHeader`, `FilterChipRow`, `MediaBottomNavBar`, `MediaSearchBar` across both experiences
- **Shared Navigation**: `BaseNavGraph` and `BaseScreen` for consistent navigation patterns
- **Shared Domain Models**: `MediaChapter`, `MediaProgress` interfaces for cross-platform media handling
- **Experience-Based Routing**: `ErumiExperience` enum (SELECTOR, ANIME, MANGA) with DataStore persistence

### Technical Enhancements

- **Onboarding Tours**: `ErumiTourOverlay` with step-by-step feature highlights for both experiences
- **Branded Splash Screen**: `ErumiSplashScreen` with animated logo
- **Offline Home View**: Shared empty state component for offline scenarios
- **Download Status Badge**: Unified download status indicator component
- **Experience Tutorial Dialog**: First-run guidance for each experience

### Bug Fixes & Stability

- Improved image loading with centralized `ImageResolver` and Coil configuration
- Enhanced database operations with new DAOs for manga entities
- Better error handling in manga source parsers
- Optimized background download management

---

## Version 1.2.0
### Stability, Performance & User Experience Improvements

### Stability & Critical Fixes

- **Database Data Protection:** Removed `fallbackToDestructiveMigration()` from the Room database configuration to prevent user library data—including watch history, watchlists, and downloads—from being deleted during application updates.
- **Improved Video Stream Handling:** Reworked `DisguiseHeaderDataSource` to support buffering up to 64 KB across packet boundaries, preventing stream corruption when CDN disguise headers span multiple reads.
- **Legacy Android Compatibility:** Removed the `java.util.Base64` fallback in `OtakuCipher`, resolving `NoClassDefFoundError` crashes on Android versions below API 26.
- **Jikan API Compatibility:** Updated artwork extraction to correctly handle the Jikan v4 JSON array structure and apply appropriate language-type filters.
- **Lifecycle & Coroutine Management:** Improved flow collector and download listener lifecycle management in `DetailViewModel` and `ErumiDownloadUtil`, reducing the risk of coroutine and listener leaks.
- **Character Encoding:** Fixed corrupted UTF-8 characters across cards, carousels, and download screens.

### Performance Improvements

- **Shared Image Resolver:** Centralized `ImageResolver` through a singleton factory, reducing redundant database instances and providing consistent in-memory LRU caching.
- **Optimized Watch Progress Updates:** Reduced database writes from one-second intervals to a minimum five-second progress delta.
- **Efficient Database Queries:** Replaced full-table scans with targeted DAO queries, including `getDownloadByAnimeId`.
- **Parallel Subtitle Downloads:** Improved offline download preparation by fetching subtitle tracks concurrently using Kotlin coroutines.

### Features & User Experience

- **Watchlist Search:** Added real-time search functionality to the Watchlist screen.
- **Watch History Search:** Added real-time search functionality to the Watch History screen.
- **Watchlist Management:** Added long-press interactions with a confirmation dialog for removing titles.
- **Manual Episode Tracking:** Added `markEpisodeAsWatched()` to allow users to mark episodes as watched directly from the anime detail screen.
- **Customizable Subtitle Size:** Connected the user's subtitle size preference directly to ExoPlayer's `SubtitleView`.
- **Configurable Intro Skipping:** Added customizable intro skip duration, with an 85-second default and automatic suppression after skipping.
- **Paginated Search:** Implemented page-based pagination through `loadNextPage()` to improve search browsing.
- **Android 13+ Notification Permission:** Added runtime permission handling for `POST_NOTIFICATIONS` to support foreground download progress notifications.

---

## Version 1.1.0
### Critical Bug Fixes & Download Management Enhancements

### Bug Fixes & Reliability

- **DisguiseHeaderDataSource:** Fixed a potential `ArrayIndexOutOfBoundsException` when parsing PNG disguise headers. Improved buffer validation and handling of split or chunked headers.
- **ImageResolver:** Resolved a concurrency issue in request deduplication that could result in null returns. Improved synchronization, cleanup, error handling, logging, and cache management.
- **AnimeRepository:** Added safe handling for null `Context` parameters during repository initialization and improved ImageResolver initialization error handling.
- **AniListSource:** Fixed `ClassCastException` errors caused by attempting to cast `JsonNull` to `JsonObject`. Added null-safe JSON parsing across AniList API responses.
- **Episode Metadata:** Improved episode count resolution for titles with incomplete metadata.
- **Image Loading:** Eliminated unnecessary fallback requests caused by AniList JSON parsing errors, improving image loading performance on detail pages.

### Download Management Enhancements

**Pause & Resume Downloads**

- Added the ability to pause individual episode downloads.
- Added the ability to resume paused downloads.
- Persisted download states in the database.
- Integrated pause and resume functionality with the Media3 APIs.

**Download Queue Management**

- Added **Pause All** to pause active downloads simultaneously.
- Added **Resume All** to resume paused downloads.
- Implemented real-time tracking of active downloads.
- Improved control over multiple simultaneous downloads.

**Background Downloads**

- Enabled downloads to continue when the application is minimized or running in the background.
- Added support for continuing downloads while switching between applications.
- Added battery optimization exemption handling.
- Supported downloads while the screen is off when battery optimization restrictions are disabled.

> **Note:** Enable the Background Downloads option in Settings and follow the battery optimization instructions to use the full background download functionality.

### Battery Optimization Settings

- Added a dedicated **Background Downloads** setting.
- Added a clear enabled/disabled status indicator.
- Included instructions for configuring battery optimization.
- Supported devices running Android 6.0 (API 23) and above.

### Technical Improvements

**Release Build Optimization**

- Enabled code minification using `isMinifyEnabled = true`.
- Enabled resource shrinking to reduce release APK size.

**Database Management**

- Enabled Room schema export using `exportSchema = true`.
- Improved database schema tracking and migration planning.

**Network Configuration**

- Increased connection timeout from 15 to 30 seconds.
- Increased read timeout from 25 to 60 seconds.
- Increased write timeout from 20 to 30 seconds.
- Improved reliability for media streaming on slower network connections.

**Error Logging**

- Added more detailed error logging to `HiAnimeSource` and `AniListSource`.
- Improved network failure diagnostics with contextual information, including search queries, anime titles, and episode numbers.

**Foreground Service Stability**

- Removed automatic download service initialization from `Application.onCreate`.
- Changed service startup to occur only when required through Media3 `DownloadService`.
- Improved foreground service lifecycle management.
- Resolved startup crashes associated with download service initialization timing.

**Android Manifest Updates**

- Added `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission.
- Updated service declarations for background download support.
- Improved notification channel configuration.

**Git Repository Maintenance**

- Updated `.gitignore` to exclude APK files and release artifacts from source control.

### Interface & Navigation Improvements

**Downloads Screen**

- Added individual pause and resume controls.
- Added Pause All and Resume All queue actions.
- Improved download status indicators.
- Enhanced download queue management.

**Settings Screen**

- Added a Background Downloads section under Download settings.
- Added download background activity status indicators.
- Included user-friendly explanations and battery optimization instructions.

**Navigation**

- Integrated battery optimization settings navigation into `MainActivity`.
- Connected the Settings screen to the required permission flow.
- Improved navigation for configuring background downloads.

### Performance Improvements

**Image Loading**

- Improved AniList response handling.
- Reduced unnecessary fallback requests to Jikan and Kitsu.
- Improved anime artwork loading performance on detail pages.

**Download Performance**

- Increased maximum parallel downloads from 2 to 3.
- Increased the download thread pool size from 3 to 4.
- Improved download queue throughput.

### Compatibility & Data Integrity

- Preserved existing application functionality.
- Maintained compatibility with existing downloads.
- Added graceful error handling across the application.
- Improved resource cleanup and service lifecycle management.
- No database migrations required for this release.
- No user data loss expected.
- No additional user action required for existing downloads.

### Known Issues

No known issues documented for this release.

---

## Release Information

| Version | Release Date |
|---|---|
| 1.3.0 | November 14, 2026 |
| 1.2.0 | November 10, 2026|
| 1.1.0 | November 9, 2026 |

---

**Erumi Native**

*Built to make discovering, streaming, and managing anime a better experience.*
