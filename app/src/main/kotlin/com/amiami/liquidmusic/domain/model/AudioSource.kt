package com.amiami.liquidmusic.domain.model

/**
 * Audio source identifier matching `legacy-web/app.js` track `src` values.
 */
enum class AudioSource(val wireValue: String) {
    YOUTUBE("youtube"),
    AUDIUS("audius"),
    ITUNES("itunes"),
    INTERNET_ARCHIVE("archive"),
    WIKIMEDIA_COMMONS("commons"),
    JAMENDO("jamendo"),
    URL("url"),
    UPLOAD("upload"),
    ;

    companion object {
        private val byWireValue = entries.associateBy { it.wireValue }

        fun fromWireValue(value: String?): AudioSource =
            byWireValue[value?.lowercase()] ?: URL

        /** Sources permitted in Web backup JSON (`cleanBackup` `SRCS`). */
        val backupRemoteWireValues: Set<String> = setOf(
            ITUNES.wireValue,
            YOUTUBE.wireValue,
            AUDIUS.wireValue,
            INTERNET_ARCHIVE.wireValue,
            WIKIMEDIA_COMMONS.wireValue,
            JAMENDO.wireValue,
            URL.wireValue,
        )
    }
}

/**
 * Search source tab selector matching `legacy-web/app.js` `S.src`.
 */
enum class SearchSource(val wireValue: String) {
    YOUTUBE("youtube"),
    AUDIUS("audius"),
    INTERNET_ARCHIVE("archive"),
    WIKIMEDIA_COMMONS("commons"),
    JAMENDO("jamendo"),
    ITUNES("itunes"),
    LIBRARY("lib"),
    ;

    val isOnline: Boolean
        get() = this != LIBRARY

    companion object {
        private val byWireValue = entries.associateBy { it.wireValue }

        fun fromWireValue(value: String?): SearchSource =
            byWireValue[value?.lowercase()] ?: YOUTUBE
    }
}
