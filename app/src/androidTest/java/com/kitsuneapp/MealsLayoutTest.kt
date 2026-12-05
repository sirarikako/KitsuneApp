package com.kitsuneapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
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
import kotlin.math.abs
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
    fun todayDotMovesAtMidnightInLightTheme() = checkTodayDot(fontScale = 1f, dark = false)

    @Test
    fun todayDotMovesAtMidnightInDarkThemeWithLargeText() = checkTodayDot(fontScale = 2f, dark = true)

    private fun checkTodayDot(fontScale: Float, dark: Boolean) {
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
        var colors = lightColorScheme()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                KitsuneTheme(theme, forceDark = dark) {
                    colors = MaterialTheme.colorScheme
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

        fun dayLabel(date: LocalDate, isToday: Boolean = false): String {
            val weekday = "一二三四五六日"[date.dayOfWeek.value - 1]
            val label = "${date.monthValue} 月 ${date.dayOfMonth} 日，星期$weekday"
            return if (isToday) "$label，今天" else label
        }
        fun cell(date: LocalDate, isToday: Boolean = false) =
            compose.onNodeWithContentDescription(dayLabel(date, isToday))

        fun assertDot(node: SemanticsNodeInteraction, expected: Color? = null, selected: Boolean = false) {
            val image = node.captureToImage().asAndroidBitmap()
            val centerX = image.width / 2
            val dotY = (image.height - with(compose.density) { 2.5.dp.toPx() }).toInt()
            val background = image.getPixel(centerX + with(compose.density) { 5.dp.roundToPx() }, dotY)
            val dot = image.getPixel(centerX, dotY)
            assertEquals(expected?.toArgb() ?: background, dot)
            if (selected) assertEquals(colors.primaryContainer.toArgb(), background)
            if (expected != null) {
                val lighter = maxOf(Color(dot).luminance(), Color(background).luminance())
                val darker = minOf(Color(dot).luminance(), Color(background).luminance())
                assertTrue((lighter + 0.05f) / (darker + 0.05f) >= 3f)
            }
        }

        val dateControl = compose.onNodeWithContentDescription("用餐日期")
        val filterControl = compose.onNodeWithContentDescription("筛选用餐")
        val week = compose.onNodeWithTag("meal-week")
        val dateBounds = dateControl.getUnclippedBoundsInRoot()
        val weekBounds = week.getUnclippedBoundsInRoot()
        val mondayBounds = cell(monday, isToday = true).assertIsSelected().getUnclippedBoundsInRoot()
        val tuesdayBounds = cell(tuesday).assertIsNotSelected().getUnclippedBoundsInRoot()
        val dateToFilterGap = filterControl.getUnclippedBoundsInRoot().left - dateBounds.right
        assertTrue(abs((dateToFilterGap - 8.dp).value) <= 1f)
        assertDot(cell(monday, isToday = true), colors.onPrimaryContainer, selected = true)
        assertDot(cell(tuesday))

        compose.runOnIdle { today.value = tuesday }
        cell(monday).assertIsSelected()
        val todayCell = cell(tuesday, isToday = true).assertIsNotSelected()
        assertSingleLine(monday.toString(), requireFit = true)
        assertDot(cell(monday), selected = true)
        assertDot(todayCell, colors.onSurface)

        "一二三四五六日".forEachIndexed { index, weekday ->
            val date = monday.plusDays(index.toLong())
            val day = hasContentDescription(dayLabel(date, isToday = date == tuesday))
            compose.onNode(hasText(weekday.toString()) and hasAnyAncestor(day), useUnmergedTree = true)
                .assertIsDisplayed()
        }
        compose.onNodeWithText("今天", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(mondayBounds, cell(monday).getUnclippedBoundsInRoot())
        assertEquals(tuesdayBounds, todayCell.getUnclippedBoundsInRoot())
        assertEquals(weekBounds, week.getUnclippedBoundsInRoot())

        todayCell.performClick().assertIsSelected()
        assertDot(todayCell, colors.onPrimaryContainer, selected = true)
        assertEquals(weekBounds, week.getUnclippedBoundsInRoot())
        assertEquals(dateBounds, dateControl.getUnclippedBoundsInRoot())
        assertSingleLine(tuesday.toString(), requireFit = true)
        compose.onNodeWithText("今天的早餐").assertIsDisplayed()

        compose.onNodeWithContentDescription("下一周").performClick()
        todayCell.assertDoesNotExist()
        cell(tuesday.plusWeeks(1)).assertIsSelected()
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
