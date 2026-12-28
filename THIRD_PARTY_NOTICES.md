# Third-Party Notices & Licensing (LiquidMusic Android)

## Application Distribution License Notice (GPL-3.0-or-later)

LiquidMusic incorporates **NewPipeExtractor** (`com.github.teamnewpipe:NewPipeExtractor`), which is licensed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**.

Because NewPipeExtractor is linked as a runtime dependency in the default build, the combined LiquidMusic Android binary is distributed under terms compatible with **GPL-3.0-or-later** (source code availability and license/notice preservation apply). All Apache-2.0, MIT, BSD, and OFL libraries listed below are one-way compatible with GPL-3.0.

- **Architecture Reference Note**: The YouTube extraction pipeline (InnerTube client rotation + `ResolvingDataSource` / cache architecture) is clean-room designed taking architectural inspiration from [Metrolist](https://github.com/mostafaalagamy/Metrolist) (GPL-3.0). No source code from Metrolist has been copied.
- **Swappable Isolation**: NewPipeExtractor usage is isolated behind the `YouTubeStreamResolver` and `YouTubeSearchProvider` interfaces (`com.amiami.liquidmusic.data.remote.youtube.newpipe.NewPipeYouTubeResolver`).

---

## Added Dependencies (Phase 0, Phase 1 & Phase 2)

| Library / Artifact | Version | License | Role |
| --- | --- | --- | --- |
| `dev.liquiddroid:compose` & `io.github.neoruaa.glasmio:*` (`vendor/liquiddroid/`) | `0.4.0` / `0.1.7` | Apache-2.0 (+ bundled MIT / BSD-3-Clause / OFL notices in `vendor/liquiddroid/`) | Liquid Glass Jetpack Compose UI components |
| `androidx.compose:*` (BOM `2026.09.00`), `activity-compose`, `core-ktx` | `2026.09.00` / `1.13.0` / `1.16.0` | Apache-2.0 | Jetpack Compose UI & AndroidX core |
| `androidx.room:room-{runtime,ktx,compiler,testing}` | `2.8.5` | Apache-2.0 | Local SQLite persistence & DAOs |
| `androidx.datastore:datastore-preferences` | `1.2.1` | Apache-2.0 | Preferences, EQ/Glass settings, resume & API key storage |
| `androidx.media3:media3-{exoplayer,session,datasource-okhttp,database,common}` | `1.11.2` | Apache-2.0 | Native audio engine, MediaSessionService, SimpleCache & ResolvingDataSource |
| `androidx.mediarouter:mediarouter` | `1.9.1` | Apache-2.0 | System Output Switcher dialog integration |
| `org.jetbrains.kotlinx:kotlinx-coroutines-{android,test}` | `1.10.2` | Apache-2.0 | Structured concurrency & Flow |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.9.0` | Apache-2.0 | JSON parsing & Web-compatible backup serialization |
| `com.squareup.okhttp3:okhttp` / `mockwebserver` | `5.1.0` | Apache-2.0 | HTTP client & unit test mock server |
| `com.github.teamnewpipe:NewPipeExtractor` | `v0.27.1` | **GPL-3.0-or-later** | YouTube signature/n-param deciphering fallback extractor |
| Transitive JS engine of NewPipeExtractor (`org.mozilla:rhino` / `rhino-engine`) | transitive | MPL-2.0 | JavaScript execution for YouTube player deciphering |
| Transitive HTML parser of NewPipeExtractor (`org.jsoup:jsoup`) | transitive | MIT | HTML parsing inside NewPipeExtractor |
| `junit:junit` (test only) | `4.13.2` | EPL-1.0 | JVM unit testing |
| `androidx.sqlite:sqlite-bundled-jvm` (test only) | `2.7.1` | Apache-2.0 | Cross-platform bundled SQLite driver for JVM Room DAO tests |

---

## Bundled LiquidDroid / Glasmio Notices

Refer to the preserved license files under `vendor/liquiddroid/`:
- `vendor/liquiddroid/LICENSE` (Apache-2.0)
- `vendor/liquiddroid/compose-source/LICENSE` (Apache-2.0)
- `vendor/liquiddroid/compose-source/THIRD_PARTY_NOTICES.md`
- `vendor/liquiddroid/licenses/bytemuck-MIT.txt`
- `vendor/liquiddroid/licenses/IBMPlexMono-LICENSE.txt` (OFL-1.1)
- `vendor/liquiddroid/licenses/Inter-LICENSE.txt` (OFL-1.1)
- `vendor/liquiddroid/licenses/libc-MIT.txt`
- `vendor/liquiddroid/licenses/raw-window-handle-MIT.txt`
- `vendor/liquiddroid/licenses/Rune-MIT.txt`
- `vendor/liquiddroid/licenses/rune-svg-BSD-3-CLAUSE.txt`
