# LiquidMusic Jetpack Compose + LiquidDroid 全面移行計画（MIGRATION_PLAN）

> **目的**: Web 版（`iPad-Musicapp-main` 切り出し）の `LiquidMusic` を、WebView / Capacitor ラップ構成から **Jetpack Compose + LiquidDroid によるネイティブ Android アプリ** へ全面移行するための設計・要件・フェーズ分割計画。
>
> **対象リポジトリ**: `xiaomi-ops710/LiquidMusic`（ローカル: `C:\Users\伊藤　雄大\Downloads\Anti\LiquidMusic`）  
> **参照ライブラリ**: `LiquidDroid` v0.4.0（ローカル: `C:\Users\伊藤　雄大\Downloads\Anti\LiquidDroid` / ローカル Maven バンドル `vendor/liquiddroid/`）  
> **確定識別子**: `applicationId = "com.amiami.liquidmusic"`（v2.2.0 とは別アプリとして新規作成）

---

## 1. 現状調査サマリー

### 1.1 LiquidMusic フォルダ全構成

現在の `LiquidMusic` リポジトリには `android/` フォルダはまだ存在せず、Web PWA 本体と Capacitor 導入前の `package.json`・旧ルールファイルのみが配置されている。

| パス | サイズ | 役割・内容 | 移行後の扱い |
| --- | ---: | --- | --- |
| `legacy-web/index.html` | 23.7 KB | テーマフラッシュ防止スクリプト、SF Symbols 準拠のカスタム SVG `<symbol>` 58種、アプリ DOM 骨格（`#sidebar`, `#topbar`, `#main`, `#mini`, `#ptab`, `#np`, `#menu`, `#modal`, `#toast`, `#drop`, `<audio id="au">`） | **`legacy-web/` へ退避済み**（仕様参照用・SVG パスは Compose `ImageVector` 化） |
| `legacy-web/style.css` | 72.3 KB | 全11セクションのトークン・Liquid Glass CSS・サイドバー・タブバー・ミニプレイヤー・スマホ縮小モーフ・Now Playing・歌詞・コンテキストメニュー・アカウントシート・2ペイン設定画面 | **`legacy-web/` へ退避済み**（Compose テーマ・レイアウト・アニメーション仕様の参照元） |
| `legacy-web/app.js` | 171.4 KB | 2,026行の単一 ES Module。状態管理・IndexedDB・7種の音楽ソース連携・ID3解析・プレイヤー・YouTube IFrame 制御・全21ルート画面描画・LRCLIB 同期歌詞・クロスフェード・スリープタイマー・設定・バックアップ・スワイプ/長押し操作 | **`legacy-web/` へ退避済み**（Kotlin Domain / Data / Playback / UI へ全面移植） |
| `legacy-web/lib/liquid-glass.js` | 25.5 KB | ランタイム変位マップ PNG 生成＋SVG `feDisplacementMap` 屈折＋スプリング物理（Web 向け実装） | **`legacy-web/` へ退避・廃止**（LiquidDroid の AGSL / GPU 屈折へ置換） |
| `legacy-web/lib/components.js` | 56.6 KB | 11種の Web Components（`<lg-switch>`, `<lg-slider>`, `<lg-segmented>`, `<lg-button>`, `<lg-panel>`, `<lg-navbar>`, `<lg-menubar>`, `<lg-menu>`, `<lg-toast>`, `<lg-dock>`, `<lg-lens>`） | **`legacy-web/` へ退避・廃止**（LiquidDroid Compose コンポーネントへ置換） |
| `legacy-web/icons/` | 3ファイル | `apple-touch-icon.png`, `icon-192.png`, `icon-512.png` | **`legacy-web/` へ退避済み**（Adaptive Icon 素材元） |
| `legacy-web/img/apple-park.jpg` | 106.6 KB | 設定画面「Liquid Glass」プレビュー背景画像 | **`legacy-web/` へ退避済み**（公開配布時の権利確認のためオリジナル背景画像へ差し替え推奨） |
| `legacy-web/manifest.webmanifest` / `sw.js` | 0.6 / 1.5 KB | PWA マニフェストおよび Service Worker（`music-pwa-v53`） | **`legacy-web/` へ退避済み**（ネイティブ化後は不要） |
| `legacy-web/package.json` / `package-lock.json` | 0.2 / 43.2 KB | `@capacitor/core`, `@capacitor/android`, `@capacitor/cli` (`^9.1.0`) | **`legacy-web/` へ退避済み**（Capacitor は不採用） |
| `.agent/rules/android-apk.md` | 改定済み | Compose + LiquidDroid 全面移行向けの開発・ビルド・ライセンス厳守ルール | **Phase 0 で改定完了** |

#### `app.js` の全画面（21ルート）＋オーバーレイ一覧

- **トップレベル（5画面）**: `home`（ホーム）, `new`（新着）, `radio`（ラジオ）, `library`（ライブラリ）, `search`（検索）
- **ライブラリ配下（9画面）**: `recent`（最近追加した項目）, `history`（最近再生した項目）, `top`（よく再生した項目 / Replay）, `artists`（アーティスト）, `albums`（アルバム）, `songs`（曲）, `uploads`（ダウンロード済み/端末内）, `playlists`（すべてのプレイリスト）, `fav`（お気に入りの曲）
- **詳細画面（7画面）**: `pl:<id>`（プレイリスト詳細）, `folder:<id>`（フォルダ詳細）, `ialbum:<cid>`（iTunes アルバム）, `iartist:<name>`（アーティスト詳細＋似ているアーティスト）, `iaitem:<id>`（Internet Archive アルバム）, `lalbum:<artist|album>`（ローカルアルバム）, `lartist:<artist>`（ローカルアーティスト）
- **常駐 UI / オーバーレイ（8種）**:
  1. フローティングサイドバー（`#sidebar`, タブレット/幅広画面）& 上部タブバー（`#topbar`）切替
  2. スマホ下部タブバー（`#ptab`＋検索独立丸ボタン＋スクロール時最小化モーフ）
  3. ミニプレイヤー（`#mini`＋左右スワイプ曲送り＋上スワイプ展開）
  4. Now Playing フルスクリーン（`#np`: アートワーク / 同期歌詞 / 再生待ちキュー、タブレット横画面2カラム対応、下スワイプ閉じる）
  5. コンテキストメニュー（`#menu`: `playerMenu`, `trackMenu`, `plMenu`, サブメニュー展開、お気に入り・共有の上部アクション行）
  6. アカウントシート（`#acct`）
  7. 設定画面（`#settings`: 検索バー＋10セクション — `profile`, `playback`, `sources`, `appearance`, `glass`, `display`, `access`, `library`, `log`, `about`）
  8. 入力ダイアログ（`ask()`）・曲情報ダイアログ（`songInfo()`）・トースト（`#toast`）・YouTube 埋め込みフォールバック窓（`#ytp` ※ネイティブ化で廃止）

---

### 1.2 隣接 LiquidDroid リポジトリ調査結果

対象: `C:\Users\伊藤　雄大\Downloads\Anti\LiquidDroid`（v0.4.0）

#### リポジトリ構成・`settings.gradle.kts`・`.gitmodules`

- **モジュール構成**:
  - `:compose`（`library/compose`）: 公開 Jetpack Compose コンポーネント群（`dev.liquiddroid.compose.*` および Material 3 互換アダプター `dev.liquiddroid.compose.material3.*`）。`api(project(":liquid"))` と `glasmio-scaffold` / `glasmio-preference` を公開。
  - `:liquid`（`library/liquid`）: Rust/Rune ネイティブシーン API（`LiquidDroid(scene)` / `LiquidView`）。1プロセスにつき1アクティブサーフェス制約あり。
  - `:portable`（`library/portable`）: ネイティブ ABI 不要の軽量 Compose 背景ブラー/屈折モジュール（`minSdk = 26`、`RuneBackdrop`）。
  - `:gallery` / `:preview`: サンプルギャラリーアプリ。
- **サブモジュール（`.gitmodules`）**:
  - `dependencies/compose` → `https://github.com/NEORUAA/Glasmio.git`（ピン留めコミット `53cd0dd45f6cd39244bfd060a06a675632c2bcb1`、`VERSION_NAME=0.1.7`）。
  - `settings.gradle.kts` が `includeBuild("dependencies/compose")` で `io.github.neoruaa.glasmio:glasmio-{core,icons,glass,ui,preference,scaffold}` 全6モジュールをソース置換している（Maven 公開済みバイナリと同バージョン文字列でも実装が異なるため）。
  - ソースビルド時は `./scripts/liquiddroid` 経由で `-I scripts/optics.gradle -I scripts/optics/colors.gradle` を適用し、`DrawBackdropModifier.kt` への非同期輝度リードバックネイティブ化（`libliquiddroid_optics.so`）や `GlassBottomBar` / `IosColorPicker` / `GlasmioPickerView` 等のパッチを当てている。

