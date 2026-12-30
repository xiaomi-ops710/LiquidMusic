package com.amiami.liquidmusic.ui.settings

import androidx.compose.runtime.Immutable

enum class SettingsPage(
    val titleJa: String,
    val parent: SettingsPage? = null,
) {
    ROOT("設定", null),
    PROFILE("プロファイル", ROOT),
    APPEARANCE("外観モード", ROOT),
    LIQUID_GLASS("Liquid Glass", APPEARANCE),
    DISPLAY_CONTROLS("表示と操作", ROOT),
    PLAYBACK_AUDIO("再生とオーディオ", ROOT),
    LYRICS("歌詞", ROOT),
    LIBRARY_STORAGE("ライブラリとストレージ", ROOT),
    SEARCH_SOURCES("検索と音楽ソース", ROOT),
    BACKUP_DATA("バックアップとデータ", ROOT),
    DIAGNOSTICS_LOG("診断ログ", BACKUP_DATA),
    NOTIFICATIONS_SYSTEM("通知とシステム", ROOT),
    UPDATES_ABOUT("アップデートと情報", ROOT),
    LICENSES("ライセンス", UPDATES_ABOUT),
}

@Immutable
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryTitle: String,
    val targetPage: SettingsPage,
    val keywords: List<String>,
)

/**
 * Pure cross-category search index covering every real setting across all Phase 7 pages.
 */
