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
    fun ledgerReturnDrawsAddButtonAndBottomBarOverShrinkingRecord() {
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
            verifyReturn("记账", hasText("$prefix/8", substring = true) and hasClickAction(), "账目详情", "记一笔")
        } finally {
            runBlocking {
                repository.read().entries.filter { it.walletId == walletId }.forEach { repository.removeEntry(it.id) }
                repository.removeWallet(walletId)
            }
        }
    }

    @Test
    fun noteReturnDrawsAddButtonAndBottomBarOverShrinkingRecord() {
        val repository = repository()
        val prefix = "记事-" + UUID.randomUUID().toString().take(8)
        try {
            runBlocking {
                val preferences = repository.read().notePreferences
                val time = LocalDateTime.of(2000, 1, 1, 12, 0)
                repeat(18) { index ->
                    repository.saveNote(NoteDraft.new(time.plusMinutes(index.toLong()), preferences)
                        .copy(title = "$prefix/$index", content = "动画验证", status = NoteStatus.NOTE))
                }
            }
            compose.onNodeWithText("记事").performClick()
            compose.onNodeWithText("备忘").performClick()
            verifyReturn("记事", hasText("$prefix/8") and hasClickAction(), "记事详情", "新增记事")
        } finally {
            runBlocking {
                repository.read().notes.filter { it.title.startsWith(prefix) }.forEach { repository.deleteNote(it.id) }
            }
        }
    }

    @Test
    fun mealReturnDrawsBottomBarOverShrinkingRecord() {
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
            verifyReturn("用餐", hasText(title) and hasClickAction(), "编辑${slot.label}")
        } finally {
            runBlocking { repository.read().meals.singleOrNull { it.dishes == title }?.let { repository.deleteMeal(it.id) } }
        }
    }

    private fun repository(): Repository {
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        return runBlocking { (compose.activity.application as KitsuneApplication).repository() }
    }

    private fun verifyReturn(tab: String, record: SemanticsMatcher, detail: String, addButton: String? = null) {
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
        val settled = capture()
        card.performClick()
        compose.onNodeWithText(detail).assertIsDisplayed()
        val detailFrame = capture()

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithContentDescription("返回").performClick()
            compose.mainClock.advanceTimeBy(80)
            val early = capture()
            // The shrinking detail changes the color behind the bar. Measure the tab indicator
            // against the adjacent bar background in the same frame to isolate the bar itself.
            assertAppearing("Bottom bar", navPixel, early, detailFrame, settled, minFraction = 0.25f,
                relativeTo = navBackgroundPixel)
            compose.mainClock.advanceTimeBy(64)
            val middle = capture()
            if (fabPixel != null) {
                assertAppearing("Add button", fabPixel, middle, detailFrame, settled, minFraction = 0.7f)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertEquals("The list must return to its prior scroll position", originalScroll, scrollPosition(), 0f)
        assertEquals(originalCard, card.fetchSemanticsNode().boundsInRoot)
    }

    private fun px(dp: Int) = with(compose.density) { dp.dp.toPx() }

    private fun capture() = compose.onRoot().captureToImage().asAndroidBitmap()

    private fun assertAppearing(
        label: String,
        point: Offset,
        frame: Bitmap,
        before: Bitmap,
        after: Bitmap,
        minFraction: Float,
        relativeTo: Offset? = null,
    ) {
        fun channels(bitmap: Bitmap, point: Offset): List<Int> {
            val pixel = bitmap.getPixel(point.x.roundToInt(), point.y.roundToInt())
            return listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        }
        fun sample(bitmap: Bitmap): List<Int> {
            val foreground = channels(bitmap, point)
            return relativeTo?.let { foreground.zip(channels(bitmap, it)) { color, background -> color - background } }
                ?: foreground
        }
        val start = sample(before)
        val expected = sample(after)
        val actual = sample(frame)
        val change = expected.zip(start) { end, begin -> end - begin }
        val lengthSquared = change.sumOf { it * it }
        val progress = actual.indices.sumOf { (actual[it] - start[it]) * change[it] }.toFloat() / lengthSquared
        assertTrue("$label did not fade in above the record at $point ($start → $actual → $expected, progress $progress)",
            lengthSquared >= 16 && progress >= minFraction)
    }
}