#### `AGENTS.md` および `.agents/skills/liquiddroid-port/SKILL.md` の要点

- `scripts/adopt.py` は「既存の SwiftUI アプリ + 既存の Compose アプリ」の差分比較・Material 3 呼び出し自動置換（`Button` / `IconButton` / `Switch` / `Slider` / `Scaffold` / `TopAppBar` / `NavigationBar` / `ModalBottomSheet` / `AlertDialog` / `DropdownMenu` / `TextField` / `SnackbarHost` 等）を行うツール。
- **LiquidMusic での適用方針**: LiquidMusic は Web PWA からの新規 Compose 構築であり既存 Kotlin UI が存在しないため、`adopt.py --ios` は使わず、**ガイドラインと設計原則を直接適用**する。
  1. `LiquidDroidApp` はテーマ直下に1つだけ配置する（`preserveMaterialTheme = true` でアプリ独自のアクセントカラー等を維持）。
  2. スクロール一覧やジャケット画像など「透けて動く背景」には `LiquidGlassHost(backdrop = { ... })` / `LiquidScaffold` / `LiquidWallpaperHost` を使い、前景コントロールは絶対に `backdrop` スロット内へ入れない（再帰サンプリング防止）。
  3. 独自のコンポジタを持つ `SurfaceView` / 動画ビュー / WebView は `LiquidGlassHost` からサンプリングできない（音声専用 ExoPlayer を使うため問題なし）。
  4. コントロール自体のハプティクスを尊重し、コールバック内で二重振動させない。`GlassSettings(haptics = ...)` と `reducedTransparency` を必ず尊重する。
  5. コンパイル成功だけでは視覚・操作パリティの証明にならないため、Light/Dark・大文字・RTL・透明度低減・モーション低減・TalkBack・画面回転・プロセス再生成を実機検証する。
  6. **Rune (`:liquid`) サーフェスは採用しない**: Compose パス（`dev.liquiddroid.compose.*` + `io.github.neoruaa.glasmio.*`）に統一する（Rune は単一ネイティブウィンドウのため、Coil 画像・同期歌詞・縦型 EQ 等のカスタム Compose UI と混在しにくく、プロセス1面制限があるため）。

#### ビルド要件（JDK 21 / SDK 37.1 / Gradle / Rust / NDK）

導入形態によって必要ツールチェーンが大きく異なる。

| 項目 | パターン A（推奨）: `vendor/liquiddroid/` ローカル Maven バンドル利用 | パターン B: `LiquidDroid` をソースから再ビルド・再エクスポート |
| --- | --- | --- |
| **入手方法** | `LiquidDroid-Compose-arm64.zip`（v0.4.0）を展開し `vendor/liquiddroid/` を配置、または隣接リポジトリで `python3 scripts/export-compose.py` を1回実行して生成 | 隣接 `LiquidDroid` で `./scripts/liquiddroid` / `export-compose.py` を実行 |
| **JDK** | **JDK 21**（`JavaVersion.VERSION_21`） | **JDK 21** |
| **Android SDK** | **Compile SDK 37.1**（`compileSdk { version = release(37) { minorApiLevel = 1 } }`）、`targetSdk = 37`、Build Tools `37.0.0` | 左に同じ |
| **Gradle / AGP / Kotlin** | Gradle `9.6.0` / AGP `9.4.1`（built-in Kotlin）/ Kotlin Compose Plugin `2.4.21` / Compose BOM `2026.09.00` | 左に同じ |
| **Rust / NDK / CMake** | **LiquidMusic 側のビルド・CI では不要**（8つの release AAR と 3つの `.so` が `vendor/liquiddroid/maven/` に同梱済み） | **必須**: Rust `1.99.1`（`aarch64-linux-android`）、NDK `27.1.12297006`、CMake `3.22.1`、Python 3.9+、Bash（Windows では WSL / Git Bash または Linux CI が必要） |
| **対応 ABI** | **`arm64-v8a` のみ**（`libliquiddroid_glass.so`, `libliquiddroid_optics.so`, `libglasmio_liquid_menu_sdf.so`、16 KB ページアライメント済み） | 左に同じ（x86_64 / armeabi-v7a エミュレータ非対応に注意） |

> [!IMPORTANT]
> **Windows 開発環境・CI への影響**: パターン A（`vendor/liquiddroid/` 同梱または CI での検証済みバンドル取得）を採用すれば、LiquidMusic の日常開発や GitHub Actions ビルドに Rust・NDK・Bash スクリプトは不要になり、純粋な Gradle（JDK 21 + SDK 37.1）のみで高速にビルドできる。

#### Notices・ライセンス・特にアイコンの出処（重要監査項目）

`LiquidDroid/LICENSE`、`LiquidDroid/docs/licenses/`、`dependencies/compose/THIRD_PARTY_NOTICES.md`、`glasmio-icons/build.gradle.kts`、`SfSymbol.kt`、`GlasmioIcons.kt` を精査した結果、以下の重要な事実が判明した。

1. **コードライセンス**:
   - `LiquidDroid` 本体・`Glasmio`（MeiloX 由来）および依存ライブラリ群（AndroidLiquidGlass, Backdrop, Capsule, Shapes, SFCompose レンダラ本体, AndroidX, Reorderable, Miuix）は **Apache-2.0**。
   - `LiquidDroid/docs/licenses/` に同梱される7件の Notice（`bytemuck-MIT.txt`, `IBMPlexMono-LICENSE.txt`, `Inter-LICENSE.txt`, `libc-MIT.txt`, `raw-window-handle-MIT.txt`, `Rune-MIT.txt`, `rune-svg-BSD-3-CLAUSE.txt`）および `META-INF/glasmio/.../{LICENSE,THIRD_PARTY_NOTICES.md,licenses/Apache-2.0.txt}` は配布時に保持義務がある。
2. **⚠️ アイコン・画像アセットの出処と再配布リスク（最重要）**:
   - **`glasmio-icons` の SFCompose 静的シンボルデータ**: `io.github.nevodev:sfcompose-catalog:0.1.2` からビルド時に生成・同梱されるシンボル形状・メタデータは **Apple の CoreGlyphs 由来** であり、Apache-2.0 の対象外（Apple の利用規約が適用される）。
   - **`glasmio-icons` のリスニングモード PNG 4種**: `glasmio_adaptive_audio.png`, `glasmio_listening_off.png`, `glasmio_listening_transparency.png`, `glasmio_listening_anc.png` は **iOS 27.0 Simulator (`CoreGlyphsPrivate.bundle` / `HeadphoneConfigs.framework`) から抽出された Apple 著作物**（Apache-2.0 対象外）。
   - **`glasmio-ui` の Tapback WebP 6種**: `glasmio_tapback_*.webp` は **iOS 27.0 Simulator (`ChatKit.framework`) 由来**（Apache-2.0 対象外）。
   - **Apple SF Pro フォントおよび Figma iOS 27 壁紙**: ライブラリ AAR には**含まれない**（Sample/Demo 専用）。
   - **LiquidMusic 既存 Web 資産側の注意点**: `img/apple-park.jpg` やラジオカード表記（`Apple Music 1` 等）も公開リポジトリ配布（`xiaomi-ops710/LiquidMusic`）ではブランド・著作権配慮のためオリジナル画像・表記へ整理するのが望ましい。
3. **LiquidMusic での技術的対策（二重のガード）**:
   - **実行時アイコン解決**: `SfIconContent`（`SfSymbol.kt`）は `LocalGlasmioSymbolTypeface` が `null` の場合、`rememberSfComposeGlyph`（CoreGlyphs）より**先に**カスタム `LocalGlasmioIconResolver` を評価する実装になっている。したがって、アプリルートで `GlasmioIconProvider(resolver = LiquidMusicIconResolver)` を設定し、`index.html` の自社定義 58 SVG パス（＋不足分は Apache-2.0 の `material-icons-extended`）から生成した Compose `ImageVector` を返すことで、**`LiquidDock` や `LiquidMenu` を含め実行時に CoreGlyphs を一切参照しない構成**にできる。また、自前画面のアイコンは極力 `GlassSymbol.Vector(...)` を直接使用する。
   - **APK 再配布時のアセット監査**: 公開 Releases で配布する APK に上記 Apple 由来バイナリ（`assets/sfcompose*`, `glasmio_listening_*.png`, `glasmio_adaptive_audio.png`, `glasmio_tapback_*.webp`）を残さないよう、Phase 0 / Phase 8 で「AGP `packaging.resources.excludes` / リソースオーバーライド（空ダミーまたはカスタムエクスポート時の除外）」の可否を検証・実施し、あわせて必要な Apache-2.0 / MIT / BSD / OFL ライセンス表記をアプリ内「情報 → ライセンス」と APK 内に保持する。