object SettingsSearchIndex {
    val entries: List<SettingsSearchEntry> = listOf(
        // Profile
        SettingsSearchEntry(
            id = "profile_name",
            title = "表示名・アイコン色",
            subtitle = "ローカルプロファイルとライブラリ統計",
            categoryTitle = "プロファイル",
            targetPage = SettingsPage.PROFILE,
            keywords = listOf("プロファイル", "アカウント", "名前", "アイコン", "統計", "profile", "account", "user"),
        ),
        // Appearance
        SettingsSearchEntry(
            id = "appearance_mode",
            title = "外観モード（ライト / ダーク / 自動）",
            subtitle = "画面の配色テーマを切り替え",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("外観", "ライト", "ダーク", "自動", "テーマ", "dark", "light", "theme", "appearance"),
        ),
        SettingsSearchEntry(
            id = "accent_color",
            title = "アクセントカラー",
            subtitle = "6色のテーマアクセントを選択",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("アクセント", "カラー", "色", "accent", "color"),
        ),
        SettingsSearchEntry(
            id = "font_scale",
            title = "テキストサイズを変更",
            subtitle = "アプリ内の文字サイズを調整",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("テキスト", "文字サイズ", "フォント", "拡大", "font", "text", "size"),
        ),
        SettingsSearchEntry(
            id = "bold_text",
            title = "文字を太くする",
            subtitle = "見やすさ向上のため太字表示を有効化",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("太字", "ボールド", "bold", "文字"),
        ),
        SettingsSearchEntry(
            id = "artwork_corner",
            title = "アートワーク角丸",
            subtitle = "ジャケット画像の角丸スタイル（シャープ / 標準 / 大きめ）",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("角丸", "アートワーク", "ジャケット", "corner", "radius"),
        ),
        SettingsSearchEntry(
            id = "reduce_motion",
            title = "モーション軽減・視差効果",
            subtitle = "画面遷移やアニメーションの揺れを抑制",
            categoryTitle = "外観モード",
            targetPage = SettingsPage.APPEARANCE,
            keywords = listOf("モーション", "視差", "アニメーション", "アクセシビリティ", "motion", "parallax"),
        ),
        // Liquid Glass
        SettingsSearchEntry(
            id = "liquid_glass_style",
            title = "Liquid Glass（クリア / 色合い調整）",
            subtitle = "ライブプレビュー付きで透明度・コントラストを調整",
            categoryTitle = "Liquid Glass",
            targetPage = SettingsPage.LIQUID_GLASS,
            keywords = listOf("liquid", "glass", "ガラス", "クリア", "色合い", "プレビュー", "透過", "tint", "clear"),
        ),
        SettingsSearchEntry(
            id = "glass_refraction",
            title = "背景の屈折・ブラー強度",
            subtitle = "ライブ屈折・拡散度・透明度・HDR",
            categoryTitle = "Liquid Glass",
            targetPage = SettingsPage.LIQUID_GLASS,
            keywords = listOf("屈折", "ブラー", "透明度", "hdr", "適応色", "refraction", "blur", "transparency"),
        ),
        // Display & Controls
        SettingsSearchEntry(
            id = "navigation_mode",
            title = "ナビゲーション表示",
            subtitle = "下部タブバー / サイドバーの切り替え",
            categoryTitle = "表示と操作",
            targetPage = SettingsPage.DISPLAY_CONTROLS,
            keywords = listOf("ナビゲーション", "タブバー", "サイドバー", "sidebar", "tabs"),
        ),
        SettingsSearchEntry(
            id = "startup_tab",
            title = "開始タブ",
            subtitle = "アプリ起動時に最初に開く画面を選択",
            categoryTitle = "表示と操作",
            targetPage = SettingsPage.DISPLAY_CONTROLS,
            keywords = listOf("開始タブ", "起動", "ホーム", "ライブラリ", "startup", "tab"),
        ),
        SettingsSearchEntry(
            id = "artwork_quality",
            title = "ジャケット画質優先",
            subtitle = "標準（省通信） / 高画質",
            categoryTitle = "表示と操作",
            targetPage = SettingsPage.DISPLAY_CONTROLS,
            keywords = listOf("ジャケット", "画質", "アートワーク", "artwork", "quality"),
        ),
        SettingsSearchEntry(
            id = "haptics",
            title = "ハプティクス",
            subtitle = "操作時の触覚フィードバックと強さ",
            categoryTitle = "表示と操作",
            targetPage = SettingsPage.DISPLAY_CONTROLS,
            keywords = listOf("ハプティクス", "振動", "バイブ", "触覚", "haptics", "vibrate"),
        ),
        // Playback & Audio
        SettingsSearchEntry(
            id = "equalizer_entry",
            title = "イコライザー",
            subtitle = "5バンド EQ・低音・音圧・バーチャライザー",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("イコライザー", "eq", "低音", "音圧", "ラウドネス", "バーチャライザー", "equalizer", "bass", "loudness"),
        ),
        SettingsSearchEntry(
            id = "auto_headroom",
            title = "音割れ防止",
            subtitle = "自動ヘッドルーム補正でクリップを抑える",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("音割れ", "ヘッドルーム", "クリップ", "歪み", "headroom", "clipping", "auto"),
        ),
        SettingsSearchEntry(
            id = "gapless_crossfade",
            title = "ギャップレス再生 / クロスフェード",
            subtitle = "曲間の無音カットとクロスフェード秒数",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("ギャップレス", "クロスフェード", "曲間", "gapless", "crossfade"),
        ),
        SettingsSearchEntry(
            id = "playback_speed",
            title = "再生速度",
            subtitle = "音程を保ったまま速度を変更",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("速度", "倍速", "ピッチ", "speed", "pitch"),
        ),
        SettingsSearchEntry(
            id = "autoplay",
            title = "オートプレイ・再生位置を記憶",
            subtitle = "関連曲の自動再生と続きからの再開",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("オートプレイ", "自動再生", "レジューム", "位置", "autoplay", "resume"),
        ),
        SettingsSearchEntry(
            id = "seek_increment",
            title = "シーク間隔",
            subtitle = "早送り・巻き戻しの秒数",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("シーク", "早送り", "巻き戻し", "秒", "seek", "skip"),
        ),
        SettingsSearchEntry(
            id = "audio_quality",
            title = "音質優先",
            subtitle = "標準 / 高音質 / 最高音質",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("音質", "ビットレート", "audio", "quality", "bitrate"),
        ),
        SettingsSearchEntry(
            id = "sleep_timer",
            title = "スリープタイマー",
            subtitle = "指定分数後または曲終了時にフェードアウト停止",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("スリープ", "タイマー", "停止", "sleep", "timer"),
        ),
        SettingsSearchEntry(
            id = "output_switcher",
            title = "出力先切替・切断時に一時停止",
            subtitle = "出力先の変更とイヤホン切断時の停止",
            categoryTitle = "再生とオーディオ",
            targetPage = SettingsPage.PLAYBACK_AUDIO,
            keywords = listOf("出力", "bluetooth", "イヤホン", "ヘッドホン", "スピーカー", "切断", "output"),
        ),
        // Lyrics
        SettingsSearchEntry(
            id = "lyrics_auto_fetch",
            title = "同期歌詞の自動取得",
            subtitle = "再生開始時に同期歌詞を取得",
            categoryTitle = "歌詞",
            targetPage = SettingsPage.LYRICS,
            keywords = listOf("歌詞", "同期", "lrclib", "自動取得", "lyrics"),
        ),
        SettingsSearchEntry(
            id = "lyrics_style",
            title = "歌詞文字サイズ・配置（中央 / 左揃え）",
            subtitle = "歌詞画面のフォントサイズとテキスト揃え",
            categoryTitle = "歌詞",
            targetPage = SettingsPage.LYRICS,
            keywords = listOf("歌詞", "サイズ", "中央", "左揃え", "alignment", "lyrics"),
        ),
        SettingsSearchEntry(
            id = "lyrics_keep_screen_on",
            title = "歌詞表示中の画面常時点灯",
            subtitle = "歌詞を見ている間はスリープしない",
            categoryTitle = "歌詞",
            targetPage = SettingsPage.LYRICS,
            keywords = listOf("常時点灯", "画面", "スリープ", "歌詞", "screen", "keep"),
        ),
        SettingsSearchEntry(
            id = "lyrics_timing_resume",
            title = "自動追従復帰秒数・タイミング表示ポリシー",
            subtitle = "手動スクロール後の復帰時間と既定の歌詞表示方式",
            categoryTitle = "歌詞",
            targetPage = SettingsPage.LYRICS,
            keywords = listOf("追従", "タイミング", "オフセット", "スクロール", "lyrics", "timing"),
        ),
        // Library & Storage
        SettingsSearchEntry(
            id = "audio_cache",
            title = "音声キャッシュ",
            subtitle = "容量上限設定とクリア",
            categoryTitle = "ライブラリとストレージ",
            targetPage = SettingsPage.LIBRARY_STORAGE,
            keywords = listOf("キャッシュ", "ストレージ", "容量", "クリア", "cache", "storage"),
        ),
        SettingsSearchEntry(
            id = "wifi_only",
            title = "Wi-Fi のみストリーミング / オフライン DL",
            subtitle = "モバイル通信でのデータ消費を防止",
            categoryTitle = "ライブラリとストレージ",
            targetPage = SettingsPage.LIBRARY_STORAGE,
            keywords = listOf("wifi", "wi-fi", "オフライン", "ダウンロード", "通信", "データ"),
        ),
        SettingsSearchEntry(
            id = "offline_artwork",
            title = "ジャケットのオフライン保存",
            subtitle = "オフラインダウンロード時にカバー画像も保存",
            categoryTitle = "ライブラリとストレージ",
            targetPage = SettingsPage.LIBRARY_STORAGE,
            keywords = listOf("ジャケット", "オフライン", "カバー", "artwork", "offline"),
        ),
        SettingsSearchEntry(
            id = "history_limits",
            title = "再生履歴 / 検索履歴の最大件数・クリア",
            subtitle = "保持件数の設定と履歴・再生回数の消去",
            categoryTitle = "ライブラリとストレージ",
            targetPage = SettingsPage.LIBRARY_STORAGE,
            keywords = listOf("履歴", "件数", "消去", "クリア", "history"),
        ),
        SettingsSearchEntry(
            id = "local_import_hidden",
            title = "ローカル音声取込・非表示曲の管理",
            subtitle = "端末内オーディオ追加と非表示トラックの復元",
            categoryTitle = "ライブラリとストレージ",
            targetPage = SettingsPage.LIBRARY_STORAGE,
            keywords = listOf("ローカル", "取込", "インポート", "非表示", "import", "hidden"),
        ),
        // Search & Sources
        SettingsSearchEntry(
            id = "default_search_source",
            title = "デフォルト検索ソース",
            subtitle = "YouTube / Audius / iTunes / IA / Wikimedia / Jamendo",
            categoryTitle = "検索と音楽ソース",
            targetPage = SettingsPage.SEARCH_SOURCES,
            keywords = listOf("検索", "ソース", "youtube", "audius", "itunes", "jamendo", "source"),
        ),
        SettingsSearchEntry(
            id = "youtube_hybrid",
            title = "YouTube 優先クライアント・自動ローテーション",
            subtitle = "InnerTube / NewPipe / Piped・Invidious 抽出ポリシー",
            categoryTitle = "検索と音楽ソース",
            targetPage = SettingsPage.SEARCH_SOURCES,
            keywords = listOf("youtube", "innertube", "newpipe", "piped", "invidious", "ローテーション", "クライアント"),
        ),
        SettingsSearchEntry(
            id = "piped_servers",
            title = "Piped / Invidious 公開サーバー一覧更新",
            subtitle = "最新の稼働中公開サーバーリストを再取得",
            categoryTitle = "検索と音楽ソース",
            targetPage = SettingsPage.SEARCH_SOURCES,
            keywords = listOf("piped", "invidious", "サーバー", "更新", "server"),
        ),
        SettingsSearchEntry(
            id = "api_keys",
            title = "API キー管理（YouTube / Jamendo）",
            subtitle = "端末ローカル専用保存（バックアップ非出力）",
            categoryTitle = "検索と音楽ソース",
            targetPage = SettingsPage.SEARCH_SOURCES,
            keywords = listOf("api", "キー", "youtube", "jamendo", "client_id", "key"),
        ),
        // Backup & Data
        SettingsSearchEntry(
            id = "backup_json",
            title = "Web 版互換 JSON バックアップ・復元",
            subtitle = "プレイリスト・お気に入り・履歴・設定を書き出し / 読み込み",
            categoryTitle = "バックアップとデータ",
            targetPage = SettingsPage.BACKUP_DATA,
            keywords = listOf("バックアップ", "エクスポート", "インポート", "復元", "json", "backup"),
        ),
        SettingsSearchEntry(
            id = "reset_settings",
            title = "設定をリセット",
            subtitle = "すべてのアプリ設定を既定値に戻す",
            categoryTitle = "バックアップとデータ",
            targetPage = SettingsPage.BACKUP_DATA,
            keywords = listOf("リセット", "初期化", "reset"),
        ),
        SettingsSearchEntry(
            id = "diagnostics_log",
            title = "診断ログの閲覧・コピー",
            subtitle = "直近 300 件の動作ログ・エラーログを確認",
            categoryTitle = "バックアップとデータ",
            targetPage = SettingsPage.DIAGNOSTICS_LOG,
            keywords = listOf("診断", "ログ", "エラー", "コピー", "log", "diagnostics"),
        ),
        // Notifications & System
        SettingsSearchEntry(
            id = "notifications_permission",
            title = "通知許可状態・OS 設定",
            subtitle = "メディア通知の許可確認とシステム設定リンク",
            categoryTitle = "通知とシステム",
            targetPage = SettingsPage.NOTIFICATIONS_SYSTEM,
            keywords = listOf("通知", "権限", "notification", "permission"),
        ),
        SettingsSearchEntry(
            id = "app_shortcuts",
            title = "ホーム画面ショートカット",
            subtitle = "アプリアイコン長押しのショートカット設定",
            categoryTitle = "通知とシステム",
            targetPage = SettingsPage.NOTIFICATIONS_SYSTEM,
            keywords = listOf("ショートカット", "app", "shortcuts", "長押し", "ホーム"),
        ),
        SettingsSearchEntry(
            id = "battery_optimization",
            title = "バックグラウンド再生・電池最適化",
            subtitle = "バックグラウンド停止を防ぐ省電力設定の案内",
            categoryTitle = "通知とシステム",
            targetPage = SettingsPage.NOTIFICATIONS_SYSTEM,
            keywords = listOf("電池", "バッテリー", "バックグラウンド", "最適化", "battery", "background"),
        ),
        // Updates & About
        SettingsSearchEntry(
            id = "github_updates",
            title = "ソフトウェアアップデート",
            subtitle = "最新リリースの確認・ダウンロード",
            categoryTitle = "アップデートと情報",
            targetPage = SettingsPage.UPDATES_ABOUT,
            keywords = listOf("アップデート", "更新", "github", "release", "バージョン", "update", "apk"),
        ),
        SettingsSearchEntry(
            id = "about_version",
            title = "バージョン情報",
            subtitle = "バージョン・パッケージ ID・ABI・API",
            categoryTitle = "アップデートと情報",
            targetPage = SettingsPage.UPDATES_ABOUT,
            keywords = listOf("情報", "バージョン", "about", "version", "info"),
        ),
        SettingsSearchEntry(
            id = "licenses",
            title = "オープンソースライセンス",
            subtitle = "GPL-3.0 / Apache-2.0 / MIT",
            categoryTitle = "アップデートと情報",
            targetPage = SettingsPage.LICENSES,
            keywords = listOf("ライセンス", "gpl", "apache", "mit", "notices", "third_party", "license"),
        ),
    )

    fun search(query: String): List<SettingsSearchEntry> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return entries.filter { entry ->
            val haystack = buildString {
                append(entry.title.lowercase())
                append(' ')
                append(entry.subtitle.lowercase())
                append(' ')
                append(entry.categoryTitle.lowercase())
                append(' ')
                append(entry.keywords.joinToString(" ") { it.lowercase() })
            }
            tokens.all { token -> haystack.contains(token) }
        }
    }
}
