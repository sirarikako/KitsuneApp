package com.kitsuneapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.kitsuneapp.data.NoteDraft
import com.kitsuneapp.data.NoteStatus
import com.kitsuneapp.data.deleteNote
import com.kitsuneapp.data.saveNote
import com.kitsuneapp.data.saveNoteCategory
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalTestApi::class)
class NotesNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun savesEditsAndReopensThroughTheNotesTab() {
        val body = "记事测试 ${UUID.randomUUID()}\n第二行"
        try {
            compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
            compose.onNodeWithText("记事").performClick()
            compose.onNodeWithContentDescription("搜索标题或内容").assertDoesNotExist()
            compose.onNodeWithContentDescription("搜索记事").performClick()
            compose.onNodeWithContentDescription("搜索标题或内容").assertIsDisplayed()
            compose.onNodeWithContentDescription("收起搜索").performClick()
            compose.onNodeWithContentDescription("搜索标题或内容").assertDoesNotExist()
            val savedNote = saveNewNoteWithKeyboard(body)
            compose.onNode(savedNote).performClick()
            compose.waitUntilAtLeastOneExists(hasContentDescription("编辑记事"), 20_000)
            compose.onNodeWithText(body).performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("编辑记事").performClick()
            val titleField = compose.onNodeWithContentDescription("标题（选填）")
            titleField.performTextInput("已编辑的记事")
            titleField.assert(hasText("已编辑的记事"))
            closeSoftKeyboard()
            waitForKeyboard(visible = false)
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("继续编辑").performClick()
            compose.onNodeWithText("保存").assertIsDisplayed().performClick()
            compose.waitUntilAtLeastOneExists(hasContentDescription("编辑记事"), 20_000)
            compose.onNodeWithText("已编辑的记事").assertIsDisplayed()
            compose.onNodeWithText("标记完成").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("恢复为未处理"), 20_000)
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("完成").performClick()
            compose.waitUntilAtLeastOneExists(hasText("已编辑的记事"), 20_000)
            compose.onNodeWithContentDescription("恢复为未处理").performClick()
            compose.waitUntilDoesNotExist(hasText("已编辑的记事"), 20_000)
            compose.onNodeWithText("待办").performClick()
            compose.waitUntilAtLeastOneExists(hasText("已编辑的记事"), 20_000)
        } finally {
            deleteTestNote(body)
        }
    }

    @Test
    fun savesNewNoteWhileKeyboardIsVisible() {
        val body = "键盘保存 ${UUID.randomUUID()}\n短屏验证"
        try {
            compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
            compose.onNodeWithText("记事").performClick()
            compose.onNode(saveNewNoteWithKeyboard(body)).assertIsDisplayed()
        } finally {
            deleteTestNote(body)
        }
    }

    private fun saveNewNoteWithKeyboard(body: String): SemanticsMatcher {
        compose.onNodeWithContentDescription("新增记事").performClick()
        val contentField = compose.onNodeWithContentDescription("内容（必填）")
        contentField.performTouchInput { click() }
        contentField.performTextInput(body)
        contentField.assert(hasText(body))
        waitForKeyboard(visible = true)
        compose.onNodeWithText("保存").assertIsDisplayed().performTouchInput { click() }
        val savedNote = hasText(body.substringBefore('\n')) and hasClickAction() and isEnabled()
        compose.waitUntilAtLeastOneExists(savedNote, 20_000)
        closeSoftKeyboard()
        waitForKeyboard(visible = false)
        return savedNote
    }

    private fun deleteTestNote(body: String) {
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        runBlocking { repository.read().notes.filter { it.content == body }.forEach { repository.deleteNote(it.id) } }
    }

    @Test
    fun draggingFromExpandedAndCircularAddButtonScrollsNotesWithoutOpeningForms() {
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        val prefix = "滑动记事 ${UUID.randomUUID()} "
        val recordedAt = LocalDateTime.of(2000, 1, 1, 12, 0)
        try {
            runBlocking {
                val preferences = repository.read().notePreferences
                repeat(24) { index ->
                    repository.saveNote(NoteDraft.new(recordedAt.plusMinutes(index.toLong()), preferences)
                        .copy(title = "$prefix$index", content = "纵向滑动测试", status = NoteStatus.NOTE))
                }
            }
            compose.onNodeWithText("记事").performClick()
            compose.onNodeWithText("备忘").performClick()
            compose.waitUntilAtLeastOneExists(hasText("${prefix}23"), 20_000)
            val fab = compose.onNodeWithContentDescription("新增记事")
            val list = compose.onNode(hasScrollToNodeAction())
            fun bounds() = fab.fetchSemanticsNode().boundsInRoot
            fun position() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
            fun dragFromButton() {
                val button = bounds()
                compose.onRoot().performTouchInput {
                    val start = Offset(button.left + button.width * 0.3f, button.center.y)
                    swipe(start, start - Offset(0f, 180.dp.toPx()), durationMillis = 450)
                }
                compose.onNodeWithText("新增记事").assertDoesNotExist()
                compose.onNodeWithText("记事详情").assertDoesNotExist()
            }

            val expandedWidth = bounds().width
            assertEquals(0f, position(), 0f)
            dragFromButton()
            val firstDragPosition = position()
            assertTrue(firstDragPosition > 0f)
            assertTrue(bounds().width < expandedWidth)
            dragFromButton()
            assertTrue(position() > firstDragPosition)

            val lastTitle = hasText("${prefix}0")
            list.performScrollToNode(lastTitle)
            dragFromButton()
            assertTrue(compose.onNode(lastTitle).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom < bounds().top)
            list.performScrollToIndex(0)
            assertEquals(expandedWidth, bounds().width, 0f)
            val expandedCenter = bounds().center
            compose.onRoot().performTouchInput { click(expandedCenter) }
            compose.onNodeWithContentDescription("内容（必填）").assertIsDisplayed()
        } finally {
            runBlocking {
                repository.read().notes.filter { it.title.startsWith(prefix) }.forEach { repository.deleteNote(it.id) }
            }
        }
    }

    @Test
    fun homeDeadlineFiltersAreClearedWhenSwitchingToMemos() {
        val title = "首页范围测试 ${UUID.randomUUID()}"
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        runBlocking {
            repository.saveNote(NoteDraft.new(LocalDateTime.now(), repository.read().notePreferences)
                .copy(title = title, content = title, status = NoteStatus.NOTE))
        }
        try {
            for (label in listOf("超期 ", "7 日内 ")) {
                compose.onAllNodesWithText(label, substring = true).onFirst().performClick()
                compose.onNodeWithText(title).assertDoesNotExist()
                compose.onNodeWithText("备忘").performClick()
                compose.onNodeWithText(title).assertIsDisplayed()
                compose.onNodeWithText("首页").performClick()
            }
        } finally {
            runBlocking { repository.read().notes.filter { it.title == title }.forEach { repository.deleteNote(it.id) } }
        }
    }

    @Test
    fun statusFilterFollowsSelectedShortcutAndKeepsExplicitNone() {
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        val title = "状态筛选 ${UUID.randomUUID()}"
        try {
            runBlocking {
                repository.saveNote(NoteDraft.new(LocalDateTime.now(), repository.read().notePreferences)
                    .copy(title = title, content = title, status = NoteStatus.NOTE))
            }
            compose.onNodeWithText("记事").performClick()
            val statusAll = hasContentDescription("全选状态")
            val statusNone = hasContentDescription("全不选状态")
            val memoStatus = hasText("仅记录") and hasAnyAncestor(isDialog())
            val sheet = compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()))
            fun showStatusGroup() {
                compose.onNodeWithContentDescription("筛选记事").performClick()
                sheet.performScrollToNode(statusAll)
            }
            compose.onNodeWithText("待办").performClick()
            showStatusGroup()
            compose.onNodeWithText("3/3").assertIsDisplayed()
            val overdue = hasText("超期") and hasAnyAncestor(isDialog())
            sheet.performScrollToNode(overdue)
            compose.onNode(overdue).performClick().assertIsSelected()
            compose.onNodeWithText("应用筛选").performClick()
            compose.onNodeWithText("备忘").performClick()
            compose.onNodeWithText(title).assertIsDisplayed()

            showStatusGroup()
            sheet.performScrollToNode(memoStatus)
            compose.onNode(memoStatus).assertIsOn()
            sheet.performScrollToNode(statusNone)
            compose.onNode(statusNone).performClick()
            sheet.performScrollToNode(memoStatus)
            compose.onNode(memoStatus).assertIsOff()
            compose.onNodeWithText("应用筛选").performClick()
            compose.onNodeWithText(title).assertDoesNotExist()
            compose.onNodeWithText("全部").performClick()
            compose.onNodeWithText(title).assertDoesNotExist()
            compose.onNodeWithText("备忘").performClick()
            showStatusGroup()
            compose.onNode(statusAll).performClick()
            sheet.performScrollToNode(memoStatus)
            compose.onNode(memoStatus).assertIsOn()
            val anyDeadline = hasText("不限") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and
                hasAnyAncestor(isDialog())
            sheet.performScrollToNode(anyDeadline)
            compose.onNode(anyDeadline).assertIsSelected()
            compose.onNode(overdue).assertDoesNotExist()
            compose.onNodeWithText("应用筛选").performClick()
            compose.onNodeWithText(title).assertIsDisplayed()
        } finally {
            runBlocking { repository.read().notes.filter { it.title == title }.forEach { repository.deleteNote(it.id) } }
        }
    }

    @Test
    fun hiddenCategoriesCanBeSelectedUntilLeavingNotesAndRefreshWhenEdited() {
        val categoryName = "隐藏分类 ${UUID.randomUUID()}"
        val title = "隐藏置顶记事 ${UUID.randomUUID()}"
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        val category = runBlocking {
            repository.saveNoteCategory(null, categoryName, null, false, defaultHidden = true)
            repository.read().noteCategories.single { it.name == categoryName }
        }
        try {
            runBlocking {
                repository.saveNote(NoteDraft.new(LocalDateTime.now(), repository.read().notePreferences)
                    .copy(title = title, content = "搜索词", pinned = true, categoryId = category.id))
            }
            compose.onNodeWithText(title).assertDoesNotExist()
            compose.onNodeWithText("记事").performClick()
            compose.onNodeWithText("待办").performClick()
            val filter = compose.onNodeWithContentDescription("筛选记事")
            val sheet = compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()))
            val categoryRow = hasText(categoryName) and hasAnyAncestor(isDialog())
            val titleNode = hasText(title)
            fun scrollTo(matcher: SemanticsMatcher) = sheet.performScrollToNode(matcher)
            fun applyFilter() = compose.onNodeWithText("应用筛选").performClick()

            filter.assertIsNotSelected().performClick()
            scrollTo(categoryRow)
            compose.onNode(categoryRow).assertIsOff().performClick()
            applyFilter()
            filter.assertIsSelected()
            compose.onNode(titleNode).assertIsDisplayed().performClick()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNode(titleNode).assertIsDisplayed()

            filter.performClick()
            val none = hasContentDescription("全不选分类")
            scrollTo(none)
            compose.onNode(none).performClick()
            applyFilter()
            compose.onNode(titleNode).assertDoesNotExist()

            filter.performClick()
            val all = hasContentDescription("全选分类")
            scrollTo(all)
            compose.onNode(all).performClick()
            applyFilter()
            compose.onNode(titleNode).assertIsDisplayed()

            filter.performClick()
            compose.onNodeWithText("重置条件").performClick()
            scrollTo(categoryRow)
            compose.onNode(categoryRow).assertIsOff()
            applyFilter()
            filter.assertIsNotSelected()
            compose.onNode(titleNode).assertDoesNotExist()

            filter.performClick()
            scrollTo(categoryRow)
            compose.onNode(categoryRow).performClick()
            applyFilter()
            compose.onNodeWithText("首页").performClick()
            compose.onNode(titleNode).assertDoesNotExist()
            compose.onNodeWithText("记事").performClick()
            filter.assertIsNotSelected()
            compose.onNode(titleNode).assertDoesNotExist()

            runBlocking { repository.saveNoteCategory(category.id, category.name, null, false) }
            compose.onNodeWithText("待办").performClick()
            compose.waitUntilAtLeastOneExists(titleNode, 20_000)
            filter.assertIsNotSelected()
            compose.onNodeWithText("首页").performClick()
            compose.waitUntilAtLeastOneExists(titleNode, 20_000)
        } finally {
            runBlocking {
                repository.read().notes.filter { it.title == title }.forEach { repository.deleteNote(it.id) }
                repository.saveNoteCategory(category.id, category.name, null, true)
            }
        }
    }

    private fun waitForKeyboard(visible: Boolean) {
        val decor = compose.activity.window.decorView
        compose.waitUntil("note form has focus and IME visibility is $visible", 10_000) {
            compose.runOnUiThread {
                decor.hasWindowFocus() &&
                    ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == visible
            }
        }
    }
}
