package com.kitsuneapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.kitsuneapp.data.deleteNote
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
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
            compose.onNodeWithText("新增记事").performClick()
            val contentField = compose.onNodeWithContentDescription("内容（必填）")
            contentField.performTextInput(body)
            contentField.assert(hasText(body))
            dismissKeyboard()
            compose.onNodeWithText("保存").performScrollTo().assertIsDisplayed().performClick()
            val title = body.substringBefore('\n')
            compose.waitUntilAtLeastOneExists(hasText(title), 20_000)
            compose.onNodeWithText(title).performClick()
            compose.onNodeWithText(body).assertIsDisplayed()
            compose.onNodeWithContentDescription("编辑记事").performClick()
            val titleField = compose.onNodeWithContentDescription("标题（选填）")
            titleField.performTextInput("已编辑的记事")
            titleField.assert(hasText("已编辑的记事"))
            dismissKeyboard()
            compose.onNodeWithContentDescription("返回").performClick()
            compose.onNodeWithText("继续编辑").performClick()
            compose.onNodeWithText("保存").performScrollTo().assertIsDisplayed().performClick()
            compose.waitUntilAtLeastOneExists(hasText("已编辑的记事"), 20_000)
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

    private fun dismissKeyboard() {
        closeSoftKeyboard()
        val decor = compose.activity.window.decorView
        compose.waitUntil("note form has focus and the keyboard is hidden", 10_000) {
            compose.runOnUiThread {
                decor.hasWindowFocus() &&
                    ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == false
            }
        }
    }
}
