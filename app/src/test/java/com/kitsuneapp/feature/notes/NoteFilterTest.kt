package com.kitsuneapp.feature.notes

import com.kitsuneapp.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NoteFilterTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val uncategorized = setOf(UNCATEGORIZED_NOTE)
    private val stamp = "2026-11-29T04:00:00.000Z"
    private fun note(id: String, due: String? = null, status: NoteStatus = NoteStatus.TODO, pinned: Boolean = false,
                     date: String = "2026-11-29", time: String = "12:00") =
        NoteRecord(id, date, time, due, "author", null, "", "\n 标题 \n第二行", status, pinned,
            stamp.takeIf { status == NoteStatus.DONE }, stamp, stamp)

    @Test
    fun dueFiltersAreInclusiveAndRollOverWithBusinessDate() {
        val overdue = NoteFilter(due = NoteDue.OVERDUE)
        val todayOnly = NoteFilter(due = NoteDue.TODAY)
        val soon = NoteFilter(due = NoteDue.SOON)
        val dueToday = note("a", today.toString())
        assertTrue(todayOnly.matches(dueToday, today, uncategorized))
        assertFalse(overdue.matches(dueToday, today, uncategorized))
        assertTrue(overdue.matches(dueToday, today.plusDays(1), uncategorized))
        assertTrue(soon.matches(dueToday, today, uncategorized))
        assertFalse(soon.matches(dueToday, today.plusDays(1), uncategorized))
        assertTrue(soon.matches(note("b", today.plusDays(6).toString()), today, uncategorized))
        assertFalse(soon.matches(note("c", today.plusDays(7).toString()), today, uncategorized))
        for (status in listOf(NoteStatus.NOTE, NoteStatus.DONE)) {
            assertFalse(overdue.matches(note("d", today.minusDays(1).toString(), status), today, uncategorized))
        }
        assertTrue(NoteFilter(due = NoteDue.NONE).matches(note("e"), today, uncategorized))
        assertTrue(NoteFilter(due = NoteDue.CUSTOM, dueFrom = today.toString(), dueTo = today.toString()).matches(dueToday, today, uncategorized))
    }

    @Test
    fun handlesAllNoneAndPrunedSelectionDistinctly() {
        val options = setOf("author", "archived")
        val one = toggleFilterSelection(null, options, "archived")
        assertEquals(setOf("author"), one)
        val none = toggleFilterSelection(one, options, "author")
        assertEquals(emptySet<String>(), none)
        assertFalse(NoteFilter(authors = none).matches(note("a"), today, uncategorized))
        assertNull(toggleFilterSelection(toggleFilterSelection(none, options, "archived"), options, "author"))
        val records = Records(DataState(installationId = "device", datasetId = "data", arrayElements = 0),
            ThemePreferences(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(),
            noteAuthors = listOf(NoteAuthor("author", "本人", "本人", 0, false, stamp, stamp)))
        assertEquals(setOf("author"), NoteFilter(authors = options).validIn(records).authors)
        assertNull(NoteFilter(authors = setOf("deleted")).validIn(records).authors)
        assertEquals(emptySet<String>(), NoteFilter(authors = emptySet()).validIn(records).authors)
        assertTrue(NoteFilter(query = "第二", categories = NoteCategoryFilter.Selected(uncategorized)).matches(note("a"), today, uncategorized))
    }

    @Test
    fun defaultAllAndNoneStayDistinctWhenEveryNamedCategoryIsHidden() {
        val category = NoteCategory("hidden", "隐藏", "隐藏", 0, false, stamp, stamp, defaultHidden = true)
        val definitions = listOf(category)
        val hidden = note("pinned", pinned = true).copy(categoryId = category.id)
        val unclassified = note("uncategorized")
        val defaults = defaultNoteCategories(definitions)
        val options = allNoteCategories(definitions)
        val defaultFilter = NoteFilter()
        val all = NoteFilter(categories = NoteCategoryFilter.All)
        val none = NoteFilter(categories = NoteCategoryFilter.Selected(emptySet()))

        assertEquals(uncategorized, defaults)
        assertTrue(defaultFilter.matches(unclassified, today, defaults))
        assertFalse(defaultFilter.matches(hidden, today, defaults))
        assertTrue(all.matches(hidden, today, defaults))
        assertFalse(none.matches(hidden, today, defaults))
        assertFalse(none.matches(unclassified, today, defaults))
        assertFalse(defaultFilter.hasConditions(defaults, options))
        assertTrue(all.hasConditions(defaults, options))
        assertTrue(none.hasConditions(defaults, options))

        val searched = NoteFilter(query = "第二")
        assertFalse(searched.matches(hidden, today, defaults))
        assertTrue(searched.copy(categories = NoteCategoryFilter.Selected(setOf(category.id))).matches(hidden, today, defaults))
        assertFalse(searched.copy(query = "找不到", categories = NoteCategoryFilter.All).matches(hidden, today, defaults))

        val updatedDefaults = defaultNoteCategories(listOf(category.copy(defaultHidden = false)))
        assertTrue(defaultFilter.matches(hidden, today, updatedDefaults))
        assertFalse(all.hasConditions(updatedDefaults, options))
        assertTrue(all.matches(hidden, today, defaults))
        assertFalse(none.matches(hidden, today, updatedDefaults))
    }

    @Test
    fun statusOptionsMatchShortcutAndCompletedVisibility() {
        val pending = setOf(NoteStatus.TODO, NoteStatus.IN_PROGRESS, NoteStatus.ON_HOLD)
        for (showCompleted in listOf(false, true)) {
            assertEquals(pending, noteStatusesInRange(NoteRange.PENDING, showCompleted))
            assertEquals(setOf(NoteStatus.NOTE), noteStatusesInRange(NoteRange.MEMOS, showCompleted))
            assertEquals(setOf(NoteStatus.DONE), noteStatusesInRange(NoteRange.DONE, showCompleted))
        }
        val all = NoteStatus.entries.toSet()
        assertEquals(all - NoteStatus.DONE, noteStatusesInRange(NoteRange.ALL, false))
        assertEquals(all, noteStatusesInRange(NoteRange.ALL, true))
    }

    @Test
    fun scopedStatusSelectionPreservesAllAndNone() {
        val filter = NoteFilter(query = "正文", authors = setOf("author"), pinned = true)
        val options = noteStatusesInRange(NoteRange.MEMOS, false)
        val none = toggleFilterSelection(null, options, NoteStatus.NOTE)
        assertEquals(emptySet<NoteStatus>(), none)
        val excluded = filter.copy(statuses = none)
        assertFalse(excluded.matches(note("memo", status = NoteStatus.NOTE, pinned = true), today, uncategorized))
        assertEquals(excluded, excluded.forRange(NoteRange.DONE, false, false))
        assertNull(toggleFilterSelection(none, options, NoteStatus.NOTE))
        assertEquals(filter, filter.copy(statuses = setOf(NoteStatus.DONE))
            .withCompatibleStatuses(noteStatusesInRange(NoteRange.ALL, false)))
    }

    @Test
    fun changingRangeClearsConflictsAndPreservesOtherConditions() {
        val filter = NoteFilter(query = "正文", authors = setOf("author"), pinned = true,
            statuses = setOf(NoteStatus.TODO), due = NoteDue.CUSTOM, dueFrom = "2026-11-01")
        assertEquals(filter.copy(statuses = null), filter.forRange(NoteRange.DONE, false, false))
        assertEquals(filter, filter.forRange(NoteRange.PENDING, false, false))
        val mixed = filter.copy(statuses = setOf(NoteStatus.TODO, NoteStatus.DONE))
        assertEquals(mixed, mixed.forRange(NoteRange.DONE, false, false))
        val done = filter.copy(statuses = setOf(NoteStatus.DONE))
        assertEquals(done.copy(statuses = null), done.forRange(NoteRange.ALL, false, false))
        assertEquals(done, done.forRange(NoteRange.ALL, true, false))
    }

    @Test
    fun changingRangeDropsHomeDeadlinesAndOverdueConflicts() {
        for (due in listOf(NoteDue.OVERDUE, NoteDue.SOON)) {
            val filter = NoteFilter(query = "正文", due = due)
            assertEquals(NoteFilter(query = "正文"), filter.forRange(NoteRange.ALL, false, true))
            assertEquals(filter, filter.forRange(NoteRange.ALL, false, false))
        }
        val overdue = NoteFilter(due = NoteDue.OVERDUE)
        assertEquals(NoteFilter(), overdue.forRange(NoteRange.DONE, false, false))
        assertEquals(NoteFilter(), overdue.forRange(NoteRange.MEMOS, false, false))
        val pinned = overdue.copy(query = "书", pinned = true)
        assertEquals(pinned.copy(due = NoteDue.ANY), pinned.forRange(NoteRange.DONE, true, false))
        assertEquals(pinned, pinned.forRange(NoteRange.ALL, true, false))
        assertEquals(pinned.copy(due = NoteDue.CUSTOM), pinned.copy(due = NoteDue.CUSTOM).withCompatibleDeadline(NoteRange.MEMOS))
    }

    @Test
    fun sortsWithinStatusGroupsAndKeepsCompletedRangeAvailable() {
        val notes = listOf(
            note("done", "2026-11-28", NoteStatus.DONE),
            note("memo", "2026-11-28", NoteStatus.NOTE),
            note("c", "2026-12-01"),
            note("a", "2026-11-30"),
            note("b", "2026-11-30"),
            note("late-old", "2026-11-23", date = "2026-11-20"),
            note("late-new", "2026-11-26"),
            note("no-due"),
            note("pinned", pinned = true),
        )
        assertEquals(listOf("pinned", "late-new", "late-old", "a", "b", "c", "no-due", "memo", "done"),
            notes.sortedWith(noteOrder(NoteSort.PRIORITY, today)).map { it.id })
        assertEquals(listOf("no-due", "pinned"), notes.sortedWith(noteOrder(NoteSort.DUE, today)).takeLast(2).map { it.id })
        val done = notes.first()
        assertFalse(done.inRange(NoteRange.ALL, false))
        assertTrue(done.inRange(NoteRange.ALL, true))
        assertTrue(done.inRange(NoteRange.DONE, false))
        assertEquals("标题", done.displayTitle)
        assertEquals("第二行", done.summary)
    }

    @Test
    fun formatsSameYearDatesAsMonthDayAndKeepsCrossYear() {
        assertEquals("11-29", formatNoteDate("2026-11-29", today))
        assertEquals("01-05", formatNoteDate("2026-01-05", today))
        assertEquals("2025-12-31", formatNoteDate("2025-12-31", today))
        assertEquals("2027-01-01", formatNoteDate("2027-01-01", today))
    }
}
