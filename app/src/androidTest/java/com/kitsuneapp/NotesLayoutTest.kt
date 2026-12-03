package com.kitsuneapp

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kitsuneapp.data.*
import com.kitsuneapp.feature.notes.NoteCategoryFilter
import com.kitsuneapp.feature.notes.NoteFilter
import com.kitsuneapp.feature.notes.NotesPageContent
import com.kitsuneapp.ui.KitsuneTheme
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class NotesLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 1)
    private val stamp = "2026-12-01T04:00:00.000Z"
    private val author = NoteAuthor(SELF_NOTE_AUTHOR_ID, "本人", "本人", 0, false, stamp, stamp)
    private val work = NoteCategory("work", "工作", "工作", 0, false, stamp, stamp)
    private val life = NoteCategory("life", "生活", "生活", 1, false, stamp, stamp)

    private fun recordsWith(notes: List<NoteRecord>, showCompleted: Boolean = true) = Records(
        DataState(installationId = "test", datasetId = "test", arrayElements = 0),
        ThemePreferences(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(),
        noteAuthors = listOf(author),
        noteCategories = listOf(work, life),
        notes = notes,
        notePreferences = NotePreferences(showCompletedInAll = showCompleted),
    )

    private fun note(
        id: String,
        title: String,
        status: NoteStatus = NoteStatus.TODO,
        dueDate: String? = null,
        pinned: Boolean = false,
        categoryId: String? = work.id,
        recordedDate: String = "2026-12-01",
        recordedTime: String = "09:30",
    ) = NoteRecord(
        id = id,
        recordedDate = recordedDate,
        recordedTime = recordedTime,
        dueDate = dueDate,
        authorId = SELF_NOTE_AUTHOR_ID,
        categoryId = categoryId,
        title = title,
        content = title,
        status = status,
        pinned = pinned,
        completedAt = stamp.takeIf { status == NoteStatus.DONE },
        createdAt = stamp,
        updatedAt = stamp,
    )

    @Test
    fun noteCardsFollowDisplayRulesAndKeepUniformHeight() {
        val notes = listOf(
            note("n-due", "有期限待办", NoteStatus.TODO, dueDate = "2026-12-05", pinned = true),
            note("n-nodue", "无期限待办", NoteStatus.TODO, dueDate = null),
            note("n-progress", "处理中待办", NoteStatus.IN_PROGRESS, dueDate = "2026-11-28"),
            note("n-done", "已完成超期项", NoteStatus.DONE, dueDate = "2026-11-20", recordedDate = "2025-12-30"),
            note("n-memo", "跨年备忘项", NoteStatus.NOTE, dueDate = "2027-01-10", categoryId = life.id),
            note("n-long", "这是一条非常长的记事标题用于在窄屏下验证自然换行为两行并允许卡片高度扩展", NoteStatus.TODO),
        )
        var primaryColor = Color.Unspecified
        var errorColor = Color.Unspecified
        compose.setContent {
            KitsuneTheme(ThemePreferences(), forceDark = false) {
                primaryColor = MaterialTheme.colorScheme.primary
                errorColor = MaterialTheme.colorScheme.error
                Surface(Modifier.width(360.dp).height(760.dp), color = MaterialTheme.colorScheme.background) {
                    NotesPageContent(
                        records = recordsWith(notes),
                        today = today,
                        range = NoteRange.ALL,
                        changeRange = {},
                        filter = NoteFilter(),
                        changeFilter = {},
                        busy = false,
                        error = null,
                        toggleCompleted = { _, _ -> },
                        open = {},
                        viewNote = {},
                    )
                }
            }
        }

        compose.onNodeWithText("无期限").assertDoesNotExist()
        compose.onNodeWithText("未处理").assertDoesNotExist()
        compose.onNodeWithText("置顶").assertDoesNotExist()
        compose.onNodeWithContentDescription("已置顶").assertIsDisplayed()
        compose.onNodeWithText("工作 · 处理中").assertIsDisplayed()
        compose.onNodeWithText("12-05", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("11-28", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithText("本人 · 12-01 09:30", useUnmergedTree = true).onFirst().assertIsDisplayed()

        // Same-year due date uses primary color; overdue pending uses error color.
        fun textStyle(node: SemanticsNodeInteraction): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.single()
        }
        assertEquals(primaryColor.toArgb(), textStyle(compose.onNodeWithText("12-05", useUnmergedTree = true)).layoutInput.style.color.toArgb())
        assertEquals(errorColor.toArgb(), textStyle(compose.onNodeWithText("11-28", useUnmergedTree = true)).layoutInput.style.color.toArgb())

        // Card height: single-line cards with and without deadline match and stay within 84..92dp.
        val dueCardHeightDp = with(compose.density) {
            compose.onNode(hasText("有期限待办") and hasClickAction()).fetchSemanticsNode().boundsInRoot.height.toDp().value
        }
        val noDueCardHeightDp = with(compose.density) {
            compose.onNode(hasText("无期限待办") and hasClickAction()).fetchSemanticsNode().boundsInRoot.height.toDp().value
        }
        assertTrue("Expected card height in 84..92dp, got $dueCardHeightDp", dueCardHeightDp in 84f..92f)
        assertEquals("Cards with and without deadline must have the same height", dueCardHeightDp, noDueCardHeightDp, 1f)

        // Scroll to verify memo cross-year date, completed strikethrough & non-error color, and long title expansion.
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("跨年备忘项"))
        compose.onNodeWithText("2027-01-10", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("备忘", useUnmergedTree = true).assertIsDisplayed()

        list.performScrollToNode(hasText("已完成超期项"))
        val doneTitleStyle = textStyle(compose.onNodeWithText("已完成超期项", useUnmergedTree = true)).layoutInput.style
        assertEquals(TextDecoration.LineThrough, doneTitleStyle.textDecoration)
        val doneDueColor = textStyle(compose.onNodeWithText("11-20", useUnmergedTree = true)).layoutInput.style.color.toArgb()
        assertNotEquals("Completed overdue note must not use error color", errorColor.toArgb(), doneDueColor)
        compose.onNodeWithText("本人 · 2025-12-30 09:30", useUnmergedTree = true).assertIsDisplayed()

        list.performScrollToNode(hasText("这是一条非常长的记事标题", substring = true))
        val longCardHeightDp = with(compose.density) {
            compose.onNode(hasText("这是一条非常长的记事标题", substring = true) and hasClickAction())
                .fetchSemanticsNode().boundsInRoot.height.toDp().value
        }
        assertTrue("Long title card should expand beyond single-line height ($longCardHeightDp <= $noDueCardHeightDp)",
            longCardHeightDp > noDueCardHeightDp + 10f)
    }

    @Test
    fun notesHeaderCollapsesIntoSingleRowAndHandlesSearchFilterAndTabs() {
        val notes = (1..60).map { index ->
            note("n-$index", "记事条目 $index", recordedTime = "%02d:%02d".format(9 + index / 60, index % 60))
        }
        var range by mutableStateOf(NoteRange.ALL)
        var filter by mutableStateOf(NoteFilter(pinned = false))
        var error by mutableStateOf<String?>(null)
        compose.setContent {
            KitsuneTheme(ThemePreferences(), forceDark = false) {
                Surface(Modifier.width(360.dp).height(640.dp), color = MaterialTheme.colorScheme.background) {
                    NotesPageContent(
                        records = recordsWith(notes),
                        today = today,
                        range = range,
                        changeRange = { range = it },
                        filter = filter,
                        changeFilter = { filter = it },
                        busy = false,
                        error = error,
                        toggleCompleted = { _, _ -> },
                        open = {},
                        viewNote = {},
                    )
                }
            }
        }

        val title = compose.onNodeWithText("记事")
        val sort = compose.onNodeWithContentDescription("记事排序")
        val list = compose.onNode(hasScrollToNodeAction())
        fun drag(from: Float, to: Float) = list.performTouchInput {
            swipe(Offset(width * 0.25f, height * from), Offset(width * 0.25f, height * to), durationMillis = 700)
        }

        title.assertIsDisplayed()
        sort.assertIsDisplayed()

        // Enable a filter condition so active state can be verified before & after collapse.
        compose.onNodeWithContentDescription("筛选记事").assertIsNotSelected()
        compose.runOnIdle { filter = NoteFilter(categories = NoteCategoryFilter.Selected(setOf(work.id))) }
        compose.onNodeWithContentDescription("筛选记事").assertIsSelected()

        // Swipe up to collapse header into single-row toolbar.
        repeat(3) { drag(0.85f, 0.15f) }
        title.assertIsNotDisplayed()
        sort.assertIsNotDisplayed()

        // Errors remain visible even when the header is fully collapsed.
        compose.runOnIdle { error = "保存记事失败" }
        compose.onNodeWithText("保存记事失败").assertIsDisplayed()
        compose.runOnIdle { error = null }
        compose.onNodeWithText("保存记事失败").assertDoesNotExist()

        val lastTabBounds = compose.onNodeWithText("完成").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val searchNode = compose.onNodeWithContentDescription("搜索记事").assertIsDisplayed().assertIsNotSelected()
        val filterNode = compose.onNodeWithContentDescription("筛选记事").assertIsDisplayed().assertIsSelected()
        val searchBounds = searchNode.fetchSemanticsNode().boundsInRoot
        val filterBounds = filterNode.fetchSemanticsNode().boundsInRoot
        val minTouchPx = with(compose.density) { 48.dp.toPx() }
        val alignTolPx = with(compose.density) { 6.dp.toPx() }
        assertTrue("Search touch target must be >= 48dp", searchBounds.width >= minTouchPx - 1f && searchBounds.height >= minTouchPx - 1f)
        assertTrue("Filter touch target must be >= 48dp", filterBounds.width >= minTouchPx - 1f && filterBounds.height >= minTouchPx - 1f)
        assertTrue("Single-row collapsed toolbar must place search to the right of tabs without overlap",
            searchBounds.left >= lastTabBounds.right - 1f && abs(searchBounds.center.y - lastTabBounds.center.y) <= alignTolPx)
        assertTrue("Filter button must sit to the right of search without overlap", filterBounds.left >= searchBounds.right - 1f)

        // Opening and closing filter sheet keeps the collapsed state intact.
        filterNode.performClick()
        compose.onNode(hasText("筛选记事") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNode(hasContentDescription("关闭") and hasAnyAncestor(isDialog())).performClick()
        title.assertIsNotDisplayed()

        // Clicking search from collapsed expands header and pauses auto-collapse.
        searchNode.performClick()
        title.assertIsDisplayed()
        compose.onNodeWithContentDescription("搜索标题或内容").assertIsDisplayed()
        repeat(2) { drag(0.85f, 0.15f) }
        title.assertIsDisplayed()

        // Closing search resumes collapse, and reverse swipe expands without returning to top.
        compose.onNodeWithContentDescription("收起搜索").assertIsSelected().performClick()
        compose.onNodeWithContentDescription("搜索记事").assertIsNotSelected()
        repeat(3) { drag(0.85f, 0.15f) }
        title.assertIsNotDisplayed()
        val posBeforeExpand = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue(posBeforeExpand > 0f)
        drag(0.20f, 0.65f)
        title.assertIsDisplayed()
        val posAfterExpand = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("Expanding header should not require returning to top", posAfterExpand > 0f)

        // Tabs remain switchable from collapsed state.
        repeat(3) { drag(0.85f, 0.15f) }
        title.assertIsNotDisplayed()
        compose.onNodeWithText("待办").performClick()
        compose.runOnIdle { assertEquals(NoteRange.PENDING, range) }
    }

    @Test
    fun clearingSearchAndResettingDetailedFiltersAreIndependent() {
        val records = recordsWith(listOf(
            note("visible", "搜索样本 · 可见", pinned = true),
            note("hidden", "搜索样本 · 隐藏", pinned = true, categoryId = life.id),
            note("other", "另一条记事"),
        )).copy(noteCategories = listOf(work, life.copy(defaultHidden = true)))
        var filter by mutableStateOf(NoteFilter())
        var range by mutableStateOf(NoteRange.PENDING)
        compose.setContent {
            KitsuneTheme(records.theme, forceDark = false) {
                NotesPageContent(records, today, range, { range = it }, filter, { filter = it },
                    busy = false, error = null, toggleCompleted = { _, _ -> }, open = {}, viewNote = {})
            }
        }
        val inSheet = hasAnyAncestor(isDialog())
        val filterButton = compose.onNodeWithContentDescription("筛选记事")
        val clearFilter = compose.onNodeWithText("清除筛选")
        val search = compose.onNodeWithContentDescription("搜索标题或内容")
        val keyword = "搜索样本"

        compose.onNodeWithContentDescription("记事排序").performClick()
        compose.onNode(hasText("最后更新时间") and inSheet).performClick()
        compose.waitUntilDoesNotExist(isDialog(), 10_000)
        filterButton.assertIsNotSelected()
        compose.onNodeWithText("搜索样本 · 隐藏").assertDoesNotExist()

        compose.onNodeWithContentDescription("搜索记事").assertIsNotSelected().performClick()
        compose.onNodeWithContentDescription("收起搜索").assertIsSelected()
        search.performTextReplacement(keyword)
        compose.onNodeWithContentDescription("搜索记事").assertIsSelected()
        filterButton.assertIsNotSelected()
        clearFilter.assertDoesNotExist()

        fun applyDetailedFilter(reset: Boolean = false) {
            filterButton.performClick()
            if (reset) {
                compose.onNode(hasText("重置条件") and inSheet).performClick()
            } else {
                val allCategories = hasContentDescription("全选分类")
                compose.onNode(hasScrollToNodeAction() and inSheet).performScrollToNode(allCategories)
                compose.onNode(allCategories and inSheet).performSemanticsAction(SemanticsActions.OnClick)
            }
            compose.onNode(hasText("应用筛选") and inSheet).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitUntilDoesNotExist(isDialog(), 10_000)
        }

        applyDetailedFilter()
        filterButton.assertIsSelected()
        compose.onNodeWithContentDescription("清空搜索关键词").performClick()
        compose.runOnIdle { assertEquals(NoteFilter(categories = NoteCategoryFilter.All), filter) }
        compose.onNodeWithContentDescription("收起搜索").assertIsSelected()
        filterButton.assertIsSelected()

        search.performTextReplacement(keyword)
        clearFilter.performClick()
        compose.runOnIdle {
            assertEquals(NoteFilter(query = keyword), filter)
            assertEquals(NoteRange.PENDING, range)
        }
        filterButton.assertIsNotSelected()
        clearFilter.assertDoesNotExist()
        compose.onNodeWithText("搜索样本 · 隐藏").assertDoesNotExist()
        compose.onNodeWithText("另一条记事").assertDoesNotExist()
        compose.onNodeWithText("最后更新时间").assertIsDisplayed()

        applyDetailedFilter()
        applyDetailedFilter(reset = true)
        compose.runOnIdle { assertEquals(NoteFilter(query = keyword), filter) }
        filterButton.assertIsNotSelected()
        clearFilter.assertDoesNotExist()
        compose.onNodeWithContentDescription("清空搜索关键词").performClick()
        compose.onNodeWithContentDescription("收起搜索").assertIsSelected().performClick()
        compose.onNodeWithContentDescription("搜索记事").assertIsNotSelected()
        search.assertDoesNotExist()
    }

    @Test
    fun shortNotesListDoesNotCollapseHeader() {
        val notes = listOf(note("n1", "第一条"), note("n2", "第二条"))
        compose.setContent {
            KitsuneTheme(ThemePreferences(), forceDark = false) {
                Surface(Modifier.width(360.dp).height(640.dp), color = MaterialTheme.colorScheme.background) {
                    NotesPageContent(
                        records = recordsWith(notes),
                        today = today,
                        range = NoteRange.ALL,
                        changeRange = {},
                        filter = NoteFilter(),
                        changeFilter = {},
                        busy = false,
                        error = null,
                        toggleCompleted = { _, _ -> },
                        open = {},
                        viewNote = {},
                    )
                }
            }
        }
        val list = compose.onNode(hasScrollToNodeAction())
        list.performTouchInput {
            swipe(Offset(width * 0.25f, height * 0.85f), Offset(width * 0.25f, height * 0.15f), durationMillis = 600)
        }
        compose.onNodeWithText("记事").assertIsDisplayed()
    }

    @Test
    fun narrowLargeFontCollapsedHeaderFallsBackToTwoRowsWithoutOverlap() {
        val notes = (1..20).map { index ->
            note("n-$index", "大字体条目 $index", recordedTime = "09:%02d".format(index))
        }
        compose.setContent {
            KitsuneTheme(ThemePreferences(), forceDark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                    Box(Modifier.width(320.dp).height(640.dp)) {
                        NotesPageContent(
                            records = recordsWith(notes),
                            today = today,
                            range = NoteRange.ALL,
                            changeRange = {},
                            filter = NoteFilter(),
                            changeFilter = {},
                            busy = false,
                            error = null,
                            toggleCompleted = { _, _ -> },
                            open = {},
                            viewNote = {},
                        )
                    }
                }
            }
        }

        val list = compose.onNode(hasScrollToNodeAction())
        repeat(3) {
            list.performTouchInput {
                swipe(Offset(width * 0.25f, height * 0.85f), Offset(width * 0.25f, height * 0.15f), durationMillis = 700)
            }
        }
        compose.onNodeWithText("记事").assertIsNotDisplayed()
        val tabBounds = listOf("全部", "待办", "备忘", "完成").map {
            compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        val searchBounds = compose.onNodeWithContentDescription("搜索记事").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val filterBounds = compose.onNodeWithContentDescription("筛选记事").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        for (tab in tabBounds) {
            assertFalse("Search button must not overlap tab", tab.overlaps(searchBounds))
            assertFalse("Filter button must not overlap tab", tab.overlaps(filterBounds))
        }
        assertFalse("Search and filter buttons must not overlap", searchBounds.overlaps(filterBounds))
    }
}
