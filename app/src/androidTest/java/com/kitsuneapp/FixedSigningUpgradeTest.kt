package com.kitsuneapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.kitsuneapp.data.NoteDraft
import com.kitsuneapp.data.NoteRange
import com.kitsuneapp.data.NoteStatus
import com.kitsuneapp.data.WalletDraft
import com.kitsuneapp.data.saveNote
import com.kitsuneapp.data.saveNoteCategory
import com.kitsuneapp.data.saveWallet
import com.kitsuneapp.data.updateNotePreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Runs only during the fixed-signature upgrade job on a fresh emulator.
 * The same signed instrumentation APK exercises Debug and Release in turn.
 */
@OptIn(ExperimentalTestApi::class)
class FixedSigningUpgradeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun walletAndNotesSurviveVariantSwitch() {
        val phase = InstrumentationRegistry.getArguments().getString("kitsuneUpgradePhase")
        assumeTrue("Only run in fixed-signature upgrade verification", phase != null)
        assertTrue("Unknown upgrade phase: $phase", phase == "seed" || phase == "verify")
        val name = "CI upgrade wallet"
        val noteTitle = "CI upgrade note"
        val noteContent = "升级前写入\n保留多行正文"
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        runBlocking {
            if (phase == "seed") {
                assertTrue(repository.read().wallets.none { it.name == name })
                repository.saveWallet(WalletDraft(null, name, "JPY", "12345", 0, false, false))
                repository.saveNoteCategory(null, "升级验证分类", null, false, defaultHidden = true)
                val records = repository.read()
                assertTrue(records.notes.isEmpty())
                repository.saveNote(NoteDraft(recordedDate = "2026-11-29", recordedTime = "10:30",
                    authorId = records.notePreferences.defaultAuthorId, categoryId = records.noteCategories.single().id,
                    title = noteTitle, content = noteContent, status = NoteStatus.NOTE, pinned = true))
                repository.updateNotePreferences { it.copy(defaultRange = NoteRange.MEMOS) }
            }
            val wallet = repository.read().wallets.single { it.name == name }
            assertEquals("JPY", wallet.currencyCode)
            assertEquals(12345L, wallet.openingBalanceMinor)
            val records = repository.read()
            val note = records.notes.single()
            assertEquals(noteTitle, note.title)
            assertEquals(noteContent, note.content)
            assertEquals(NoteStatus.NOTE, note.status)
            assertTrue(note.pinned)
            val category = records.noteCategories.single { it.id == note.categoryId }
            assertEquals("升级验证分类", category.name)
            assertTrue(category.defaultHidden)
            assertEquals("本人", records.noteAuthors.single { it.id == note.authorId }.name)
            assertEquals(NoteRange.MEMOS, records.notePreferences.defaultRange)
        }
        compose.onNodeWithText("记账").performClick()
        compose.onNodeWithText("钱包").performClick()
        compose.waitUntilAtLeastOneExists(hasText("$name · JPY"), 20_000)
        compose.onNodeWithText("记事").performClick()
        compose.onNodeWithText(noteTitle).assertDoesNotExist()
        compose.onNodeWithContentDescription("筛选记事").performClick()
        val allCategories = hasContentDescription("全选分类")
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog())).performScrollToNode(allCategories)
        compose.onNode(allCategories).performClick()
        compose.onNodeWithText("应用筛选").performClick()
        compose.waitUntilAtLeastOneExists(hasText(noteTitle), 20_000)
    }
}
