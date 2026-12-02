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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
                            records, date.toString(), {}, filter.value, month, month,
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

    private fun assertSingleLine(text: String, truncated: Boolean = false) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        if (truncated) assertTrue(layout.isLineEllipsized(0))
    }
}
