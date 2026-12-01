package com.kitsuneapp

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.kitsuneapp.data.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class RecordReturnMotionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>(effectContext = object : MotionDurationScale {
        override val scaleFactor = 1f
    })

    @Test
    fun ledgerTransitionDrawsAddButtonAndBottomBarOverRecord() {
        val repository = repository()
        val prefix = "流水-" + UUID.randomUUID().toString().take(8)
        val walletId = runBlocking {
            repository.saveWallet(WalletDraft(null, prefix, "CNY", "0", 0, false, false))
            repository.read().wallets.single { it.name == prefix }.id
        }
        try {
            runBlocking {
                val category = repository.read().categories.first { it.scope == Scope.EXPENSE && it.walletId == null }
                repeat(18) { index ->
                    repository.saveEntry(EntryDraft(null, LocalDate.now().toString(), "12:%02d".format(index),
                        EntryType.EXPENSE, walletId, "1", category.id, "", null, "", null, "$prefix/$index"))
                }
            }
            compose.onNodeWithText("记账").performClick()
            verifyTransition("记账", hasText("$prefix/8", substring = true) and hasClickAction(), "账目详情", "记一笔")
        } finally {
            runBlocking {
                repository.read().entries.filter { it.walletId == walletId }.forEach { repository.removeEntry(it.id) }
                repository.removeWallet(walletId)
            }
        }
    }

    @Test
    fun noteTransitionDrawsAddButtonAndBottomBarOverRecord() {
        val repository = repository()
        val prefix = "记事-" + UUID.randomUUID().toString().take(8)
        try {
            runBlocking {
                val preferences = repository.read().notePreferences
                val time = LocalDateTime.of(2000, 1, 1, 12, 0)
                repeat(30) { index ->
                    repository.saveNote(NoteDraft.new(time.plusMinutes(index.toLong()), preferences)
                        .copy(title = "$prefix/$index", content = "动画验证", status = NoteStatus.NOTE))
                }
            }
            compose.onNodeWithText("记事").performClick()
            compose.onNodeWithText("备忘").performClick()
            verifyTransition("记事", hasText("$prefix/8") and hasClickAction(), "记事详情", "新增记事")

            // Verify a fully collapsed header stays collapsed across detail open, return, and interrupted return.
            val headerTitle = hasText("记事") and !hasAnyAncestor(hasTestTag("main-navigation"))
            val list = compose.onNode(hasScrollToNodeAction())
            repeat(2) {
                list.performTouchInput {
                    swipe(Offset(width * 0.25f, height * 0.85f), Offset(width * 0.25f, height * 0.15f), durationMillis = 600)
                }
            }
            compose.onNode(headerTitle).assertIsNotDisplayed()
            val firstVisible = compose.onAllNodes(hasText("$prefix/", substring = true) and hasClickAction())[1]
            val cardTitle = firstVisible.fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            val collapsedCard = compose.onNode(hasText(cardTitle) and hasClickAction())
            val collapsedBounds = collapsedCard.fetchSemanticsNode().boundsInRoot
            val collapsedScroll = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

            collapsedCard.performClick()
            compose.onNodeWithText("记事详情").assertIsDisplayed()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("记事详情").assertDoesNotExist()
            compose.onNode(headerTitle).assertIsNotDisplayed()
            assertEquals(collapsedScroll, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
            assertEquals(collapsedBounds, collapsedCard.fetchSemanticsNode().boundsInRoot)

            compose.mainClock.autoAdvance = false
            try {
                collapsedCard.performClick()
                compose.mainClock.advanceTimeBy(80)
                compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
                compose.mainClock.advanceTimeByFrame()
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.onNodeWithText("记事详情").assertDoesNotExist()
            compose.onNode(headerTitle).assertIsNotDisplayed()
            assertEquals(collapsedScroll, list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
            assertEquals(collapsedBounds, collapsedCard.fetchSemanticsNode().boundsInRoot)
        } finally {
            runBlocking {
                repository.read().notes.filter { it.title.startsWith(prefix) }.forEach { repository.deleteNote(it.id) }
            }
        }
    }

    @Test
    fun mealTransitionDrawsBottomBarOverRecord() {
        val repository = repository()
        val title = "用餐-" + UUID.randomUUID().toString().take(8)
        val date = LocalDate.now().toString()
        val slot = runBlocking {
            val occupied = repository.read().meals.filter { it.date == date }.map { it.mealSlot }.toSet()
            MealSlot.entries.last { it !in occupied }.also {
                repository.saveMeal(MealDraft(date = date, slot = it, atHome = false, methodId = null,
                    preparationIds = emptyList(), newPreparations = emptyList(), dishes = title, note = ""))
            }
        }
        try {
            compose.onNodeWithText("用餐").performClick()
            verifyTransition("用餐", hasText(title) and hasClickAction(), "编辑${slot.label}")
        } finally {
            runBlocking { repository.read().meals.singleOrNull { it.dishes == title }?.let { repository.deleteMeal(it.id) } }
        }
    }

    private fun repository(): Repository {
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        return runBlocking { (compose.activity.application as KitsuneApplication).repository() }
    }

    private fun verifyTransition(tab: String, record: SemanticsMatcher, detail: String, addButton: String? = null) {
        val nav = compose.onNodeWithTag("main-navigation", useUnmergedTree = true)
        val tabNode = compose.onNode(hasText(tab) and hasAnyAncestor(hasTestTag("main-navigation")))
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(record)
        val card = compose.onNode(record)
        val navBounds = nav.fetchSemanticsNode().boundsInRoot
        val navPixel = Offset(tabNode.fetchSemanticsNode().boundsInRoot.center.x - px(15), navBounds.top + px(20))
        val navBackgroundPixel = navPixel - Offset(px(14), 0f)
        val fab = addButton?.let { compose.onNodeWithContentDescription(it) }
        val fabPixel = fab?.fetchSemanticsNode()?.boundsInRoot?.let { Offset(it.right - px(22), it.center.y - px(12)) }
        if (fabPixel != null) {
            val targetTop = navBounds.top - px(62)
            val scrollDelta = card.fetchSemanticsNode().positionInRoot.y - targetTop
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, scrollDelta) }
            assertTrue("The card must overlap the add button", card.fetchSemanticsNode().boundsInRoot.contains(fabPixel))
            assertEquals("The card must reach the bottom bar", navBounds.top, card.fetchSemanticsNode().boundsInRoot.bottom, px(2))
        }
        val originalCard = card.fetchSemanticsNode().boundsInRoot
        fun scrollPosition() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        val originalScroll = scrollPosition()
        val listFrame = capture()
        compose.mainClock.autoAdvance = false
        val openingFrame = try {
            card.performClick()
            compose.mainClock.advanceTimeBy(80)
            capture()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText(detail).assertIsDisplayed()
        val detailFrame = capture()

        // The record changes the color behind the bar. Compare the selected tab to the adjacent
        // bar background within each frame to isolate the bar's contribution.
        fun barStrength(frame: Bitmap) = controlStrength(navPixel, frame, detailFrame, listFrame, navBackgroundPixel)
        val openingBar = barStrength(openingFrame)
        assertTrue("Bottom bar must be visible and fading out during expansion ($openingBar)", openingBar in 0.2f..0.9f)
        if (fabPixel != null) {
            val openingFab = controlStrength(fabPixel, openingFrame, detailFrame, listFrame)
            assertTrue("Add button must be visible and fading out during expansion ($openingFab)", openingFab in 0.2f..0.9f)
        }

        fun assertOriginalList() {
            assertEquals("The list must return to its prior scroll position", originalScroll, scrollPosition(), 0f)
            assertEquals(originalCard, card.fetchSemanticsNode().boundsInRoot)
        }

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("返回").performClick()
            compose.mainClock.advanceTimeBy(80)
            val returningBar = barStrength(capture())
            assertTrue("Bottom bar must draw above the shrinking record ($returningBar)", returningBar >= 0.25f)
            if (fabPixel != null) {
                compose.mainClock.advanceTimeBy(64)
                val returningFab = controlStrength(fabPixel, capture(), detailFrame, listFrame)
                assertTrue("Add button must draw above the shrinking record ($returningFab)", returningFab >= 0.7f)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertOriginalList()

        compose.mainClock.autoAdvance = false
        try {
            card.performClick()
            compose.mainClock.advanceTimeBy(80)
            val beforeBack = capture()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.mainClock.advanceTimeByFrame()
            val afterBack = capture()
            val barBeforeBack = barStrength(beforeBack)
            val barAfterBack = barStrength(afterBack)
            assertTrue("Bottom bar flashed after an interrupted expansion ($barBeforeBack → $barAfterBack)",
                abs(barAfterBack - barBeforeBack) <= 0.3f)
            if (fabPixel != null) {
                val fabBeforeBack = controlStrength(fabPixel, beforeBack, detailFrame, listFrame)
                val fabAfterBack = controlStrength(fabPixel, afterBack, detailFrame, listFrame)
                assertTrue("Add button flashed after an interrupted expansion ($fabBeforeBack → $fabAfterBack)",
                    abs(fabAfterBack - fabBeforeBack) <= 0.3f)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertOriginalList()
        nav.assertIsDisplayed()
        fab?.assertIsDisplayed()
        compose.onNodeWithText(detail).assertDoesNotExist()
    }

    private fun px(dp: Int) = with(compose.density) { dp.dp.toPx() }

    private fun capture() = compose.onRoot().captureToImage().asAndroidBitmap()

    private fun controlStrength(
        point: Offset,
        frame: Bitmap,
        detailFrame: Bitmap,
        listFrame: Bitmap,
        relativeTo: Offset? = null,
    ): Float {
        fun channels(bitmap: Bitmap, point: Offset): List<Int> {
            val pixel = bitmap.getPixel(point.x.roundToInt(), point.y.roundToInt())
            return listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        }
        fun sample(bitmap: Bitmap): List<Int> {
            val foreground = channels(bitmap, point)
            return relativeTo?.let { foreground.zip(channels(bitmap, it)) { color, background -> color - background } }
                ?: foreground
        }
        val start = sample(detailFrame)
        val expected = sample(listFrame)
        val actual = sample(frame)
        val change = expected.zip(start) { end, begin -> end - begin }
        val lengthSquared = change.sumOf { it * it }
        assertTrue("The control at $point must contrast with the detail ($start → $expected)", lengthSquared >= 16)
        return actual.indices.sumOf { (actual[it] - start[it]) * change[it] }.toFloat() / lengthSquared
    }
}
