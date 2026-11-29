package com.kitsuneapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kitsuneapp.ui.Tabs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TabsLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun longLabelsWrapOnNarrowScreensAtLargeFontSize() {
        val longLabel = "大字号窄屏下也可以完整阅读和选择的标签"
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                MaterialTheme {
                    var selected by remember { mutableIntStateOf(0) }
                    Box(Modifier.width(220.dp).testTag("tabs-container")) {
                        Tabs(listOf(longLabel, "待办", "已完成"), selected) { selected = it }
                    }
                }
            }
        }
        val long = compose.onNodeWithText(longLabel).assertIsDisplayed().assertIsSelected()
        val short = compose.onNodeWithText("待办").assertIsDisplayed()
        val longBounds = long.getUnclippedBoundsInRoot()
        val shortBounds = short.getUnclippedBoundsInRoot()
        val containerBounds = compose.onNodeWithTag("tabs-container").getUnclippedBoundsInRoot()
        assertTrue("Long tab $longBounds extends beyond $containerBounds",
            longBounds.left >= containerBounds.left && longBounds.right <= containerBounds.right)
        assertTrue("Long tab is still one line high: $longBounds", longBounds.bottom - longBounds.top > 44.dp)
        assertTrue("Short tab $shortBounds did not wrap below $longBounds", shortBounds.top >= longBounds.bottom)
        short.performClick().assertIsSelected()
    }
}