#### Android バージョン別の制約・挙動差

| Android バージョン | API Level | LiquidDroid (`liquiddroid.compose`) の挙動・制約 | LiquidMusic での対応方針 |
| --- | --- | --- | --- |
| **Android 15+** | **35〜37** | **推奨環境**。AGSL ライブ屈折・適応色・HDR ハイライト（`configureGlassDynamicRange`）・高速フレーム配信に対応。なお API 35 では `Activity.recreate()` 後の Edge-to-Edge インセット復元バグに対する回避策が必要（`GalleryActivity.kt` 参照）。 | プライマリ検証ターゲット。全エフェクト標準有効。 |
| **Android 13〜14** | **33〜34** | AGSL `RuntimeShader` による屈折・拡散・`VibrationAttributes.USAGE_TOUCH`・`MediaRouter2` OutputSwitcher に対応。`POST_NOTIFICATIONS` 実行時権限が必要。 | フル機能サポート（端末性能に応じて屈折 ON/OFF・拡散度調整可能）。 |
| **Android 12 / 12L** | **31〜32** | **実験的サポート（機能縮退）**。`RuntimeShader` 非対応のため Compose 側は **ブラーフォールバック**（エッジ屈折なし）。ハプティクスは旧 `AudioAttributes` API 経由。エミュレータで描画バッファ異常や背景更新時のキャッシュ残りの報告あり。 | `minSdk = 31` として動作は許可するが、API 31–32 では屈折トグルを非表示（`Catalog.kt` と同様 `SDK_INT >= 33` ガード）にし、ブラー／不透明フォールバックを既定にする。実機確認を必須化。 |
| **Android 8〜11** | **26〜30** | `liquiddroid.compose` は **非対応**（`minSdk = 31` 固定）。`:portable` モジュールのみ API 26+ 対応だが UI コンポーネント群を含まず不透明フォールバックのみ。 | 本計画では **`minSdk = 31`（Android 12+）** に割り切る（旧 OS サポートが必要な場合のみ別検討）。 |

---

## 2. アーキテクチャ全体像

```mermaid
flowchart TD
    UI["Jetpack Compose + LiquidDroid UI層"]
    VM["ViewModels & UiState (StateFlow)"]
    DOM["Domain層 (Queue / Search / Lyrics / Backup / Update)"]
    DATA["Data層 (Room DB + DataStore + Ktor/OkHttp Repositories)"]
    AUDIO["Native Audio層 (Media3 MediaSessionService + ExoPlayer)"]
    FX["AudioFX層 (Equalizer + LoudnessEnhancer + OutputSwitcher)"]
    SYS["Android OS連携 (Haptics / Shortcuts / FileProvider / Glance Widget)"]

    UI --> VM
    VM --> DOM
    DOM --> DATA
    VM --> AUDIO
    AUDIO --> FX
    UI --> SYS
    AUDIO --> SYS
```

---

## 3. JS 側から Kotlin へ移植が必要な処理一覧

`app.js` のすべてのビジネスロジックを責務ごとに Kotlin モジュール／パッケージへ分解して移植する。

| 領域 | 既存 JS 実装（`app.js`） | Kotlin 移植設計・採用技術 | 移植時の重要ポイント |
| --- | --- | --- | --- |
| **YouTube 検索・音声取得** | `ytApiSearch`（Data API v3）、`ytInstances`（Piped/Invidious 動的取得＋固定フォールバック）、`ytSearch`、`ytStream`（`proxyUrl` 置換）、`YTB`（IFrame Player＋広告検知） | **YouTube IFrame は廃止**。**Metrolist を参考にした Kotlin ネイティブ構成**を採用し、`YouTubeRepository` にて **(1) 独自 InnerTube クライアント（YouTube Music / Android・Web・TV クライアント種別ローテーション）→ (2) NewPipeExtractor（署名復号・n-param 解決含むフォールバック）→ (3) Piped / Invidious 公開インスタンス競合（`select` / 並列レース）→ (4) YouTube Data API v3（ユーザー任意キー設定時の検索優先）** のハイブリッド・フォールバックを実装。<br>再生時は **Media3 `ExoPlayer` + `SimpleCache`（`CacheDataSource.Factory`）+ `ResolvingDataSource`** で再生直前にストリーム URL を解決・検証し、期限切れ・403・クライアント制限時に次クライアントへ自動フォールバック。 | **⚠️ ライセンス注意（GPL-3.0）**:<br>• **Metrolist** は **GPL-3.0** ライセンス。Metrolist のソースコード自体はコピーせず、クリーンルームでアーキテクチャ設計（InnerTube クライアント切替・`ResolvingDataSource` + `SimpleCache` 連携パターン）のみ参考にする。<br>• **NewPipeExtractor** も **GPL-3.0**（一部 LGPL）であり、Gradle 依存として組み込むとコピーレフトにより **LiquidMusic 配布バイナリ全体が GPL-3.0 互換（ソース公開義務・ライセンス表示義務あり）** となる。Apache-2.0（LiquidDroid / AndroidX / Media3）は GPL-3.0 と互換（片方向結合可）であるため法的結合は可能だが、リポジトリの `LICENSE` およびアプリ内「情報 → ライセンス」に GPL-3.0 準拠を明記する。もし将来的に非 GPL で配布したい場合は NewPipeExtractor を抜いて独自 InnerTube + Piped/Invidious のみに差し替えられるよう `YouTubeStreamResolver` インターフェースで疎結合にしておく。 |
| **ホーム YouTube 棚キャッシュ** | `ytShelves` / `ytCached`（30分 TTL、7棚：`topTracks` ベースおすすめ×2、人気邦楽、新曲、アニソン、ボカロ、作業用チル） | `HomeFeedRepository`（Room キャッシュテーブル＋TTL 30分、並列遅延リクエスト制御とロケール `ja`/`en` 分岐） | `topTracks` 上位アーティストからパーソナライズ棚を動的生成。オフライン時はキャッシュまたはローカル中心表示にフォールバック。 |
| **Audius / iTunes / IA / Wikimedia / Jamendo / URL** | `auFetch`, `auSearch`, `auTrending`, `itunes`（+JSONP）, `itSongs`, `itAlbums`, `iaSearch`, `iaItem`, `wcSearch`, `jamSearch`, `addUrlFlow` | Ktor Client（または OkHttp + Kotlinx Serialization）による型安全な各 `MusicSourceClient`。Web 版の JSONP フォールバックは不要（直接 HTTPS 取得）。 | Internet Archive の mp3/m4a フィルタ＆自然順ソート＆重複排除、Wikimedia Commons の HTML タグ除去＆再生可能 MIME 優先ソート、iTunes の国・言語パラメータ（`jp`/`us`）を忠実に再現。 |
| **検索・履歴・カテゴリ・ステーション** | `doSearch`（350ms デバウンス）, `shist`（最大8件）, `CATS`（18ジャンル）, `station()`（`__mix` パーソナル生成・Audius 優先→5曲未満なら iTunes 補完＋シャッフル）, `RSTA`/`RLIVE` | `SearchViewModel`（`Flow.debounce(350)` + `flatMapLatest` で古いリクエストを自動キャンセル）。`RadioRepository` でステーション生成。 | Web 版の `S.tok` 世代管理は Coroutines の構造化並行性（自動キャンセル）でバグなく置き換え可能。 |
| **同期歌詞 (LRCLIB) & タイミング補正** | `lyCands`（YouTube タイトルから `【公式MV】` 等除去・最大6候補）, `fetchLyrics`（`/api/get`, `/api/search`, 長さ誤差 `max(6s, 3%)`）, `parseLrc`, 間奏ドット `♪`, `lyoff`（±0.2/0.5/1.0s） | `LyricsRepository` + `LrcParser`（純粋 Kotlin、単体テスト容易）。曲 ID ごとのオフセットは Room `lyric_offsets` テーブルへ保存。 | イントロ >6秒時の先頭ドット挿入、最終行タイムスタンプが曲長 +10s 超なら同期無効化（プレーン歌詞フォールバック）、手動スクロール後 3.5 秒間オートスクロール停止を忠実に維持。 |
| **端末内ファイル読込 & ID3・メタデータ解析** | `<input type="file">`, `readTags()`（ID3v2.3/2.4 `TIT2`/`TPE1`/`TALB`/`APIC`）, `probeDuration()`, IndexedDB Blob 保存 | SAF（`ActivityResultContracts.OpenMultipleDocuments` / `OpenDocumentTree` で永続 URI 権限取得）＋ `MediaMetadataRetriever`（mp3/m4a/aac/flac/wav/ogg/opus のタグ・ジャケット・長さを抽出）。ジャケット画像は内部キャッシュへ保存。 | 巨大音声ファイルを DB に Blob 保存せず、Content URI またはアプリ専用領域コピーで管理し OOM・DB 肥大化を防止。 |
| **オフライン保存** | `saveOffline()`（`fetch`→Blob 化して IndexedDB 保存・アートワークも保存）、`Remove Download` | Media3 `DownloadManager`（または WorkManager + OkHttp ストリーミング保存）でアプリ内部 `filesDir/offline/` へ保存し Room `downloads` と同期。 | YouTube 以外の直リンク音源に加え、ダウンロード進捗・中断再開・削除（メタデータのみ残してライブラリ維持）をネイティブ管理。 |
| **キュー・統計・プレイリスト・フォルダ・ピン** | `P`（`q`, `i`, `shuffle`, `repeat`, `auto`, `xf`, `hist`）, `recent`（最大60件）, `cnt`（再生回数）, `dis`（おすすめ減らす）, `playlists`（フォルダ階層 `folder`/`parent`）, `favs`, `pins` | **Room Database**（`tracks`, `playlists`, `playlist_items`, `favorites`, `play_history`, `play_counts`, `pins`, `search_history`, `disliked_tracks`）＋ `PlaybackQueueController`。 | プレイリスト削除時の子アイテム親解除・ピン自動解除・お気に入り連動（お気に入り追加時に自動でライブラリ追加）など `app.js` の整合性ルールをトランザクションで保証。 |
| **設定保存・バックアップ・診断ログ** | `LS`（`set`, `mode`, `src`, `col`, `resume`, `ytkey`, `jamendo`, `rf` 等）, `cleanBackup()` JSON エクスポート/インポート, `DLOG`（最大300件） | **Jetpack DataStore**（設定・外観・Liquid Glass・EQ・再生レジューム状態・API キー）＋ `BackupManager`（SAF で `music-backup.json` 書き出し/読み込み、`cleanBackup` と同一スキーマ互換＋バリデーション）＋ `DiagnosticsLogger`（リングバッファ300件＋クリップボードコピー）。 | **Web 版で書き出した `music-backup.json` をそのまま読み込める互換性**を維持する。API キー（YouTube / Jamendo）はバックアップ出力から除外し端末ローカルにのみ保持。 |

