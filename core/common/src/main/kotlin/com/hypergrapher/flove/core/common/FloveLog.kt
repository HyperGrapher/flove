package com.hypergrapher.flove.core.common

import java.util.ArrayDeque

/**
 * The app's own small log: the last [CAPACITY] lines, kept in memory for the DevTools "Logs" screen. It never stores
 * message bodies, answers or personal data; callers pass event names, ids and result words only.
 */
object FloveLog {
    const val CAPACITY = 500

    private val lines = ArrayDeque<String>(CAPACITY)

    @Volatile
    private var clock: Clock = SystemClock

    fun d(
        tag: String,
        message: String,
    ) = add("D", tag, message)

    fun i(
        tag: String,
        message: String,
    ) = add("I", tag, message)

    fun w(
        tag: String,
        message: String,
    ) = add("W", tag, message)

    fun e(
        tag: String,
        message: String,
    ) = add("E", tag, message)

    /** The lines, oldest first. */
    fun snapshot(): List<String> = synchronized(lines) { lines.toList() }

    fun clear() = synchronized(lines) { lines.clear() }

    /** Tests set a fixed clock; the app keeps the system clock. */
    fun useClock(value: Clock) {
        clock = value
    }

    private fun add(
        level: String,
        tag: String,
        message: String,
    ) {
        val line = "${clock.now()} $level/$tag $message".take(MAX_LINE)
        synchronized(lines) {
            if (lines.size >= CAPACITY) lines.removeFirst()
            lines.addLast(line)
        }
    }

    private const val MAX_LINE = 300
}
