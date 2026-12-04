package com.kitsuneapp.feature.meals

import java.io.Serializable

internal data class MealDaySelection(
    val date: String,
    private val observedDay: String = date,
    private val resetPending: Boolean = false,
    private val viewingRecordDay: Boolean = false,
) : Serializable {
    fun observe(today: String, enteringDaily: Boolean): MealDaySelection {
        val needsReset = resetPending || observedDay != today
        return if (enteringDaily) {
            copy(
                date = if (needsReset && !viewingRecordDay) today else date,
                observedDay = today,
                resetPending = false,
                viewingRecordDay = false,
            )
        } else copy(observedDay = today, resetPending = needsReset)
    }

    fun viewRecordDay(date: String) = copy(date = date, viewingRecordDay = true)
}