---

## 4. Android ネイティブ側で実装・引き継ぎしたい機能

| 機能 | 実装方式・使用 API | 設計詳細・注意点 |
| --- | --- | --- |
| **Media3 再生基盤 & キャッシュ** | `androidx.media3:media3-exoplayer`, `media3-session`, `media3-datasource-okhttp`, `media3-database` | Metrolist 構成を参考に `PlaybackService : MediaSessionService()` で再生・キャッシュ・キュー管理を UI から完全分離。`SimpleCache`（LRU 上限設定可能、例: 256MB〜2GB）＋ `CacheDataSource.Factory` ＋ `ResolvingDataSource.Factory` を直列接続し、再生済みチャンクの即時キャッシュ再生・シーク高速化・YouTube 期限付き URL の自動再解決を実現。`AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_MUSIC)` + `handleAudioFocus = true` + `setHandleAudioBecomingNoisy(true)`。再生速度は `PlaybackParameters(speed, 1.0f)`（ピッチ維持）。 |
| **ギャップレス再生 & クロスフェード** | ExoPlayer 単一プレイリスト（`setMediaItems` / `addMediaItems` / `moveMediaItem`）＋ `ResolvingDataSource` | MP3/M4A/FLAC/OGG のプリギャップ/エンコーダディレイを ExoPlayer がネイティブ処理し、**真のギャップレス再生**を実現。YouTube 等の動的 URL は `ResolvingDataSource` で次曲遷移前にバックグラウンド解決して無音ギャップを最小化。<br>クロスフェード ON 時は音量エンベロープ（または次曲オーバーラップ用デュアルプレイヤー/カスタム `AudioProcessor`）を適用し、**「ギャップレス（クロスフェード OFF）とクロスフェード ON の排他」** を設定で明確化。 |
| **バックグラウンド再生** | `ForegroundService`（`foregroundServiceType="mediaPlayback"`） | Manifest に `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `POST_NOTIFICATIONS`（API 33+）を宣言。ロック画面・通知シェード・Bluetooth AVRCP 操作に対応。再生位置とキューは定期＋一時停止時に DataStore へ自動保存（`resume` 設定連動）。スリープタイマーは Service 側コルーチンで管理し、画面オフ中も確実にフェードアウト停止／曲終了時停止を実行。 |
| **EQ & LoudnessEnhancer** | `android.media.audiofx.Equalizer` + `android.media.audiofx.LoudnessEnhancer` | `ExoPlayer.audioSessionId` にアタッチし、`Player.Listener.onAudioSessionIdChanged` で安全に再生成・旧インスタンス `release()` を実行。<br>• **EQ**: 端末対応バンド数（通常5バンド）と周波数ラベルを動的取得、プリセット（Flat / Rock / Pop / Jazz / Classical / Bass Boost / Custom）＋バンド別 dB 調整＋**バイパス切替（`enabled = false` で完全スルー）**。<br>• **LoudnessEnhancer**: ターゲットゲイン（例: `0 〜 +1000 mB`、クリッピング防止上限あり）＋ON/OFF トグル。設定値は DataStore に永続化し、Service 起動時に自動復元。 |
| **OutputSwitcher** | `androidx.mediarouter:mediarouter`（`SystemOutputSwitcherDialogController.showDialog(context)`）＋ `AudioManager` / `AudioDeviceCallback` | Now Playing フッターの出力ボタンタップで OS 標準のメディア出力スイッチャーを起動（Android 13+ 完全対応、Android 12 はフォールバックダイアログまたはメディア出力インテント）。現在の出力デバイス名・種別（スピーカー / Bluetooth / 有線ヘッドホン / USB DAC）を `AudioDeviceCallback` で監視し、アイコン（`spkbt` / `headphones` / `airaudio`）とラベルをリアルタイム更新。 |
| **ハプティクス** | `LiquidDroidApp(settings = GlassSettings(haptics = ...), strongHaptics = ...)` ＋ `rememberLiquidTouchFeedback` | `android.permission.VIBRATE` を宣言。LiquidDroid 組み込みコントロール（ボタン・スイッチ・スライダー・ドック・シート・メニュー等）が自動発火するため **コールバック内で二重振動させない**。独自操作（曲行スワイプのしきい値到達、ミニプレイヤー横スワイプ、EQ フラットリセット等）のみ `LocalHapticFeedback.current` を使用し、設定の「ハプティクス」「強いタップ (Stronger taps)」および OS 設定に完全連動。 |
| **App Shortcuts** | 静的 `res/xml/shortcuts.xml` ＋ 動的 `ShortcutManagerCompat` | 静的ショートカット:「検索」「お気に入りの曲」「最近再生した項目」。動的ショートカット: ピン留めプレイリスト上位または「マイステーション再生」。`MainActivity` の Intent / DeepLink で起動直後に該当画面へ遷移・再生開始。 |
| **GitHub Releases 自動更新** | 参照先: **`https://api.github.com/repos/xiaomi-ops710/LiquidMusic/releases/latest`** | • 起動時（24時間クールダウン付き・設定で無効化可）および設定「情報」からの手動チェック。<br>• `tag_name`（例 `v1.2.0`）と `BuildConfig.VERSION_NAME` を SemVer 比較し、スキップ済みバージョンを除外。<br>• `arm64-v8a` 用 APK アセットを抽出（`SHA256SUMS` があればダウンロード後にダイジェスト検証）。<br>• `LiquidAlert` / `LiquidSheet` でリリースノート表示 → 進捗表示付きダウンロード → `FileProvider` 経由で `ACTION_VIEW` / `ACTION_INSTALL_PACKAGE` 起動（`REQUEST_INSTALL_PACKAGES` 権限未許可時は設定画面へ誘導）。 |
| **ホーム画面ウィジェット（別枠）** | **Jetpack Glance (`androidx.glance:glance-appwidget`)** | **描画制約により別枠（Phase 9）**: Android の `AppWidget`（`RemoteViews`）はランチャープロセス上で描画されるため、**LiquidDroid の AGSL ライブ屈折・`LiquidGlassHost`・`RenderEffect` ライブブラーは一切使用できない**。そのため本体移行とは分離し、静的ガラス風デザイン（半透明角丸シェイプ＋ハイライト枠線＋アートワーク Palette グラデーション）＋ `PlaybackService` 連動コントロールとして独立実装する。 |

