package com.amiami.liquidmusic.domain.model

/**
 * Playlist or playlist folder, matching `playlists` items in `legacy-web/app.js`.
 */
data class Playlist(
    val id: String,
    val name: String,
    val isFolder: Boolean = false,
    val parentFolderId: String? = null,
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/**
 * Sidebar pinned destination (`{ r, name }` in `legacy-web/app.js`).
 */
data class PinItem(
    val route: String,
    val name: String,
    val position: Int = 0,
)
