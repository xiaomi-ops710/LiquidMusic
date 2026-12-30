package com.amiami.liquidmusic.system

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.amiami.liquidmusic.MainActivity
import com.amiami.liquidmusic.R
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.domain.model.PinItem

data class ShortcutLaunchRequest(
    val routeKey: String? = null,
    val playPersonalMix: Boolean = false,
)

/**
 * Manages Android App Shortcuts (static `res/xml/shortcuts.xml` + dynamic pinned shortcuts)
 * and parses incoming shortcut intents for [MainActivity].
 */
object AppShortcutsManager {
    const val ACTION_OPEN_SHORTCUT = "com.amiami.liquidmusic.action.OPEN_SHORTCUT"
    const val EXTRA_ROUTE_KEY = "com.amiami.liquidmusic.extra.ROUTE_KEY"
    const val EXTRA_PLAY_MIX = "com.amiami.liquidmusic.extra.PLAY_MIX"

    private const val DYNAMIC_ID_PERSONAL_MIX = "dyn_personal_mix"
    private const val DYNAMIC_PREFIX_PIN = "dyn_pin_"

    fun parseLaunchIntent(intent: Intent?): ShortcutLaunchRequest? {
        if (intent == null) return null
        val playMix = intent.getBooleanExtra(EXTRA_PLAY_MIX, false)
        val routeKey = intent.getStringExtra(EXTRA_ROUTE_KEY)?.takeIf { it.isNotBlank() }
        if (!playMix && routeKey == null) return null
        return ShortcutLaunchRequest(routeKey = routeKey, playPersonalMix = playMix)
    }

    fun syncDynamicShortcuts(
        context: Context,
        enabled: Boolean,
        pins: List<PinItem>,
        logger: DiagnosticsLogger? = null,
    ) {
        runCatching {
            if (!enabled) {
                ShortcutManagerCompat.removeAllDynamicShortcuts(context)
                return
            }

            val shortcuts = buildList {
                // 1. Personal Mix playback shortcut
                val mixIntent = Intent(context, MainActivity::class.java).apply {
                    action = ACTION_OPEN_SHORTCUT
                    putExtra(EXTRA_PLAY_MIX, true)
                }
                add(
                    ShortcutInfoCompat.Builder(context, DYNAMIC_ID_PERSONAL_MIX)
                        .setShortLabel("マイステーション")
                        .setLongLabel("マイステーションを再生")
                        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_mix))
                        .setIntent(mixIntent)
                        .build(),
                )

                // 2. Top pinned playlist/library items (up to 2 dynamic slots to stay within launcher limits)
                pins.take(2).forEachIndexed { idx, pin ->
                    val intent = Intent(context, MainActivity::class.java).apply {
                        action = ACTION_OPEN_SHORTCUT
                        putExtra(EXTRA_ROUTE_KEY, pin.route)
                    }
                    val safeLabel = pin.name.ifBlank { "ピン留め ${idx + 1}" }.take(20)
                    add(
                        ShortcutInfoCompat.Builder(context, "$DYNAMIC_PREFIX_PIN$idx")
                            .setShortLabel(safeLabel)
                            .setLongLabel(safeLabel)
                            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_library))
                            .setIntent(intent)
                            .build(),
                    )
                }
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }.onFailure { err ->
            logger?.warn("Failed to sync dynamic App Shortcuts", err)
        }
    }
}
