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
- Heroicons v2.2.0 (https://heroicons.com / https://github.com/tailwindlabs/heroicons) - MIT

## Heroicons License (MIT)

Copyright (c) Tailwind Labs, Inc.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
