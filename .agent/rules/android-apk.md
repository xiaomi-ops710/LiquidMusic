# LiquidMusic Android（Jetpack Compose + LiquidDroid）開発ルール

> 旧 WebView / Capacitor ラップ版ルールから、Jetpack Compose + LiquidDroid 全面ネイティブ移行版へ改定。

## 基本方針・アプリ識別子
- 本アプリは v2.2.0 とは別アプリのネイティブ Android アプリとして構築する。
- `applicationId` は **`com.amiami.liquidmusic`** を固定で使用する。
- 旧 Web 資産は `legacy-web/` に参照専用として退避済み。`legacy-web/` 配下は原則編集せず、画面仕様・文言・機能要件のリファレンスとして参照する。

## UI・LiquidDroid 設計ルール
- UI は **Jetpack Compose + LiquidDroid**（`vendor/liquiddroid/` のローカル Maven バンドル: `implementation(liquiddroid.compose)`）で実装する。Rune ネイティブ画面（`LiquidDroid(scene)`）は使用せず、Compose パスに統一する。
- `LiquidDroidApp` はテーマ直下に 1 つだけ配置し、`preserveMaterialTheme = true` を基本とする。
- スクロール背景やジャケット画像を透過・屈折させる画面では `LiquidGlassHost` / `LiquidScaffold` / `LiquidWallpaperLayer` を使用し、前景コントロールを `backdrop` スロット内へ入れない（再帰サンプリング禁止）。
- 高密度なリスト行やメディアカード群・同期歌詞・縦型マルチバンド EQ・App Widget（Glance）は素の Compose のまま実装し、光学サーフェスを過剰に重ねない。
- **アイコン・ライセンス衛生**:
  - 実行時アイコンはアプリルートで `GlasmioIconProvider(resolver = LiquidMusicIconResolver)` を設定し、`legacy-web/index.html` 由来 SVG の自社 `ImageVector`（および Apache-2.0 Material Icons）で解決する。Apple CoreGlyphs 静的データや iOS Simulator 抽出アセット（`glasmio_listening_*.png`, `glasmio_adaptive_audio.png`, `glasmio_tapback_*.webp`）に依存しない。
  - 配布 APK に必要なサードパーティライセンス・Notices（`vendor/liquiddroid/` 配下の Apache-2.0 / MIT / BSD / OFL 等）を保持する。
- **ハプティクス**: LiquidDroid コントロール自身が 1 アクション 1 回ハプティクスを発火するため、コールバック内で二重振動させない。`GlassSettings(haptics = ...)` および OS 設定を尊重する。

## 既存機能・オーディオ・ネイティブ要件
- `legacy-web/app.js` にある機能（同期歌詞 LRCLIB・タイミング補正・ギャップレス/クロスフェード・再生速度・スリープタイマー・プレイリスト/フォルダ・お気に入り・各種音楽ソース・スワイプ/長押し操作・設定・Web版互換バックアップ・診断ログ）を削除・簡略化せず段階的に移植する。
- 音声再生は **AndroidX Media3**（`media3-exoplayer`, `media3-session`, キャッシュ）を用い、YouTube 抽出は Metrolist を参考にした Kotlin ネイティブ構成（InnerTube / NewPipeExtractor / Piped・Invidious のハイブリッド・フォールバック）を想定する。
- **ライセンス注意（GPL-3.0）**: Metrolist および NewPipeExtractor は GPL-3.0。コードの直接コピーは行わず設計参考にとどめること。NewPipeExtractor を依存ライブラリとして採用する場合は、アプリ配布ライセンス全体が GPL-3.0 互換となる前提を必ず明記・遵守する。
- GitHub Releases 自動更新の参照先は **`xiaomi-ops710/LiquidMusic`** とする。

## ビルド・検証ルール
- 開発言語は **Kotlin**、ビルド設定は **Gradle Kotlin DSL** とする。
- ビルド要件: **JDK 21**、**compileSdk 37.1**、`minSdk = 31`（Android 12+、API 31–32 はブラーフォールバック）、`targetSdk = 37`、ABI は **`arm64-v8a`** のみ（16KB ページアライメント維持）。
- 変更後は必ず実際に Gradle ビルド（例: `./gradlew :app:assembleDebug`）と単体テストを実行して検証し、エラーが出たら原因を特定して修正する。
- 各フェーズの作業は [MIGRATION_PLAN.md](../../MIGRATION_PLAN.md) の完了確認項目を満たしてから完了とする。