---

## 5. 画面ごとの LiquidDroid コンポーネント割り当てと「素の Compose」領域

### 5.1 基本方針

- **アプリ全体ラップ**: `LiquidMusicTheme { GlasmioIconProvider(resolver = LiquidMusicIconResolver) { LiquidDroidApp(settings = glassSettings, strongHaptics = strongHaptics, preserveMaterialTheme = true) { ... } } }`
- **過度な光学サーフェス乱用を避ける**: LiquidDroid `docs/architecture.md` の推奨に従い、**フローティング操作系（ドック・ツールバー・ミニプレイヤー・メニュー・シート・アラート・ボタン・スイッチ・スライダー）に Liquid Glass を集中**させ、高密度なリスト行やメディアカード群はソリッド／グループ背景（素の Compose / `GlasmioGroupedList`）で描画して 120Hz スクロール性能を確保する。

### 5.2 画面別コンポーネント割り当て表

| 画面 / 領域 | LiquidDroid / Glasmio 割り当て | 素の Compose のまま残す部分（理由） |
| --- | --- | --- |
| **ルートナビゲーション（スマホ `< 600dp`）** | `LiquidScaffold`, `LiquidTabHost`, `LiquidDock`（またはスクロール縮小連動＋分離検索ボタン付き `GlasmioNavigationBarWithTrailingItem`） | スクロール量連動の「最小化モーフ（左:アクティブタブ丸 / 中央:ミニプレイヤー / 右:検索丸）」のレイアウト補間（`LiquidDock` の `compactProgress` と同期させたカスタム `Layout` / アニメーション） |
| **ルートナビゲーション（タブレット `>= 600dp`）** | タブモード: `GlasmioTabBar`（上部フローティングタブ）<br>サイドバーモード: `dev.liquiddroid.compose.material3.NavigationRail` / `ModalDrawerSheet` ＋ `LiquidIconButton` | サイドバー内の折りたたみグループ（ライブラリ / ピン / プレイリスト）ツリー・編集モード（ピン削除バッジ）の行レイアウト |
| **ミニプレイヤー** | `LiquidPane(recipe = GlassRecipe.RegularMedium, shape = CircleShape)`, `LiquidIconButton`（再生/一時停止/次へ） | ジャケット小サムネ・曲名マーキー/省略・極細プログレスバー・左右スワイプ曲送り／上スワイプ展開ジェスチャー |
| **ホーム (`home`)** | `LiquidScaffold`, `LiquidListPage`, `LiquidToolbar`（大タイトル折りたたみ）, `LiquidIconButton`（アカウントボタン） | 横スクロール棚（`LazyRow` + `rememberSnapFlingBehavior`）、Top Picks 大カード（Replay / Station / Relax / Energy のカスタムグラデーション＋Canvas/Vector アート）、正方形アルバム/曲タイル（Coil `AsyncImage` + 角丸） |
| **新着 (`new`)** | `LiquidScaffold`, `LiquidListPage`, `LiquidToolbar`, `GlasmioPullToRefreshBox`, `GlasmioContentUnavailableView` | 横スクロール棚（`LazyRow(contentPadding = PaddingValues(horizontal = 16.dp))`）、アルバム・トレンドタイル |
| **ラジオ (`radio`)** | `LiquidScaffold`, `LiquidListPage`, `LiquidToolbar` | 6局ロゴタイルグリッド（`1`, `HITS`, `COUNTRY`, `UNO`, `club`, `Chill` のタイポグラフィ/図形表現）、オンエア中ライブカード横スクロール、18ジャンルカラーカードグリッド |
| **検索 (`search`)** | `GlasmioSearchBar`（または `LiquidPane` 内 `TextField`）, `LiquidSegments`（オンライン / ライブラリ）, `GlasmioScrollableTabRow`（6音楽ソース切替）, `LiquidListPage`, `GlasmioContentUnavailableView`, `LiquidButton`（Jamendo 設定導線） | 検索履歴行、18ジャンルカテゴリグリッド、検索結果曲行 |
| **ライブラリ・プレイリスト・各種詳細画面** | `LiquidScaffold`, `LiquidListPage`, `LiquidToolbar`, `LiquidButton`（再生 / シャッフル / アップロード / URL追加）, `LiquidIconButton`（詳細メニュー）, `GlasmioListSwipeActions`（右スワイプ=次に再生 / 左スワイプ=お気に入り）, `GlasmioPullToRefreshBox` | 曲リスト行（アートワーク＋再生中 3本バー EQ アニメーション）、2×2 プレイリストコラージュ、お気に入りスタータイル、アルバム/アーティスト詳細ヘッダー |
| **Now Playing (`#np`)** | `LiquidWallpaperLayer`（ぼかし背景をサンプリング源化）, `LiquidVolumeSlider`, `LiquidSlider`（シークバー: `GlassSliderStyle.Thumbless` 検討）, `LiquidIconButton`（再生・スキップ・お気に入り・その他・歌詞・キュー・OutputSwitcher）, `GlasmioReorderableGroup`（キュー並び替え）, `GlasmioListSwipeActions`（キュー個別削除）, `LiquidButton`（次の曲を消去） | フルスクリーンぼかしアートワーク背景＋ラジアルスクリム、下スワイプ閉じるジェスチャー、再生/一時停止連動アートワークスプリング拡大縮小、タブレット横画面2カラムレイアウト、**同期歌詞ビューア**（行ごとの距離別ブラー・透明度・スケールアニメーション、間奏3ドットプログレス、タップシーク、3.5秒手動スクロール待機） |
| **イコライザー (EQ) & LoudnessEnhancer** | `LiquidSheet`（または設定サブ画面の `LiquidScaffold`）, `LiquidSwitch`（EQ バイパス / 有効、Loudness 有効）, `LiquidSelect`（プリセット選択）, `LiquidSlider`（ラウドネスゲイン / プリアンプ）, `LiquidButton`（リセット）, `GlasmioGroupedList` / `GlasmioListRow` | **縦型マルチバンド EQ スライダー群**（LiquidDroid の `MANUAL` 対象で `VerticalSlider` 未対応のため素の Compose + カスタムドラッグ + `LocalHapticFeedback` で実装）、EQ 周波数応答カーブ描画（Compose `Canvas`） |
| **コンテキストメニュー・ダイアログ・トースト** | `LiquidMenu` / `GlasmioCascadingMenu`（多階層サブメニュー: プレイリスト追加 / 再生速度 / スリープタイマー / 歌詞タイミング補正）, `LiquidMenuItem`, `LiquidMenuSeparator`, `LiquidAlert` + `GlasmioAlertTextField`（名前変更・新規プレイリスト・URL追加・APIキー・更新確認）, `LiquidSheet(fitContent = true)`（曲情報 `songInfo`）, `dev.liquiddroid.compose.material3.SnackbarHost` / `LiquidPane`（ガラス風トースト） | メニュー上部のお気に入り・共有 2分割ショートカット行（必要に応じ `LiquidMenu` 内カスタムヘッダーとして実装） |
| **アカウントシート (`#acct`)** | `LiquidSheet`, `GlasmioGroupedList`, `GlasmioListRow`, `LiquidButton`, `LiquidIconButton`（閉じる） | ユーザーアバター・3連アクションピル行（アップロード / URL追加 / アプリ共有） |
| **設定画面 (`#settings`)** | `LiquidScaffold`, `LiquidListPage`, `GlasmioSearchBar`, `GlasmioGroupedList`, `GlasmioListRow`, `GlasmioPreferenceGroupTitle`, `GlasmioGroupedTableFooter`, `LiquidSwitch`, `LiquidSegments`（外観モード / 再生速度 / クリア・色合い調整）, `LiquidSlider`（拡散度 / 文字サイズ / 屈折強度）, `LiquidGlassHost`（ライブプレビュー枠）, `LiquidColorWell`（またはアクセントカラースウォッチ） | タブレット2ペイン分割レイアウト、外観モードのライト/ダークミニチュアプレビューカード、診断ログの等幅テキスト表示領域 |
| **ホーム画面ウィジェット（別枠）** | **使用しない**（OS 制約） | Jetpack Glance (`GlanceAppWidget`) による静的ガラス風 UI |

