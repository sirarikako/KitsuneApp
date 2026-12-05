package com.kitsuneapp.feature.meals

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class MealDaySelectionTest {
    private val monthEnd = "2026-11-30"
    private val nextMonth = "2026-12-01"
    private val past = "2026-11-20"
    private val future = "2026-12-06"

    @Test
    fun coldStartAndSameDayReturns() {
        val start = MealDaySelection(monthEnd).observe(monthEnd, enteringDaily = true)
        assertEquals(monthEnd, start.date)
        val history = start.copy(date = past)
        assertEquals(history, history.observe(monthEnd, enteringDaily = false))
        assertEquals(history, history.observe(monthEnd, enteringDaily = true))
    }

    @Test
    fun backgroundResumeAcrossMonthResetsEvenWithAFutureSelection() {
        val before = MealDaySelection(monthEnd).copy(date = future)
        assertEquals(nextMonth, before.observe(nextMonth, enteringDaily = true).date)
    }

    @Test
    fun foregroundMidnightKeepsSelectionUntilNextReturnAndOnlyResetsOnce() {
        val before = MealDaySelection(monthEnd).copy(date = past)
        val midnight = before.observe(nextMonth, enteringDaily = false)
        assertEquals(past, midnight.date)
        val returned = midnight.observe(nextMonth, enteringDaily = true)
        assertEquals(nextMonth, returned.date)

        val laterSelection = returned.copy(date = future)
        assertEquals(laterSelection, laterSelection.observe(nextMonth, enteringDaily = true))
        assertEquals("2026-12-02", laterSelection.observe("2026-12-02", enteringDaily = true).date)
    }

    @Test
    fun filterAndStatsLeaveResetPendingThroughStateRestoration() {
        val filtered = MealDaySelection(monthEnd).copy(date = past).observe(nextMonth, enteringDaily = false)
        val stats = restored(filtered).observe(nextMonth, enteringDaily = false)
        assertEquals(past, stats.date)
        val daily = stats.observe(nextMonth, enteringDaily = true)
        assertEquals(nextMonth, daily.date)

        val history = restored(daily.copy(date = past))
        assertEquals(history, history.observe(nextMonth, enteringDaily = true))
    }

    @Test
    fun viewRecordDayTakesPriorityAndHandlesPendingReset() {
        val before = MealDaySelection(monthEnd)
        val viewingDay = before.observe(nextMonth, enteringDaily = false).viewRecordDay(past)
        assertEquals(past, viewingDay.date)
        val returned = restored(viewingDay).observe(nextMonth, enteringDaily = true)
        assertEquals(past, returned.date)
        assertEquals(returned, returned.observe(nextMonth, enteringDaily = true))
    }

    private fun restored(selection: MealDaySelection): MealDaySelection {
        val bytes = ByteArrayOutputStream()
        ObjectOutputStream(bytes).use { it.writeObject(selection) }
        return ObjectInputStream(ByteArrayInputStream(bytes.toByteArray())).use { it.readObject() as MealDaySelection }
    }
}
