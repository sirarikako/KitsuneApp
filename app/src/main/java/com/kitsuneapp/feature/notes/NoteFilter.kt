package com.kitsuneapp.feature.notes

import com.kitsuneapp.data.*
import java.io.Serializable
import java.time.LocalDate

internal enum class NoteDue(val label: String) {
    ANY("不限"), NONE("无期限"), OVERDUE("超期"), TODAY("今日"), SOON("7 日内"), CUSTOM("指定区间"),
}

internal const val UNCATEGORIZED_NOTE = ""

internal sealed interface NoteCategoryFilter : Serializable {
    data object Default : NoteCategoryFilter
    data object All : NoteCategoryFilter
    data class Selected(val ids: Set<String>) : NoteCategoryFilter

    fun selection(defaults: Set<String>, options: Set<String>): Set<String> = when (this) {
        Default -> defaults
        All -> options
        is Selected -> ids.intersect(options)
    }
}

internal fun defaultNoteCategories(categories: List<NoteCategory>): Set<String> =
    categories.filterNot { it.defaultHidden }.mapTo(linkedSetOf(UNCATEGORIZED_NOTE)) { it.id }

internal fun allNoteCategories(categories: List<NoteCategory>): Set<String> =
    categories.mapTo(linkedSetOf(UNCATEGORIZED_NOTE)) { it.id }

internal data class NoteFilter(
    val query: String = "",
    val recordedFrom: String = "",
    val recordedTo: String = "",
    val due: NoteDue = NoteDue.ANY,
    val dueFrom: String = "",
    val dueTo: String = "",
    val categories: NoteCategoryFilter = NoteCategoryFilter.Default,
    val authors: Set<String>? = null,
    val statuses: Set<NoteStatus>? = null,
    val pinned: Boolean = false,
) : Serializable {
    fun hasConditions(defaults: Set<String>, options: Set<String>): Boolean =
        categories.selection(defaults, options) != defaults ||
            copy(query = "", categories = NoteCategoryFilter.Default) != NoteFilter()

    fun validIn(records: Records) = copy(
        categories = if (categories is NoteCategoryFilter.Selected) {
            NoteCategoryFilter.Selected(categories.ids.intersect(allNoteCategories(records.noteCategories)))
        } else categories,
        authors = authors.pruned(records.noteAuthors.map { it.id }),
    )

    fun withCompatibleStatuses(options: Set<NoteStatus>) = copy(
        statuses = statuses?.takeIf { selected -> selected.isEmpty() || selected.any { it in options } },
    )

    fun withCompatibleDeadline(range: NoteRange): NoteFilter =
        if (due == NoteDue.OVERDUE && !range.allowsOverdue) copy(due = NoteDue.ANY, dueFrom = "", dueTo = "") else this

    fun forRange(range: NoteRange, showCompleted: Boolean, fromHome: Boolean): NoteFilter {
        val compatible = withCompatibleStatuses(noteStatusesInRange(range, showCompleted))
        return if (fromHome) {
            compatible.copy(due = NoteDue.ANY, dueFrom = "", dueTo = "")
        } else compatible.withCompatibleDeadline(range)
    }

    fun matches(note: NoteRecord, today: LocalDate, defaultCategories: Set<String>): Boolean {
        val category = note.categoryId.orEmpty()
        val categoryMatches = when (categories) {
            NoteCategoryFilter.Default -> category in defaultCategories
            NoteCategoryFilter.All -> true
            is NoteCategoryFilter.Selected -> category in categories.ids
        }
        val keyword = query.trim()
        return (keyword.isEmpty() || note.title.contains(keyword, ignoreCase = true) ||
            note.content.contains(keyword, ignoreCase = true)) &&
            note.recordedDate.within(recordedFrom, recordedTo) &&
            categoryMatches &&
            (authors == null || note.authorId in authors) &&
            (statuses == null || note.status in statuses) && (!pinned || note.pinned) &&
            when (due) {
                NoteDue.ANY -> true
                NoteDue.NONE -> note.dueDate == null
                NoteDue.OVERDUE -> note.overdue(today)
                NoteDue.TODAY -> note.dueDate == today.toString()
                NoteDue.SOON -> note.dueSoon(today)
                NoteDue.CUSTOM -> note.dueDate?.within(dueFrom, dueTo) == true
            }
    }
}

private fun Set<String>?.pruned(options: List<String>): Set<String>? =
    if (this.isNullOrEmpty()) this else intersect(options.toSet()).takeIf { it.isNotEmpty() }

internal fun <T> toggleNoteFilter(selected: Set<T>?, options: Set<T>, value: T): Set<T>? {
    val current = selected ?: options
    val next = if (value in current) current - value else current + value
    return next.takeUnless { it == options }
}

private fun String.within(from: String, to: String): Boolean =
    (from.isEmpty() || this >= from) && (to.isEmpty() || this <= to)

internal fun NoteRecord.inRange(range: NoteRange, showCompleted: Boolean) = status.inRange(range, showCompleted)

internal val NoteRange.allowsOverdue: Boolean
    get() = this == NoteRange.ALL || this == NoteRange.PENDING

internal fun noteStatusesInRange(range: NoteRange, showCompleted: Boolean): Set<NoteStatus> =
    NoteStatus.entries.filterTo(linkedSetOf()) { it.inRange(range, showCompleted) }

private fun NoteStatus.inRange(range: NoteRange, showCompleted: Boolean) = when (range) {
    NoteRange.ALL -> showCompleted || this != NoteStatus.DONE
    NoteRange.PENDING -> pending
    NoteRange.MEMOS -> this == NoteStatus.NOTE
    NoteRange.DONE -> this == NoteStatus.DONE
}

internal fun NoteRecord.overdue(today: LocalDate): Boolean =
    status.pending && dueDate != null && LocalDate.parse(dueDate) < today

internal fun NoteRecord.dueSoon(today: LocalDate): Boolean =
    dueDate != null && LocalDate.parse(dueDate) in today..today.plusDays(6)

private val recordedOrder = compareByDescending<NoteRecord> { it.recordedDate }.thenByDescending { it.recordedTime }
private val dueOrder = compareBy<NoteRecord> { it.dueDate == null }.thenBy { it.dueDate }

internal fun noteOrder(sort: NoteSort, today: LocalDate): Comparator<NoteRecord> {
    val order = when (sort) {
        NoteSort.RECORDED -> recordedOrder
        NoteSort.DUE -> dueOrder.then(recordedOrder)
        NoteSort.UPDATED -> compareByDescending<NoteRecord> { it.updatedAt }.then(recordedOrder)
        NoteSort.PRIORITY -> compareByDescending<NoteRecord> { it.pinned }.thenBy {
            when {
                it.overdue(today) -> 0
                it.status.pending && it.dueDate != null -> 1
                it.status.pending -> 2
                it.status == NoteStatus.NOTE -> 3
                else -> 4
            }
        }.thenBy { it.dueDate.takeIf { _ -> it.status.pending && !it.overdue(today) } }.then(recordedOrder)
    }
    return order.thenBy { it.id }
}

internal val NoteRecord.displayTitle: String
    get() = title.ifBlank { content.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty() }

internal val NoteRecord.summary: String
    get() {
        val lines = content.lineSequence().map(String::trim).filter(String::isNotEmpty)
        return (if (lines.firstOrNull() == displayTitle.trim()) lines.drop(1) else lines).joinToString(" ")
    }

internal fun formatNoteDate(date: String, today: LocalDate): String =
    if (date.length >= 10 && date.startsWith("${today.year}-")) date.drop(5) else date