---

## 6. 前の版で直す予定の UI 崩れ（4件の原因と Compose での確実な対策）

旧版で発生していた 4 件の UI 崩れについて、原因を特定し Compose + LiquidDroid 実装時の設計規約として組み込む。

### ① リラックスカードの文字被り
- **旧版の原因**: `app.js`（`vHome` の `.pick.mood`）で背景の白い SVG 楕円 3つ（`cy=26, 50, 82`, `ry=20` → 下端 `y=102/133` ≒ 高さ 77% まで占有）と、下部配置の白文字（`今の気分に` / `リラックス` / `心を落ち着かせるサウンド`）および右上バッジ（`♪ Music`）が同一座標領域に重なっていた。しかも `.pick.art::before` の暗色グラデーションが `.pick.mood` には付いていなかったため、狭幅画面や文字サイズ拡大時に文字と白い線が直接被った。
- **Compose での修正・防止策**:
  - Pick カードのレイアウトを **上部アートワーク領域（カード高さの上 50〜55% に収める）** と **下部テキスト領域** に明確分離し、全 Pick カード共通で下部 45% に暗色グラデーションスクリム（`Brush.verticalGradient`）を敷く。
  - カードは `aspectRatio(3f / 4f)` に固定せず `Modifier.width(cardWidth).heightIn(min = 240.dp)` とし、大文字設定（`fontScale > 1.2f`）時はテキスト量に応じて安全に縦へ伸ばす。
  - 各テキストに `maxLines`（バッジ 1 / ラベル 1 / タイトル 2 / 説明 2）と `TextOverflow.Ellipsis` を設定し、アートワーク・右上バッジとテキストが絶対に干渉しない余白を確保する。

### ② 新着タブ左端の見切れ
- **旧版の原因**: 横スクロールコンテナ（`.hs` の負マージン `margin: 0 -28px` / `margin: 0 -16px` と `scroll-snap-type`・登場アニメーション）や、タブバー／ページ水平インセットの二重クリッピングにより、先頭アイテムやタブ左端がビューポート左端で見切れていた。
- **Compose での修正・防止策**:
  - すべての横スクロール棚（ホーム・新着・ラジオ・検索アルバム・アーティスト詳細）は、**外側に `padding(horizontal = ...)` を付けず**、`LazyRow(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp))` で統一する（画面端までクリップされずに自然にはみ出してスクロールする）。
  - 画面全体の `LiquidListPage`（`LazyColumn`）は、見出し・縦リスト行にのみ水平パディングを付け、横スクロール `LazyRow` を含むアイテムは全幅（`fillMaxWidth()`）で配置する（親の `contentPadding` で左端を削らない）。
  - 下部 `LiquidDock` および `GlasmioScrollableTabRow` では `WindowInsets.displayCutout` を含めた水平インセットを1箇所でのみ適用し、幅 `360dp`・`fontScale = 1.3f` 環境で「新着」タブ先頭文字・棚先頭カードが欠けないことをスナップショット確認する。

### ③ 設定の検索バーと情報行の重なり
- **旧版の原因**: 設定画面のヘッダー（`.slh` / `.sr .sbar`）が固定高さ・オーバーレイ配置になっていたことや、Compose の `Scaffold` / 検索バー配置で `innerPadding.calculateTopPadding()` がリストに正しく反映されない場合、最上段のプロフィール行や「情報 / About」行（検索ヒット先頭行を含む）が検索バーの下に潜り込んで重なってしまった。
- **Compose での修正・防止策**:
  - 設定トップの検索バーは `LiquidDroid` ギャラリー（`Browse.kt` の `catalogRows`）で実績のあるパターンにならい、**`LazyColumn` 内の先頭アイテム `item(key = "settings_search")` として通常レイアウトフロー内に配置**する（絶対座標オーバーレイにしない）。
  - `LiquidScaffold` を使う全設定画面では、コールバック引数 `insets: PaddingValues` をそのまま `LiquidListPage(contentPadding = insets)` に渡し、かつ `topBar` と重複する独自 `statusBarsPadding()` の二重付与・未付与を禁止する。
  - 検索クエリ入力時（「情報」など1件のみヒットした状態）でも先頭カードと検索バーの間に最低 `12.dp` の `spacedBy` 余白が必ず維持されることを UI テストで確認する。

### ④ EQ の見出し・バイパスの改行
- **旧版の原因**: EQ セクションのヘッダー行で、見出し文字列（「イコライザー」等）と「バイパス」ラベル＋トグルスイッチを横並び `Row` に制約なしで配置したため、狭幅画面（360dp）や日本語長文・大文字設定時に「イコライ\nザー」「バイパ\nス」のような不自然な途中改行が発生した。
- **Compose での修正・防止策**:
  - 通常幅では `Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp))` 内で、左見出しに `Modifier.weight(1f)` + `maxLines = 1` + `overflow = TextOverflow.Ellipsis`、右側の「バイパス」ラベルに `maxLines = 1` + `softWrap = false` を適用し、スイッチが確実に必要幅を占有できるようにする。
  - さらに `LiquidDroid` の `CompactPickerRow` パターン（`BoxWithConstraints`）を取り入れ、**利用可能幅 `< 300.dp * fontScale`（またはトグル行として収まらない条件）の場合は自動的に `GlasmioListRow` 形式（見出しをセクションタイトルとして独立させ、直下のカード1行目に「イコライザー有効 / バイパス」＋ `LiquidSwitch` を配置）へ切り替える**設計とし、あらゆる画面幅・フォント倍率で途中改行をゼロにする。

---

## 7. 1 チャット 1 フェーズ分割手順と完了確認項目

各フェーズは **「1チャットで完結・単体でビルド可能・明確な完了条件で確認可能」** な粒度で分割する。実装チャットでは対象フェーズの完了確認項目をすべて満たしてから次フェーズへ進む。

### Phase 0: Android プロジェクト初期化・LiquidDroid 組み込み・アイコン基盤
- **作業内容**:
  1. `android/`（またはプロジェクトルート）に Kotlin DSL Android プロジェクトを作成（Gradle `9.6.0`, AGP `9.4.1`, Kotlin Compose `2.4.21`, JDK 21, `compileSdk` 37.1, `minSdk` 31, `targetSdk` 37, `abiFilters += "arm64-v8a"`）。
  2. 隣接 `LiquidDroid` から `LiquidDroid-Compose-arm64.zip`（または `export-compose.py` 生成物）の `vendor/liquiddroid/` を配置し、`settings.gradle.kts` に `apply(from = "vendor/liquiddroid/liquiddroid.settings.gradle")`、`app/build.gradle.kts` に `implementation(liquiddroid.compose)` を追加。
  3. テーマ基盤（`LiquidMusicTheme`, Light/Dark/System, 6アクセントカラー, `LiquidDroidApp`, `GlassSettings`）と、カスタム `LiquidMusicIconResolver`（`index.html` の 58 SVG → Compose `ImageVector` 変換＋Material フォールバック）を構築。
  4. `.agent/rules/android-apk.md` を Compose + LiquidDroid 移行ルールへ更新し、旧 Web ファイル群を「参照専用」として位置づける。
  5. 第三者ライセンス・Notices ファイル（`vendor/liquiddroid/LICENSE`, `licenses/`, `compose-source/THIRD_PARTY_NOTICES.md`）の同梱と、Apple 由来アセット除外方針を Gradle 設定で検証。
- **完了確認項目**:
  - [x] `./gradlew :app:assembleDebug`（および `:app:testDebugUnitTest`）が JDK 21 / SDK 37.1 でエラーなく完了する。
  - [ ] 最小確認画面（`LiquidGlassHost` + `LiquidButton` + `LiquidSwitch` + `LiquidMusicIconResolver` による自前 SVG アイコン表示）が arm64 実機/エミュレータで起動し、Light/Dark 切替とガラス描画が動作する（`app/build/outputs/apk/debug/app-debug.apk` 生成済み・実機確認待ち）。
  - [x] 生成 APK 内の `lib/` が `arm64-v8a` のみ（3 `.so`＋`libandroidx.graphics.path.so` 存在）かつ 16KB アライメントを満たしている（`.sfc` 0件・Apple 由来 PNG/WebP 置換・Notices 26件同梱を検証済み）。

