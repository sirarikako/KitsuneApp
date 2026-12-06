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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kitsuneapp.data.ColorSource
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
    fun todayTextMovesAtMidnightInLightTheme() = checkTodayText(fontScale = 1f, dark = false)

    @Test
    fun todayTextMovesAtMidnightInDarkThemeWithLargeText() = checkTodayText(fontScale = 2f, dark = true)

    @Test
    fun todayTextUsesCustomThemeWithLargeText() = checkTodayText(
        fontScale = 2f,
        dark = false,
        theme = ThemePreferences(colorSource = ColorSource.CUSTOM, customSeedColor = "#161925"),
    )

    private fun checkTodayText(fontScale: Float, dark: Boolean, theme: ThemePreferences = ThemePreferences()) {
        val monday = LocalDate.of(2026, 11, 30)
        val tuesday = monday.plusDays(1)
        val timestamp = "2026-12-01T09:00:00Z"
        val meal = MealRecord("breakfast", tuesday.toString(), MealSlot.BREAKFAST, false,
            null, "今天的早餐", "", timestamp, timestamp)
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

        fun dayText(date: LocalDate, isToday: Boolean, text: String) = compose.onNode(
            hasText(text) and hasAnyAncestor(hasContentDescription(dayLabel(date, isToday))),
            useUnmergedTree = true,
        )

        fun weekday(date: LocalDate) = "一二三四五六日"[date.dayOfWeek.value - 1].toString()

        fun assertTextStyle(date: LocalDate, isToday: Boolean, selected: Boolean) {
            val expectedNumber = when {
                selected -> colors.onPrimaryContainer
                isToday -> colors.primary
                else -> colors.onSurface
            }
            val expectedWeekday = if (isToday || selected) expectedNumber else colors.onSurfaceVariant
            val weekdayStyle = textLayout(dayText(date, isToday, weekday(date))).layoutInput.style
            val number = date.dayOfMonth.toString()
            val numberLayout = textLayout(dayText(date, isToday, number))
            val numberStyle = numberLayout.layoutInput.style
            assertEquals(1, numberLayout.lineCount)
            assertTrue("Date $number must fit at ${fontScale}×", !numberLayout.isLineEllipsized(0))
            assertEquals(number.length, numberLayout.getLineEnd(0, visibleEnd = true))
            assertEquals(expectedWeekday, weekdayStyle.color)
            assertEquals(expectedNumber, numberStyle.color)
            assertEquals(FontWeight.Normal, weekdayStyle.fontWeight ?: FontWeight.Normal)
            assertEquals(
                if (isToday) FontWeight.Bold else FontWeight.Normal,
                numberStyle.fontWeight ?: FontWeight.Normal,
            )
            val background = if (selected) colors.primaryContainer else colors.surface
            if (isToday) {
                val lighter = maxOf(expectedNumber.luminance(), background.luminance())
                val darker = minOf(expectedNumber.luminance(), background.luminance())
                assertTrue((lighter + 0.05f) / (darker + 0.05f) >= 4.5f)
            }

            val image = cell(date, isToday).captureToImage().asAndroidBitmap()
            val paddingY = (image.height - with(compose.density) { 2.5.dp.toPx() }).toInt()
            assertEquals(background.toArgb(), image.getPixel(image.width / 2, paddingY))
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
        val mondayNumber = dayText(monday, isToday = true, text = "30")
        val mondayNumberBounds = mondayNumber.getUnclippedBoundsInRoot()
        val mondayNumberStyle = textLayout(mondayNumber).layoutInput.style
        val tuesdayWeekdayBounds = dayText(tuesday, isToday = false, text = "二").getUnclippedBoundsInRoot()
        assertTextStyle(monday, isToday = true, selected = true)
        assertTextStyle(tuesday, isToday = false, selected = false)

        cell(tuesday).performClick().assertIsSelected()
        cell(monday, isToday = true).assertIsNotSelected()
        assertTextStyle(monday, isToday = true, selected = false)
        cell(monday, isToday = true).performClick().assertIsSelected()

        compose.runOnIdle { today.value = tuesday }
        cell(monday).assertIsSelected()
        val todayCell = cell(tuesday, isToday = true).assertIsNotSelected()
        assertSingleLine(monday.toString(), requireFit = true)
        assertTextStyle(monday, isToday = false, selected = true)
        assertTextStyle(tuesday, isToday = true, selected = false)
        assertEquals(tuesdayWeekdayBounds, dayText(tuesday, isToday = true, text = "二").getUnclippedBoundsInRoot())

        val ordinaryNumber = dayText(monday, isToday = false, text = "30")
        val ordinaryNumberBounds = ordinaryNumber.getUnclippedBoundsInRoot()
        val ordinaryNumberStyle = textLayout(ordinaryNumber).layoutInput.style
        assertEquals(mondayNumberStyle.fontSize, ordinaryNumberStyle.fontSize)
        assertEquals(mondayNumberStyle.lineHeight, ordinaryNumberStyle.lineHeight)
        assertEquals(mondayNumberBounds.top, ordinaryNumberBounds.top)
        assertEquals(mondayNumberBounds.bottom, ordinaryNumberBounds.bottom)
        val centerShift = (mondayNumberBounds.left + mondayNumberBounds.right -
            ordinaryNumberBounds.left - ordinaryNumberBounds.right) / 2f
        assertTrue(abs(centerShift.value) <= 1f)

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
        assertTextStyle(tuesday, isToday = true, selected = true)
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
        val layout = textLayout(compose.onNodeWithText(text, useUnmergedTree = true))
        assertEquals(1, layout.lineCount)
        if (truncated) assertTrue(layout.isLineEllipsized(0))
        if (requireFit) assertTrue(!layout.hasVisualOverflow)
    }

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}
