package com.amiami.liquidmusic.data.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    NET("NET"),
    YT("YT"),
    WARN("WARN"),
    ERR("ERR"),
}

data class LogEntry(
    val timestampMs: Long,
    val level: LogLevel,
    val message: String,
) {
    fun format(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val time = TIME_FORMATTER.format(Instant.ofEpochMilli(timestampMs).atZone(zoneId))
        return "$time [${level.tag}] $message"
    }

    companion object {
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}

/**
 * Thread-safe diagnostic ring buffer capped at 300 entries, mirroring `DLOG` / `dlog()` in `legacy-web/app.js`.
 */
class DiagnosticsLogger(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(maxEntries)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun log(level: LogLevel, vararg parts: Any?) {
        val message = parts.joinToString(" ") { part ->
            when (part) {
                null -> "null"
                is Throwable -> buildString {
                    append(part::class.java.simpleName)
                    if (!part.message.isNullOrBlank()) {
                        append(": ")
                        append(part.message)
                    }
                }
                else -> part.toString()
            }
        }.trim()
        if (message.isEmpty()) return

        val entry = LogEntry(
            timestampMs = clock(),
            level = level,
            message = message,
        )
        synchronized(lock) {
            if (buffer.size >= maxEntries) {
                buffer.removeFirst()
            }
            buffer.addLast(entry)
            _entries.value = buffer.toList()
        }
    }

    fun info(vararg parts: Any?) = log(LogLevel.INFO, *parts)
    fun net(vararg parts: Any?) = log(LogLevel.NET, *parts)
    fun yt(vararg parts: Any?) = log(LogLevel.YT, *parts)
    fun warn(vararg parts: Any?) = log(LogLevel.WARN, *parts)
    fun error(vararg parts: Any?) = log(LogLevel.ERR, *parts)

    fun snapshot(): List<LogEntry> = _entries.value

    fun exportText(
        footer: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val lines = _entries.value.map { it.format(zoneId) }
        return buildString {
            append(lines.joinToString("\n"))
            if (!footer.isNullOrBlank()) {
                if (isNotEmpty()) append('\n')
                append(footer)
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 300
    }
}
