package io.github.tweeter042.alarmclock.feature.widgets.common

import android.os.Bundle

/**
 * A read-only view of intent extras. The intent parsers only see this interface, so they are plain
 * JVM code: the app passes [BundleExtras], tests pass [MapExtras].
 *
 * Exported entry points get extras from other apps (Google Assistant, Tasker, Samsung Routines, adb),
 * which send numbers as Int, Long or String and booleans as Boolean or "true". The typed readers
 * below accept all of those and return null for anything else, so a malformed extra never crashes.
 */
interface Extras {
    operator fun contains(key: String): Boolean

    /** The raw value, or null if absent or unreadable. */
    fun raw(key: String): Any?

    companion object {
        val None: Extras = MapExtras(emptyMap())
    }
}

/** [Extras] backed by a map (tests, previews). */
class MapExtras(private val values: Map<String, Any?>) : Extras {
    constructor(vararg pairs: Pair<String, Any?>) : this(pairs.toMap())

    override fun contains(key: String): Boolean = key in values

    override fun raw(key: String): Any? = values[key]
}

/** [Extras] backed by an intent's [Bundle]. A bundle that cannot be unparcelled behaves as empty. */
class BundleExtras(private val bundle: Bundle?) : Extras {
    override fun contains(key: String): Boolean = runCatching { bundle?.containsKey(key) == true }.getOrDefault(false)

    @Suppress("DEPRECATION") // Bundle.get is the only untyped reader; callers coerce the type themselves.
    override fun raw(key: String): Any? = runCatching { bundle?.get(key) }.getOrNull()
}

/** An integer from Int, Long, Short, Byte, a whole Float/Double or a decimal string. */
fun Extras.int(key: String): Int? = when (val value = raw(key)) {
    is Int -> value
    is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    is Short -> value.toInt()
    is Byte -> value.toInt()
    is Float -> value.takeIf { it.isFinite() && it == kotlin.math.floor(it) && it in Int.MIN_VALUE.toFloat()..Int.MAX_VALUE.toFloat() }?.toInt()
    is Double -> value.takeIf { it.isFinite() && it == kotlin.math.floor(it) && it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() }?.toInt()
    is String -> value.trim().toIntOrNull()
    else -> null
}

/** A long from any integer type or a decimal string. */
fun Extras.long(key: String): Long? = when (val value = raw(key)) {
    is Long -> value
    is Int -> value.toLong()
    is Short -> value.toLong()
    is Byte -> value.toLong()
    is Double -> value.takeIf { it.isFinite() && it == kotlin.math.floor(it) && it in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble() }?.toLong()
    is Float -> value.takeIf { it.isFinite() && it == kotlin.math.floor(it) }?.toLong()
    is String -> value.trim().toLongOrNull()
    else -> null
}

/** Text from a String/CharSequence (numbers are turned into their decimal text). */
fun Extras.string(key: String): String? = when (val value = raw(key)) {
    is String -> value
    is CharSequence -> value.toString()
    is Int, is Long, is Short, is Byte -> value.toString()
    else -> null
}

/** A boolean from Boolean, 0/1 or "true"/"false"/"yes"/"no"/"on"/"off" (any case). */
fun Extras.boolean(key: String): Boolean? = when (val value = raw(key)) {
    is Boolean -> value
    is Int -> when (value) {
        0 -> false
        1 -> true
        else -> null
    }
    is Long -> when (value) {
        0L -> false
        1L -> true
        else -> null
    }
    is String -> when (value.trim().lowercase()) {
        "true", "1", "yes", "on" -> true
        "false", "0", "no", "off" -> false
        else -> null
    }
    else -> null
}

/**
 * A list of integers from an `ArrayList<Integer>` (the platform's format for EXTRA_DAYS), an int
 * or long array, an array of numbers, or a comma/space separated string ("2,3,4"). Items that are
 * not integers are dropped; null if the extra has none of those shapes.
 */
fun Extras.intList(key: String): List<Int>? = when (val value = raw(key)) {
    is IntArray -> value.toList()
    is LongArray -> value.filter { it in Int.MIN_VALUE..Int.MAX_VALUE }.map { it.toInt() }
    is Collection<*> -> value.mapNotNull(::asInt)
    is Array<*> -> value.mapNotNull(::asInt)
    is String -> value.split(',', ' ', ';').mapNotNull { it.trim().takeIf(String::isNotEmpty)?.toIntOrNull() }
    is Int -> listOf(value)
    else -> null
}

private fun asInt(item: Any?): Int? = when (item) {
    is Int -> item
    is Long -> item.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    is Short -> item.toInt()
    is Byte -> item.toInt()
    is String -> item.trim().toIntOrNull()
    else -> null
}
