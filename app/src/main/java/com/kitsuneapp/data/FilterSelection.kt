package com.kitsuneapp.data

/** Null represents all options. An empty selection explicitly excludes every record. */
internal fun <T> toggleFilterSelection(selected: Set<T>?, options: Set<T>, value: T): Set<T>? {
    val current = selected ?: options
    val next = if (value in current) current - value else current + value
    return next.takeUnless { it.isNotEmpty() && it == options }
}
