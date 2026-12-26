<div align="center">

<img width="192" height="192" alt="appicon" src="https://github.com/user-attachments/assets/713a30cd-b1b9-4da0-b4a2-cd0df6db0fe3" />


# ERUMI ANDROID

**Unified Native Android App for Anime Streaming and Manhua / Manga Reading**

[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.02.00-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Material 3](https://img.shields.io/badge/Material%203-Dark%20Cinema%20%7C%20OLED-14B8A6)](https://m3.material.io/)
[![Media3 ExoPlayer](https://img.shields.io/badge/Media3%20ExoPlayer-1.3.0-00A8E8)](https://developer.android.com/media/media3/exoplayer)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--34)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Version](https://img.shields.io/badge/Version-2.1.0-0F766E)](https://github.com/jhudel26/Erumi-Android-App/releases)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

*Clean Architecture · MVVM · Jetpack Compose · Kotlin Coroutines & Flow*

</div>

---

## Disclaimer

> **Educational Purpose Only**
>
> This project does not host, store, or distribute any copyrighted media. All content is resolved in real time from publicly accessible third-party sources. This codebase is intended strictly for educational and research purposes, demonstrating native Android architecture, Media3 HLS streaming, multi-source aggregation, and offline storage.
>
> Users are solely responsible for ensuring their usage complies with applicable local laws and the terms of service of third-party websites.

---

## Key Features

| Feature | Description |
|---------|-------------|
| **Unified Anime & Manhua Experience** | Single floating pill navigation bar (`Home`, `Anime`, `Manhua`, `Library`, `Settings`) with tab state preservation, mixed spotlight hero carousel, unified **Continue Watching & Reading** shelf, and `All / Anime / Manhua` filter pills across Search, Library, History, and Downloads. |
| **Live Theme Presets** | Switch live between **Dark Cinema** (deep obsidian `#070B0F` with cinema teal `#14B8A6`) and **OLED Black** (true `#000000`). |
| **Cinema Video Player** | Media3 ExoPlayer (`1.3.0`) with HLS adaptive streaming, `H.264`/`H.265`/`AV1` preference, external (`WebVTT`/`SRT`/`TTML`) & embedded subtitles, live `SUB`/`DUB` switching (preserving position), `0.5x–2.0x` playback speeds, `Fit`/`Crop`/`Stretch` aspect modes, Skip Intro (`60–105s`, default `85s`), 5-second auto-next countdown, brightness/volume vertical drag gestures, double-tap seek/toggle, screen lock, and `FLAG_KEEP_SCREEN_ON`. |
| **Progressive Multi-Source Manhua Engine** | Queries 6 registered sources in parallel via `channelFlow` (6s per-source timeout), emits progressive merged snapshots, deduplicates titles and chapters, and automatically falls back across sources for missing chapters or pages. |
| **Flexible Manga / Manhua Reader** | Vertical webtoon scroll and horizontal pager (`LTR`/`RTL`), `Fit Width`/`Fit Height`/`Original` scaling, fullscreen immersion, **per-page Auto-Scroll** (`2s–60s`, default `5s`, keeps screen awake), adjacent chapter navigation, and auto-saved reading progress. |
| **Consolidated Offline Downloads** | Media3 foreground `DownloadService` (`ErumiDownloadService`) for anime episodes (up to 3 parallel downloads + concurrent `.vtt` subtitle caching) and `WorkManager` (`MangaDownloadWorker`) for manhua chapters (up to 4 concurrent pages via `Semaphore(4)`), unified under one Downloads hub with dedicated offline detail views and Wi-Fi-only / battery optimization controls. |
| **Anti-Hotlinking Pipeline** | Custom `DisguiseHeaderDataSource` strips prepended 1×1 PNG disguise headers (`\x89PNG...IEND`) from MPEG-TS segments on the fly (up to 64 KB buffered across packet boundaries), paired with `StreamRefererRegistry` (LRU 500) and centralized `MangaHttpClient.refererForImageUrl()`. |
| **Optional LAN Desktop Sync** | Sync anime/manhua library, watch/read history, and read chapters with a companion desktop server over LAN/Wi-Fi via Google Play Services ML Kit **QR Code scanning** (no camera permission required) or manual URL + pairing code entry. |
| **Custom Branded Polish** | System SplashScreen handoff to `ErumiSplashScreen`, 24-frame vsync-locked `RunningSpriteLoader` (`Canvas` + `withFrameMillis`), pull-to-refresh, shimmer loaders, offline empty states, and an interactive spotlight onboarding tour (`ErumiTourOverlay`). |
| **Cloudflare R2 Update Checker** | Checks `update.json` on app launch and on resume (6-hour throttle), validates HTTPS, allowed host, SHA-256 format, `publishedAt`, and optional `SHA256withECDSA` manifest signature, then opens the verified APK URL in the system browser. |

---

## Screenshots

<div align="center">

| Home (Unified Feed) | Anime Catalog | Manhua Catalog |
|:---:|:---:|:---:|
| ![Home](Screenshots/home.png) | ![Anime Catalog](Screenshots/anime_catalog.png) | ![Manhua Catalog](Screenshots/manhua_catalog.png) |

| Unified Search | Anime Details | Manhua Details |
|:---:|:---:|:---:|
| ![Search](Screenshots/search.png) | ![Anime Details](Screenshots/animedetailpage.png) | ![Manhua Details](Screenshots/manhuadetailpage.png) |

| Manhua Reader (Auto-Scroll) | Library | History |
|:---:|:---:|:---:|
| ![Manhua Reader](Screenshots/manhuareader.png) | ![Library](Screenshots/library.png) | ![History](Screenshots/history.png) |

| Offline Downloads | Offline Chapter Detail | Settings & Theme |
|:---:|:---:|:---:|
| ![Downloads](Screenshots/offlinedownload.png) | ![Offline Detail](Screenshots/offlinedetailpage.png) | ![Settings](Screenshots/settings.png) |

| Desktop Sync & Updater |
|:---:|
| <img src="Screenshots/settings_sync.png" alt="Desktop Sync & Updater" width="260" /> |

| Video Player (Landscape) |
|:---:|
| ![Player](Screenshots/player.png) |

</div>

---

## Architecture

Erumi Native follows **Clean Architecture** and **MVVM**, wired through a centralized lazy DI container (`AppContainer` on `ErumiApplication`) so in-memory caches and repositories are shared across screens.

```text
+----------------------------------------------------------------------+
|                          PRESENTATION LAYER                          |
|  - Jetpack Compose UI (Material 3 · Dark Cinema & OLED Black)        |
|  - Unified Screens (Home, Search, Library, History, Downloads,       |
|                     Settings) + Dedicated Anime & Manhua Catalogs    |
|  - ViewModels (StateFlow & Kotlin Coroutines) + ErumiNavGraph        |
+----------------------------------^-----------------------------------+
                                   |
+----------------------------------v-----------------------------------+
|                             DOMAIN LAYER                             |
|  - Models (Anime, Episode, StreamSource, Manga, MangaChapter, Sync)  |
|  - Shared Interfaces (MediaChapter, MediaProgress)                   |
|  - Resolvers & Matchers (EpisodeResolver, FuzzyMatcher, OtakuCipher) |
+----------------------------------^-----------------------------------+
                                   |
+----------------------------------v-----------------------------------+
|                              DATA LAYER                              |
|  - Anime Sources (AllAnime/mkissa, AniList, HiAnime, AniDB, AniNeko) |
|  - Manga Sources (ElfToon, AsuraScans, FlameComics, ManhuaPlus,      |
|                   Manganato, ManhuaScan)                             |
|  - Room Databases (erumi_native_db v3 & erumi_manga_db v1)           |
|  - 5 Preferences DataStores + Shared OkHttp Connection Pool          |
|  - Media3 DownloadService, WorkManager, Coil, LAN DesktopSyncManager |
+----------------------------------------------------------------------+
```

### Project Structure

```text
app/src/main/java/com/erumi/nativeapp/
├── core/
│   ├── common/           # Constants (endpoints, defaults, themes), Resource wrapper
│   ├── database/         # Room AppDatabase (v3), 7 DAOs, 8 Entities, DatabaseConverters
│   ├── datastore/        # UserPreferencesDataStore (erumi_preferences)
│   ├── di/               # AppContainer (app-scoped lazy DI container)
│   ├── download/         # ErumiDownloadService, ErumiDownloadUtil, DownloadHelper
│   ├── image/            # ImageResolver (LRU + Room 7d cache), CoilConfig, Jikan & Kitsu providers
│   ├── network/          # SharedHttpPool, ApiClient, DisguiseHeaderDataSource, ErumiDataSourceFactory, StreamRefererRegistry
│   ├── sync/             # DesktopSyncManager, SyncModels, SyncPreferences (QR + LAN sync)
│   ├── updater/          # UpdateManager, UpdateChecker, UpdateConfig, UpdateDialog, UpdateModels, UpdatePreferences (+ legacy ApkDownloader/Verifier/Installer)
│   └── utils/            # FuzzyMatcher, OtakuCipher, FormatAndNetworkUtils, JsonExtensions
├── data/
│   └── repository/       # AnimeRepository (5m home TTL cache), UserLibraryRepository
├── domain/
│   └── model/            # Anime, AnimeRelation, Episode, SubtitleTrack, StreamSource, WatchProgress, DownloadStatus, DownloadItem, UserSettings
├── engine/
│   ├── sources/          # AnimeSource, AllAnimeSource, AniListSource, HiAnimeSource, AniDBSource, AniNekoSource
│   └── resolver/         # EpisodeResolver (LRU-cached waterfall pipeline + AniList alias fallback)
├── features/
│   ├── home/             # Unified Home feed (mixed hero carousel, Continue Watching & Reading)
│   ├── browse/           # Anime catalog with Format/Sort/Status/Genre bottom sheet & infinite scroll
│   ├── search/           # Unified Anime & Manhua debounced search (400ms), history, popular tags
│   ├── anime_details/    # Collapsing header, synopsis, relations, 50-ep chunks, batch "Next 5" download
│   ├── player/           # Media3 cinema player (subtitles, Sub/Dub, speed, gestures, lock, auto-next)
│   ├── watchlist/        # Unified Library (Anime Watchlist + Manhua status shelves + search)
│   ├── history/          # Unified Watch & Read history with scoped clear-all & relative timestamps
│   ├── downloads/        # Unified Anime + Manhua Downloads hub & DownloadedDetailScreen (anime)
│   └── settings/         # Appearance, Playback, Reader, Downloads, Storage, Desktop Sync, Updater
├── manga/
│   ├── data/
│   │   ├── download/     # MangaDownloadManager, MangaDownloadWorker (WorkManager, Semaphore(4))
│   │   ├── local/        # MangaDatabase (v1), MangaDaos, MangaEntities, MangaPreferencesDataStore, ExperiencePreferences
│   │   ├── repository/   # MangaRepository (progressive All-Sources, deduplication, offline fallback)
│   │   └── sources/      # MangaSource, MangaSourceManager, MangaHttpClient, ElfToon, AsuraScans, FlameComics, ManhuaPlus, Manganato, ManhuaScan (+ unregistered MangaDexSource)
│   ├── domain/models/    # Manga, MangaDetails, MangaChapter, MangaPage, MangaReaderSettings, MangaDownloadItem
│   ├── navigation/       # MangaNavGraph, MangaScreen (legacy standalone manga graph)
│   └── presentation/     # Home, Discover, Search, Details, Reader (auto-scroll), Library, History, Downloads, DownloadedMangaDetailScreen, Settings, Components
├── shared/
│   ├── domain/models/    # MediaChapter, MediaProgress
│   ├── navigation/       # BaseNavGraph, BaseScreen, NavArgCodec (URL-safe Base64), transitions
│   └── ui/               # MediaBottomNavBar, UnifiedHeroCarousel, ContinueMediaCard, MediaPosterCard, RunningSpriteLoader, ShimmerLoader, ErumiPullToRefresh, ErumiTourOverlay
├── navigation/           # ErumiNavGraph (unified active graph), Screen
├── ui/                   # ErumiSplashScreen, ExperienceSelectorScreen (legacy), Theme (Dark Cinema & OLED Black), Type, Components
├── ErumiApplication.kt   # Application setup, AppContainer owner, Coil ImageLoaderFactory
└── MainActivity.kt       # Edge-to-edge, SplashScreen handoff, tour trigger, UpdateDialogHost

app/src/test/java/com/erumi/nativeapp/
├── CoreEnhancementsTest.kt
├── CoreNavigationAndConvertersTest.kt
├── DownloadsConsolidationTest.kt
├── FuzzyMatcherTest.kt
├── MangaSourceAndRefererTest.kt
└── core/updater/UpdaterTest.kt
```

---

## Data Sources

### Anime Catalog & Streaming

| Source | Protocol | Base URL / Endpoint | Role |
|--------|----------|---------------------|------|
| **AllAnime** | GraphQL (`POST`) | `https://api.mkissa.net/api` (`Origin`/`Referer: https://mkissa.to`) | Primary catalog, search, latest, popular, and genre browse |
| **AniList** | GraphQL (`POST`) | `https://graphql.anilist.co` | Metadata enrichment, artwork, franchise relations, aliases, filtered browse, and fallback catalog |
| **HiAnime** | HTML + AJAX JSON + `OtakuCipher` | `https://hianime.at` | Primary episode lists, WebVTT subtitles, and `SUB`/`DUB` streams (Base64 `data-hash` + XOR key `"otaku-embed-v1"`) |
| **AniDB** | HTML Scrape + REST JSON + Embed | `https://anidb.app` | Secondary stream fallback (no subtitles extracted) |
| **AniNeko** | HTML + Embed Scrape | `https://anineko.to` | Tertiary stream fallback (no subtitles extracted) |

#### Episode & Stream Resolution (`EpisodeResolver`)
- **In-memory LRU caches**: Max `100` entries per map (`30 min` TTL for episodes, aliases, and AniList counts; `15 min` TTL for streams), with `invalidateStream(...)` eviction on playback errors.
- **Waterfall order**:
  - Episodes: cache → `HiAnime` direct search (validated with `FuzzyMatcher.isValidTitleMatch` + `55.0` minimum score floor) → caller-provided aliases → AniList validated aliases (with manual ID overrides where needed) → placeholder count fallback.
  - Streams: cache → `HiAnime` fast-path by cached `epId` → `HiAnime` title/alias lookup → `AniDB` → `AniNeko`.
- **Title Matching (`FuzzyMatcher`)**: Uses NFD diacritic normalization, token-based Jaccard similarity (preventing unrelated bigram false positives), season/part/cour & story-arc detection, format mismatch rejection (TV/OVA/Movie/Special), and core-prefix fallback searches validated against the full title.

### Manhua / Manga Sources (Progressive Auto Engine)

When `auto` mode is active (default), `MangaRepository` queries all 6 registered sources concurrently via `channelFlow` (`SOURCE_TIMEOUT_MS = 6_000L`), merges and ranks snapshots progressively as each source finishes, deduplicates titles and chapters, caches prefetched chapters for 2 minutes, and falls back to alternative sources if chapters or pages fail to load.

| Source | Priority | Protocol | Base URL |
|--------|----------|----------|----------|
| **Elf Toon** | 6 | Next.js SSR / HTML | `https://elftoon.net` |
| **Asura Scans** | 5 | HTML Scraper | `https://asurascans.com` |
| **Flame Comics** | 5 | SSR / HTML | `https://flamecomics.xyz` |
| **ManhuaPlus** | 4 | HTML / XHR (Liliana theme) | `https://manhuaplus.org` |
| **Manganato** | 3 | HTML + JSON API (with 403 catalog fallback) | `https://www.manganato.gg` |
| **ManhuaScan** | 2 | HTML Scraper (fallback to ManhuaPlus) | `https://manhuascan.us` |

> **Note:** `MangaDexSource.kt` (`https://api.mangadex.org`) is present in `manga/data/sources/` but is **not registered** in `MangaSourceManager`'s default source list.

### Artwork Resolution (`ImageResolver`)
- 3-tier lookup: In-memory LRU (`500` entries) → Room `image_cache` (`7-day` TTL) → network chain (**AllAnime** → **AniList** → **Jikan v4** `api.jikan.moe` → **Kitsu** `kitsu.io`).
- Single-flight deduplication via `ConcurrentHashMap<String, CompletableDeferred<String?>>`.

---

## Persistence & Storage

### Room Databases

| Database | Name | Version | Schema Export | Entities / Tables |
|----------|------|---------|---------------|-------------------|
| `AppDatabase` | `erumi_native_db` | `3` | `true` | `anime`, `episodes`, `watch_history`, `continue_watching`, `watchlist`, `downloads`, `search_history`, `image_cache` (non-destructive migrations `1→2`, `2→3`) |
| `MangaDatabase` | `erumi_manga_db` | `1` | `false` | `manga`, `manga_chapters`, `manga_library`, `manga_reading_progress`, `manga_history`, `manga_downloads`, `manga_search_history` |

### Preferences DataStores
- `erumi_preferences` (`UserPreferencesDataStore`): quality, auto-next, default audio, subtitle language & size, skip intro toggle & duration, Wi-Fi-only downloads, app theme (`Dark Cinema` / `OLED Black`).
- `erumi_manga_preferences` (`MangaPreferencesDataStore`): active source, reading mode, reading direction, image scale, fullscreen, auto-save, auto-scroll interval (`2–60s`), Wi-Fi-only downloads, download location.
- `erumi_experience_prefs` (`ExperiencePreferences`): tutorial completion flags and legacy experience selector state.
- `erumi_sync_preferences` (`SyncPreferences`): desktop server URL, pairing code, last sync timestamp/summary, pending read chapter URLs.
- `erumi_update_prefs` (`UpdatePreferences`): last check timestamp, dismissed version code, legacy pending APK fields.

### Offline File Locations
- Anime video cache (Media3 `SimpleCache`): `(externalFilesDir ?: filesDir)/erumi_downloads`
- Anime offline subtitles: `(externalFilesDir ?: filesDir)/erumi_subtitles/<sha256_32>/subs.json`
- Manhua offline pages: `filesDir/manga_downloads/<safeMangaId>/<sha256_24>/%03d.<ext>`

---

## Desktop Sync (Optional LAN / Wi-Fi)

Found under **Settings → Desktop Sync (LAN / Wi-Fi)**:
- **Pair via QR Code**: Uses Google Play Services ML Kit Code Scanner (`play-services-code-scanner:16.1.0`, zero camera permission required). Supports JSON payloads (`{"app":"erumi-sync","v":1,"url":"...","code":"..."}`) and `erumi://sync?url=...&code=...` URIs.
- **Manual Setup**: Configure server URL + pairing code, run **Test Connection**, and **Save & Sync**.
- **Endpoints**:
  - `GET {baseUrl}/api/sync/info` — verifies server availability and sync enablement.
  - `POST {baseUrl}/api/sync` with header `X-Erumi-Sync-Code` — exchanges anime/manhua library, history, progress, and read chapters.
- **Conflict Resolution**: Additive / last-write-wins merge for library, history, and progress (mirror domain URL normalization for AsuraScans & Manganato); union-only merge for read chapters with uncached URLs queued in `pending_read_chapters_json` and replayed when chapters load.

---

## Tech Stack

| Category | Library / Tool | Version |
|----------|---------------|---------|
| **Language & Build** | Kotlin / AGP / KAPT | 1.9.22 / 8.3.0 / 1.9.22 |
| **UI** | Jetpack Compose + Material 3 + Extended Icons | BOM 2024.02.00 (Compiler 1.5.10) |
| **Navigation** | Navigation Compose | 2.7.7 |
| **Lifecycle / Core** | Core KTX, Fragment KTX, SplashScreen, Lifecycle Runtime/ViewModel | 1.12.0 / 1.6.2 / 1.0.1 / 2.7.0 |
| **Media** | Media3 (ExoPlayer, HLS, UI, Session, Database, DataSource-OkHttp) | 1.3.0 |
| **Networking** | OkHttp + Logging Interceptor (`SharedHttpPool`) | 4.12.0 |
| **Parsing** | Gson / Jsoup | 2.10.1 / 1.17.2 |
| **Images** | Coil Compose | 2.6.0 |
| **Persistence** | AndroidX Room / DataStore Preferences | 2.6.1 / 1.0.0 |
| **Background Work** | AndroidX WorkManager | 2.9.0 |
| **Async** | Kotlin Coroutines Android | 1.7.3 |
| **QR Scanning** | Google Play Services Code Scanner (ML Kit) | 16.1.0 |
| **Testing** | JUnit 4 / Coroutines Test / Espresso / Compose UI Test | 4.13.2 / 1.7.3 / 3.5.1 |
| **Android SDK** | Min SDK 26 / Target & Compile SDK 34 | Java 17 |

---

## Getting Started

### Prerequisites

- **JDK 17** or higher
- **Android SDK** (API 34 / Android 14)
- **Gradle 8.3+** (wrapper included)

### Clone & Build

```bash
git clone https://github.com/jhudel26/Erumi-Android-App.git
cd Erumi-Android-App

# Build Debug APK (Linux/macOS)
./gradlew assembleDebug

# Build Debug APK (Windows)
gradlew.bat assembleDebug
# Or use helper scripts:
build_apk.bat
build.bat
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK

```bash
./gradlew assembleRelease
```

Release builds enable R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`).

Optional Gradle properties for the updater (can be passed via `-P` or `gradle.properties`):
- `UPDATE_MANIFEST_URL` — overrides the default Cloudflare R2 `update.json` URL.
- `UPDATE_PUBLIC_KEY` — raw Base64-encoded X.509 (`SHA256withECDSA`) public key for manifest signature verification.

### Run Unit Tests

```bash
./gradlew testDebugUnitTest
```

Unit test suite covers:
- `CoreEnhancementsTest` — `DatabaseConverters` status mapping and `DisguiseHeaderDataSource` PNG header stripping & pass-through.
- `CoreNavigationAndConvertersTest` — `NavArgCodec` Base64 roundtrip/unicode/fallback, string-list converter, and `isRouteHidden` boundary matching.
- `DownloadsConsolidationTest` — manga chapter deduplication, cross-source manga/anime download consolidation, and downloaded detail route encoding.
- `FuzzyMatcherTest` — title cleaning, season/part detection, Jaccard similarity, weak-word rejection, search scoring, and `OtakuCipher` deobfuscation.
- `MangaSourceAndRefererTest` — CDN `Referer` mapping, `MangaSourceManager` URL/ID resolution, and `ElfToonSource` paginated chapter parsing beyond chapter 100.
- `UpdaterTest` — manifest validation, HTTPS & host allowlist enforcement, SHA-256 format checks, ECDSA signature verification & tampering rejection, and version comparison.

### Install via ADB

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

---

## Release Automation & Security Notes

- **CI/CD**: `.github/workflows/release-update.yml` triggers on published GitHub releases to build a signed release APK, compute SHA-256 & file size, generate `update.json`, and upload both artifacts to Cloudflare R2.
- **Manifest hardening**: `android:allowBackup="false"`, and WorkManager's auto-merged `RECEIVE_BOOT_COMPLETED` permission is explicitly removed in `AndroidManifest.xml`.
- **Cleartext HTTP for LAN Sync**: `network_security_config.xml` allows cleartext HTTP to support local `http://` Desktop Sync servers while explicitly enforcing HTTPS (`cleartextTrafficPermitted="false"`) for the Cloudflare R2 updater host. Avoid using Desktop Sync over untrusted networks.
- **Updater configuration notes**:
  - `BuildConfig.UPDATE_PUBLIC_KEY` defaults to empty unless supplied at build time (signature checks are skipped when blank).
  - The updater currently opens the release APK URL in the system browser; `ApkDownloader`, `ApkVerifier`, and `ApkInstaller` remain in `core/updater/` from the earlier in-app installer flow.
- **Known code gaps**:
  - `preferredQuality` is configurable in Settings, but `PlayerViewModel` does not yet apply it to ExoPlayer track selection, and Picture-in-Picture / Skip Outro are not implemented.
  - `DesktopSyncManager` stores the pairing code in standard Preferences DataStore and currently performs additive/last-write-wins merges without delete tombstones.

---

## Release History

### Version 2.1.0 (`versionCode 15`)
- Added per-page **Auto-Scroll** in the Manhua/Manga reader with customizable page delay (`5s` default, `2s–60s` adjustable) and screen-awake lock.
- Improved anime & manhua title matching accuracy (`FuzzyMatcher` token Jaccard, season/part rules, core-prefix fallback) to prevent wrong-series playback on long titles.
- Enabled bottom-tab state persistence across navigation and eliminated duplicate chapter/stream scrapes (prefetched chapters cache & `epId` fast path).
- Faster Downloads & Reader performance with reduced disk scans, off-main grouping, `ExposedByteArrayOutputStream` in `DisguiseHeaderDataSource`, and instant subtitle switching.
- *(Current working tree also adds LAN Desktop Sync via QR pairing, `DownloadedMangaDetailScreen`, consolidated downloads tests, and browser-handoff update flow.)*

### Version 2.0.3 (`versionCode 14`)
- Progressive **All-Sources** loading via `channelFlow` in `MangaRepository` and build security fixes.

### Version 2.0.2 (`versionCode 13`)
- Improved APK install error handling, logging, and manual update guide.
- Fixed FlameComics chapter/page loading and improved search accuracy across manga sources.

### Version 2.0.1
- Added automatic update check on app launch.
- Hardened manifest (`allowBackup="false"` and removed `RECEIVE_BOOT_COMPLETED`).
- Enhanced `FuzzyMatcher` numeric and roman numeral season suffix detection.

### Version 2.0.0
- Unified Anime & Manhua UI/UX with **Dark Cinema** and **OLED Black** themes, mixed hero carousel, pull-to-refresh sprite, and Elf Toon fixes.

### Version 1.4.4
- Redesigned floating pill bottom navigation bar, branded update dialog, `FLAG_KEEP_SCREEN_ON` in player, and search spacing fixes.

### Version 1.4.3
- Added 24-frame vsync-locked `RunningSpriteLoader`, centralized `AppContainer` DI, parallel manga page loading/downloads (`Semaphore(4)`), and centralized `MangaHttpClient.refererForImageUrl()`.

### Version 1.4.2 – 1.3.0
- Upgraded to multi-source Auto manga engine, added Elf Toon source, Cloudflare R2 updater, Manganato 403 search fallback, 64 KB `DisguiseHeaderDataSource` buffering, Room non-destructive migrations, and watchlist/history search.

See [RELEASE_NOTES.md](RELEASE_NOTES.md) for earlier release details.

---

## License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for more information.

---

<div align="center">

Developed by [jhudel](https://jhudel.vercel.app/)

[![GitHub Stars](https://img.shields.io/github/stars/jhudel26/Erumi-Android-App?style=social)](https://github.com/jhudel26/Erumi-Android-App/stargazers)
[![GitHub Forks](https://img.shields.io/github/forks/jhudel26/Erumi-Android-App?style=social)](https://github.com/jhudel26/Erumi-Android-App/network/members)
[![GitHub Issues](https://img.shields.io/github/issues/jhudel26/Erumi-Android-App)](https://github.com/jhudel26/Erumi-Android-App/issues)

</div>
