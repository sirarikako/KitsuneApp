package com.kitsuneapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kitsuneapp.data.DataState
import com.kitsuneapp.data.MealMethod
import com.kitsuneapp.data.MealRecord
import com.kitsuneapp.data.MealSlot
import com.kitsuneapp.data.Records
import com.kitsuneapp.data.ThemePreferences
import com.kitsuneapp.feature.meals.MealFilter
import com.kitsuneapp.feature.meals.MealsPage
import com.kitsuneapp.ui.KitsuneTheme
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MealsLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun compactCardsFitThreeMealsAtDefaultSize() = checkCards(fontScale = 1f, dark = false)

    @Test
    fun compactCardsKeepEqualHeightsWithLargeText() = checkCards(fontScale = 2f, dark = true)

    @Test
    fun midnightMovesTodayMarkerAndShortcutReturnsToTodayOnNarrowScreen() {
        val monday = LocalDate.of(2026, 11, 30)
        val tuesday = monday.plusDays(1)
        val timestamp = "2026-12-01T09:00:00Z"
        val meal = MealRecord("breakfast", tuesday.toString(), MealSlot.BREAKFAST, false,
            null, "今天的早餐", "", timestamp, timestamp)
        val theme = ThemePreferences()
        val records = Records(
            DataState(installationId = "device", datasetId = "dataset", arrayElements = 0), theme,
            emptyList(), emptyList(), listOf(meal), emptyMap(), emptyList(), emptyList(),
        )
        val selected = mutableStateOf(monday.toString())
        val today = mutableStateOf(monday)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                KitsuneTheme(theme, forceDark = true) {
                    Box(Modifier.width(320.dp)) {
                        val month = MealFilter.forMonth(YearMonth.from(today.value))
                        MealsPage(
                            records = records,
                            date = selected.value,
                            today = today.value,
                            tab = 0,
                            selectTab = {},
                            onDateChange = { selected.value = it },
                            filter = null,
                            statsFilter = month,
                            currentMonth = month,
                            updateFilter = {},
                            updateStatsFilter = {},
                            selectStatsMonth = {},
                            openMeal = { _, _, _ -> },
                            openExisting = {},
                        )
                    }
                }
            }
        }

        val shortcut = compose.onNodeWithTag("meal-go-today")
        val dateControl = compose.onNodeWithContentDescription("用餐日期")
        compose.onNodeWithContentDescription("11 月 30 日，今天").assertIsSelected()
        shortcut.assertIsDisplayed().assertIsNotEnabled()
        val shortcutBounds = shortcut.getUnclippedBoundsInRoot()
        val dateBounds = dateControl.getUnclippedBoundsInRoot()

        compose.runOnIdle { today.value = tuesday }
        compose.onNodeWithContentDescription("11 月 30 日，星期一").assertIsSelected()
        val todayDescription = hasContentDescription("12 月 1 日，今天")
        val todayCell = compose.onNode(todayDescription)
        val todayLabel = compose.onNode(hasText("今天") and hasAnyAncestor(todayDescription), useUnmergedTree = true)
        todayCell.assertIsDisplayed().assertIsNotSelected()
        todayLabel.assertIsDisplayed()
        shortcut.assertIsEnabled().performClick()

        todayCell.assertIsSelected()
        todayLabel.assertIsDisplayed()
        shortcut.assertIsNotEnabled()
        assertEquals(shortcutBounds, shortcut.getUnclippedBoundsInRoot())
        assertEquals(dateBounds, dateControl.getUnclippedBoundsInRoot())
        assertSingleLine(tuesday.toString(), requireFit = true)
        compose.onNodeWithText("今天的早餐").assertIsDisplayed()
    }

    private fun checkCards(fontScale: Float, dark: Boolean) {
        val date = LocalDate.of(2026, 11, 24)
        val timestamp = "2026-11-24T12:00:00Z"
        val methodName = "适用于测试的很长的自定义用餐方式标签".repeat(3)
        val method = MealMethod("method", methodName, methodName, 0, false, false, timestamp, timestamp)
        val dish = "这是包含很长的菜名的用餐记录".repeat(5)
        val note = "这是导入的旧备注\n下一行".repeat(5)
        val breakfast = MealRecord("breakfast", date.toString(), MealSlot.BREAKFAST, true,
            method.id, "$dish\n多行菜品", note, timestamp, timestamp)
        val lunch = MealRecord("lunch", date.toString(), MealSlot.LUNCH, false,
            null, "", "", timestamp, timestamp)
        val theme = ThemePreferences()
        val records = Records(
            DataState(installationId = "device", datasetId = "dataset", arrayElements = 0), theme,
            listOf(method), emptyList(), listOf(breakfast, lunch), emptyMap(), emptyList(), emptyList(),
        )
        val filter = mutableStateOf<MealFilter?>(null)
        val month = MealFilter.forMonth(YearMonth.from(date))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                KitsuneTheme(theme, forceDark = dark) {
                    Box(Modifier.width(320.dp).heightIn(max = 540.dp).testTag("meals-viewport")) {
                        MealsPage(
                            records, date.toString(), date, 0, {}, {}, filter.value, month, month,
                            updateFilter = { filter.value = it }, updateStatsFilter = {}, selectStatsMonth = {},
                            openMeal = { _, _, _ -> }, openExisting = {},
                        )
                    }
                }
            }
        }
        fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        fun heightPx(text: String): Int {
            val card = bounds(text)
            return with(compose.density) { (card.bottom - card.top).roundToPx() }
        }
        fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

        val breakfastHeight = heightPx("早餐")
        assertEquals(breakfastHeight, heightPx("午餐"))
        if (fontScale == 1f) {
            val viewport = compose.onNodeWithTag("meals-viewport").getUnclippedBoundsInRoot()
            assertTrue(bounds("晚餐").bottom <= viewport.bottom)
        }
        scrollTo("晚餐")
        assertEquals(breakfastHeight, heightPx("晚餐"))
        scrollTo("早餐")
        assertSingleLine(methodName, truncated = true)
        val dailySummary = "$dish 多行菜品 · 备注：${note.replace('\n', ' ')}"
        assertSingleLine(dailySummary, truncated = true)

        compose.runOnIdle { filter.value = MealFilter() }
        val dishes = "$dish 多行菜品"
        assertEquals(heightPx(dishes), heightPx("未填写菜品"))
        assertSingleLine(dishes, truncated = true)
        assertSingleLine("${date} · 早餐")
        assertSingleLine(methodName, truncated = true)
        assertSingleLine("计划在家：是 · 备注：${note.replace('\n', ' ')}", truncated = true)
    }

    private fun assertSingleLine(text: String, truncated: Boolean = false, requireFit: Boolean = false) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        if (truncated) assertTrue(layout.isLineEllipsized(0))
        if (requireFit) assertTrue(!layout.hasVisualOverflow)
    }
}