### Phase 1: データ層・永続化・バックアップ・音楽ソース取得リポジトリ
- **作業内容**:
  1. ドメインモデル定義（`Track`, `Playlist`, `Album`, `Artist`, `Lyrics`, `AppSettings`, `AudioSource`, `SleepTimerMode`）。
  2. **Room DB** スキーマ・DAO 実装（曲・プレイリスト/フォルダ・お気に入り・履歴・再生回数・ピン・検索履歴・歌詞オフセット・低評価・オフラインDL・YouTube棚キャッシュ）。
  3. **Jetpack DataStore** 実装（外観・Liquid Glass・再生・EQ・Loudness・レジューム位置/キュー・YouTube/Jamendo API キー）。
  4. ネットワーク層（OkHttp/Ktor）＋全ソース Repository 実装（YouTube: Data API v3 / NewPipeExtractor・InnerTube / Piped・Invidious フォールバック、Audius、iTunes、Internet Archive、Wikimedia Commons、Jamendo、外部 URL）。
  5. `BackupManager`（Web 版 `music-backup.json` 互換の Export / Import＋サニタイズ）および `DiagnosticsLogger`（300件リングバッファ）。
- **完了確認項目**:
  - [x] Room DAO・`LrcParser`・`cleanBackup` 互換インポート/エクスポート・各 API レスポンスパーサーの JVM 単体テスト（`./gradlew :app:testDebugUnitTest`）が全パスする（29/29 テスト通過・`./gradlew :app:assembleDebug` 成功）。
  - [x] Web 版でエクスポートした JSON バックアップをインポートしてプレイリスト・フォルダ・お気に入り・履歴・設定が欠落なく復元できる（`BackupManagerTest` で検証済み・API キー非出力/上書き防止含む）。
  - [x] YouTube / Audius / iTunes / Internet Archive / Wikimedia Commons の検索・取得がエラー時フォールバック含め正常終了する（MockWebServer およびフェイクフェイルオーバーによる単体テストで全ソース・ハイブリッド YouTube フォールバック・30分棚キャッシュを検証済み）。

### Phase 2: ネイティブ音声再生エンジン（Media3 + ギャップレス + EQ/Loudness + OutputSwitcher）
- **作業内容**:
  1. `PlaybackService : MediaSessionService()` と `ExoPlayer` 構成（バックグラウンド再生、Foreground 通知、AudioFocus、BecomingNoisy、再生速度ピッチ維持）。
  2. `ResolvingDataSource` による YouTube ストリーム遅延解決・キャッシュ・別サーバー自動リトライ・ストール復旧。
  3. ギャップレス再生（ExoPlayer 単一プレイリスト管理）＋クロスフェード切替＋キュー制御（シャッフル / リピート Off・All・One / Autoplay / `prev` 3秒ルール / レジューム保存復元 / スリープタイマー）。
  4. `AudioEffectController`（`Equalizer` バンド・プリセット・バイパス ＋ `LoudnessEnhancer` ターゲットゲイン、`onAudioSessionIdChanged` 追従）。
  5. `OutputSwitcherController`（`SystemOutputSwitcherDialogController` 起動 ＋ `AudioDeviceCallback` による接続デバイス名/種別 `StateFlow`）。
  6. ローカル音声インポート（SAF + `MediaMetadataRetriever`）＆オフラインダウンロード管理（保存・削除・オフライン優先再生）。
- **完了確認項目**（実装・単体テスト 41/41 通過・`:app:assembleDebug` 成功・APK 監査済み。以下4項目は実機音出し確認待ち）:
  - [ ] 画面オフ・別アプリ遷移後もバックグラウンド再生が継続し、メディア通知・ロック画面・Bluetooth ボタンから再生/一時停止/前後スキップができる。
  - [ ] アルバム連続曲（ローカル FLAC/MP3 およびオンライン音源）でギャップレス遷移を確認できる。
  - [ ] EQ のバンド調整・プリセット切替・バイパス ON/OFF および LoudnessEnhancer のゲイン変化が実際の出力音声に反映され、曲切替やセッション再生成でクラッシュしない。
  - [ ] OutputSwitcher を起動してスピーカー ↔ Bluetooth 等の出力切替ができ、現在デバイス表示が追従する。

### Phase 3: アプリ骨格ナビゲーション・ミニプレイヤー・共通コンポーネント
- **作業内容**:
  1. 全21ルート対応の Navigation グラフ（Compose Navigation / Navigation3、スマホ・タブレット対応のバックスタック保持）。
  2. スマホ用ボトムクローム（`LiquidDock` / `GlasmioNavigationBarWithTrailingItem` + 独立検索ボタン + スクロール最小化モーフ）と `MiniPlayer`（`LiquidPane` + 左右スワイプ曲送り + 上スワイプで Now Playing 起動）。
  3. タブレット/幅広画面用のサイドバー（`ModalDrawerSheet` / `NavigationRail`、ピン・折りたたみグループ・編集モード）↔ 上部タブバー（`GlasmioTabBar`）切替。
  4. 共通コンポーネント実装: `TrackRow`（`GlasmioListSwipeActions` 右=次に再生 / 左=お気に入り、再生中 EQ アニメーション、長押しメニュー）、`MediaTile`、`TrackContextMenu`（`GlasmioCascadingMenu`）、`ConfirmDialog` / `InputDialog`（`LiquidAlert`）、ガラス風 `SnackbarHost`。
- **完了確認項目**:
  - [ ] スマホ幅（360dp〜412dp）とタブレット幅（600dp〜1280dp）でナビゲーション切替が破綻せず、回転後も現在ルート・スクロール位置が維持される。
  - [ ] スクロール連動のミニプレイヤー＆ドック最小化モーフと復帰が滑らかに動作し、ミニプレイヤーの左右/上スワイプとタップが誤爆しない。
  - [ ] 曲行の左右スワイプ・長押し・三点メニューが全動作（次に再生・最後に再生・お気に入り・プレイリスト追加・共有・曲情報）と接続されている。

### Phase 4: ディスカバリー画面群（ホーム・新着・ラジオ・検索）
- **作業内容**:
  1. **ホーム (`home`)**: Top Picks（Replay / マイステーション / リラックス / エネルギー / おすすめアルバム）＋最近再生＋ヘビーローテーション＋YouTube 7棚＋ヒットチャート＋Audius トレンド。**UI 修正①（リラックスカード文字被り対策）を適用**。
  2. **新着 (`new`)**: 新作アルバム・ピックアップ・Audius トレンド・Pull-to-Refresh。**UI 修正②（左端見切れ対策）を適用**。
  3. **ラジオ (`radio`)**: 6局タイルグリッド・オンエア中 4カード・18ジャンルステーション・パーソナルミックス再生。
  4. **検索 (`search`)**: `GlasmioSearchBar`・オンライン/ライブラリ `LiquidSegments`・6ソース切替・検索履歴（追加/個別削除/全消去）・18カテゴリグリッド・Jamendo キー未設定案内・空/エラー表示。
- **完了確認項目**:
  - [ ] 360dp 幅＋文字サイズ 1.3倍設定で、ホーム「リラックス」カードに文字と背景図形の被りがない。
  - [ ] 新着タブおよび全横スクロール棚で、左端カード・左端タブの見切れが発生しない。
  - [ ] 6つのオンラインソースおよびライブラリ検索がデバウンス動作し、検索結果から即座に再生・詳細遷移・メニュー操作ができる。

### Phase 5: ライブラリ・プレイリスト・詳細画面群
- **作業内容**:
  1. ライブラリトップ（`library`）＋一覧系 8画面（`recent`, `history`, `top`, `artists`, `albums`, `songs`, `uploads`, `fav`）。
  2. プレイリスト管理（`playlists`, `pl:<id>`, `folder:<id>`）：新規作成・フォルダ作成・フォルダ移動/解除・名前変更・削除・2×2 コラージュ生成・サイドバーピン留め。
  3. 詳細系 5画面（`ialbum`, `iartist`＋似ているアーティスト, `iaitem`, `lalbum`, `lartist`）とヘッダーメニュー（一括ライブラリ追加・次に/最後に再生・プレイリスト一括追加・共有・ピン）。
  4. ローカルアップロード（SAF 複数選択＋進捗トースト）、URL 追加ダイアログ、オフライン保存・ダウンロード削除、曲情報シート（`songInfo`）。
- **完了確認項目**:
  - [ ] 端末内オーディオファイルの取り込み→タグ/ジャケット表示→再生→削除の一連が動作する。
  - [ ] プレイリストとフォルダの入れ子作成・曲追加/削除・ピン留め・コラージュ表示がアプリ再起動後も永続化される。
  - [ ] オフライン保存した曲が機内モード（オフライン状態）でアートワーク込みで再生できる。

