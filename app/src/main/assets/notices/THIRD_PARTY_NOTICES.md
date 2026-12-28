# Third-Party Notices & Licensing (LiquidMusic Android)

## Application Distribution License Notice (GPL-3.0-or-later)

LiquidMusic incorporates NewPipeExtractor (`com.github.teamnewpipe:NewPipeExtractor`),
licensed under the GNU General Public License v3.0 or later (GPL-3.0-or-later).

Because NewPipeExtractor is linked as a runtime dependency in the default build,
the combined LiquidMusic Android binary is distributed under terms compatible with
GPL-3.0-or-later. All Apache-2.0, MIT, BSD, MPL-2.0, and OFL libraries listed below
are compatible with GPL-3.0.

Full license texts for GPL-3.0 and Apache-2.0 apply to their respective components.
Architecture inspiration for the YouTube hybrid client pipeline was taken from
Metrolist (GPL-3.0) without copying source code.

## Runtime Libraries

- LiquidDroid & Glasmio (`dev.liquiddroid:compose` 0.4.0, `io.github.neoruaa.glasmio:*` 0.1.7) - Apache-2.0 (plus bundled MIT / BSD-3-Clause / OFL notices)
- AndroidX Compose, Activity, Core, Room (2.8.5), DataStore (1.2.1), Media3 (1.11.2), MediaRouter (1.9.1) - Apache-2.0
- Kotlinx Coroutines (1.10.2) & Kotlinx Serialization JSON (1.9.0) - Apache-2.0
- OkHttp (5.1.0) - Apache-2.0
- NewPipeExtractor (v0.27.1) - GPL-3.0-or-later
- Mozilla Rhino (NewPipeExtractor transitive dependency) - MPL-2.0
- jsoup (NewPipeExtractor transitive dependency) - MIT
