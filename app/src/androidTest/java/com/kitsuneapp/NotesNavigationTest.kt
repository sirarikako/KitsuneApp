package com.kitsuneapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.kitsuneapp.data.NoteDraft
import com.kitsuneapp.data.NoteStatus
import com.kitsuneapp.data.deleteNote
import com.kitsuneapp.data.saveNote
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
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
            compose.onNodeWithText("新增记事").performClick()
            val contentField = compose.onNodeWithContentDescription("内容（必填）")
            contentField.performTouchInput { click() }
            contentField.performTextInput(body)
            contentField.assert(hasText(body))
            waitForKeyboard(visible = true)
            compose.onNodeWithText("保存").assertIsDisplayed().performTouchInput { click() }
            val title = body.substringBefore('\n')
            compose.waitUntilAtLeastOneExists(hasText(title), 20_000)
            compose.onNodeWithText(title).performClick()
            compose.onNodeWithText(body).assertIsDisplayed()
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
            val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
            runBlocking { repository.read().notes.filter { it.content == body }.forEach { repository.deleteNote(it.id) } }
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