### Phase 6: Now Playing・同期歌詞 (LRCLIB)・キュー管理・イコライザー UI
- **作業内容**:
  1. フルスクリーン `NowPlayingOverlay`（ぼかしジャケット背景、アートワークスプリング演出、下スワイプ閉じる、タブレット横画面2ペイン、シークバー、`LiquidVolumeSlider`、再生モードボタン群、OutputSwitcher ボタン＋現在デバイス名表示）。
  2. 同期歌詞ビューア（LRCLIB 取得＋YouTube タイトル正規化、行ごとの距離ぼかし・透明度・拡大、間奏 3ドットアニメーション、タップシーク、手動スクロール3.5秒待機、タイミング補正メニュー ±0.2/0.5/1.0s・リセット）。
  3. 再生待ちキューパネル（`GlasmioReorderableGroup` によるドラッグ並び替え、個別削除、「次の曲を消去」、空状態表示）。
  4. **イコライザー & LoudnessEnhancer シート/画面**: **UI 修正④（EQ 見出し・バイパスの改行崩れ対策）を適用**。縦型マルチバンドスライダー＋周波数カーブ＋プリセット＋バイパス＋Loudness ゲインスライダー。
- **完了確認項目**:
  - [ ] 同期歌詞が再生位置に滑らかに追従し、タップシーク・タイミング補正・手動スクロール後の一時停止が期待通り動く。
  - [ ] キューのドラッグ並び替え・削除が Media3 の実際の再生順に即座に反映される。
  - [ ] 360dp 幅＋文字サイズ 1.3倍設定で、EQ 見出しとバイパストグルに途中改行や重なりが一切発生しない。

### Phase 7: 設定画面・アカウントシート・ハプティクス・App Shortcuts・自動更新
- **作業内容**:
  1. **設定画面**: 検索バー付き 2ペイン（タブレット）／2階層（スマホ）。**UI 修正③（設定検索バーと情報行の重なり対策）を適用**。
  2. 全10セクション実装（プロフィール、再生［自動再生/位置記憶/再生速度/スリープタイマー/ギャップレス・クロスフェード/EQ・Loudness導線］、音楽サービス［既定ソース/YouTube APIキー/Jamendo client_id］、外観［ライト/ダーク/自動・プレビュー・アクセント6色］、Liquid Glass［ライブプレビュー＋クリア/色合い調整＋拡散スライダー］、表示と文字サイズ［フォント倍率/太字］、アクセシビリティ［屈折 ON/OFF(API33+)・HDR(API33+)・適応色・視差/モーション/透明度低減・ハプティクス/Stronger taps/テスト］、ライブラリ［統計/各種消去/JSONバックアップ書き出し＆読み込み］、ログ［コピー/消去］、情報［バージョン/ライセンス・Notices 表示/アップデート確認］）。
  3. アカウントシート（`LiquidSheet`）。
  4. App Shortcuts（静的＋動的ショートカット＆ディープリンク起動）。
  5. **GitHub Releases 自動更新**（`xiaomi-ops710/LiquidMusic` API チェック、リリースノート表示、APK ダウンロード、SHA-256 検証、インストーラ起動）。
- **完了確認項目**:
  - [ ] 設定画面の通常表示・検索フィルタ時（「情報」等ヒット時）ともに、検索バーと情報行・リスト先頭行が重ならない。
  - [ ] すべての Liquid Glass / 外観 / アクセシビリティ設定が即座に反映され、アプリ再起動後も保持される。
  - [ ] ハプティクスの ON/OFF・Stronger taps が機能し、二重振動するコントロールがない。
  - [ ] アプリアイコン長押しショートカットから直接対象画面を開ける。
  - [ ] `xiaomi-ops710/LiquidMusic` Releases API に対する更新確認・ダウンロード・インストール誘導（およびスキップ/オフ設定）が動作する。

### Phase 8: 品質検証・Android バージョン別確認・ライセンス監査・リリース準備
- **作業内容**:
  1. 全画面ビジュアル＆操作総点検（Light / Dark / 透明度低減 / モーション低減 / 大文字 1.3x / RTL / TalkBack / 画面回転 / プロセス再生成）。
  2. 旧版 UI 崩れ 4 件の回帰テスト（UI テストまたはスクリーンショット比較）。
  3. パフォーマンス確認（リストスクロール時の FPS・ジャンク確認、API 31/32 ブラーフォールバック確認、API 33〜37 屈折確認）。
  4. リリース APK ビルド（R8 難読化・リソース縮小・署名）と **アセット/ライセンス最終監査**（Apple 由来アセット混入有無確認、第三者 Notices 同梱確認、16KB ページアライメント検証）。
  5. GitHub Actions リリースワークフロー整備（`xiaomi-ops710/LiquidMusic` Releases へ `arm64-v8a` APK＋`SHA256SUMS` 自動添付）。
- **完了確認項目**:
  - [ ] `./gradlew :app:assembleRelease :app:lintRelease :app:testReleaseUnitTest` がエラーゼロで完了する。
  - [ ] 4件の既知 UI 崩れすべてが 360dp / 通常・大文字フォントの両条件で解消されている。
  - [ ] リリース APK で全主要フロー（検索→再生→バックグラウンド→歌詞→EQ→出力切替→オフライン→バックアップ→更新チェック）が実機動作する。
  - [ ] APK 内に不要な Apple 著作物アセットが含まれず、Apache-2.0 / MIT / BSD / OFL のライセンス表記が揃っている。

### Phase 9（別枠）: ホーム画面ウィジェット（Jetpack Glance）
- **作業内容**:
  1. `androidx.glance:glance-appwidget` を導入し、4×1（コンパクト）および 4×2（ジャケット＋詳細）のホーム画面ウィジェットを作成。
  2. LiquidDroid のライブ屈折は OS 制約で使用不可のため、静的ガラス風スタイル（半透明角丸背景＋微細ハイライト枠線＋ジャケット色抽出グラデーション）を実装。
  3. `PlaybackService` の状態変更（曲情報・再生状態・アートワーク）を Glance `updateAll` へ反映し、ウィジェット上の再生/一時停止/前後スキップ/アプリ起動アクションを接続。
- **完了確認項目**:
  - [ ] ホーム画面への配置・リサイズ（4×1 / 4×2）でレイアウトが崩れない。
  - [ ] アプリがバックグラウンド状態でもウィジェットの再生/一時停止/スキップが即応し、曲変更時にジャケット・タイトルが更新される。
  - [ ] Light / Dark 壁紙上で視認性（コントラスト）が確保されている。

---

## 8. 確定済みの前提方針（Phase 0 反映済み）

1. **パッケージ名（`applicationId`）と独立アプリ化**: **`com.amiami.liquidmusic`**（v2.2.0 とは別アプリとして新規作成。署名鍵を固定し `xiaomi-ops710/LiquidMusic` GitHub Releases からの上書き自動更新に対応）。
2. **`LiquidDroid` の導入形態**: ローカル Maven バンドル（`vendor/liquiddroid/`）をリポジトリルートに配置し、`settings.gradle.kts` から `apply(from = "vendor/liquiddroid/liquiddroid.settings.gradle")` で参照。実行時は独自 `LiquidMusicIconResolver` で Apple CoreGlyphs への依存を回避し、Phase 8 リリース監査で Apple 由来リソースの除外を徹底する。
3. **音楽再生・YouTube 抽出アーキテクチャ & ライセンス方針**: **Metrolist を参考にした Kotlin ネイティブ構成**（Media3 `ExoPlayer` + `SimpleCache` / `CacheDataSource` + `ResolvingDataSource` + 独自 InnerTube クライアント / NewPipeExtractor / Piped・Invidious のハイブリッド・フォールバック）。Metrolist（GPL-3.0）のコードコピーは行わず設計参考のみとし、NewPipeExtractor（GPL-3.0）を依存採用する際は `YouTubeStreamResolver` で疎結合化しつつ GPL-3.0 ライセンス義務（Apache-2.0 との片方向互換・ソース公開・Notice 表示）を遵守する。
4. **旧 Web 版ファイルの配置と開発ルール**: 旧 Web 資産一式を **`legacy-web/`** へ退避して参照専用とし、リポジトリルートに Gradle Kotlin DSL プロジェクト（`app/`, `vendor/liquiddroid/`）を配置。`.agent/rules/android-apk.md` を Compose + LiquidDroid 全面移行ルールへ改定済み。
