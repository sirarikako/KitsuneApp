package com.kitsuneapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.kitsuneapp.data.EntryDraft
import com.kitsuneapp.data.EntryType
import com.kitsuneapp.data.MealDraft
import com.kitsuneapp.data.MealSlot
import com.kitsuneapp.data.NoteDraft
import com.kitsuneapp.data.NoteRange
import com.kitsuneapp.data.NoteStatus
import com.kitsuneapp.data.Scope
import com.kitsuneapp.data.WalletDraft
import com.kitsuneapp.data.saveEntry
import com.kitsuneapp.data.saveNote
import com.kitsuneapp.data.saveNoteCategory
import com.kitsuneapp.data.saveWallet
import com.kitsuneapp.data.updateNotePreferences
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * Runs only during the fixed-signature upgrade job on a fresh emulator.
 * The same signed instrumentation APK exercises Debug/Release and cross-version upgrades in turn.
 */
@OptIn(ExperimentalTestApi::class)
class FixedSigningUpgradeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun walletAndNotesSurviveVariantSwitch() {
        val phase = InstrumentationRegistry.getArguments().getString("kitsuneUpgradePhase")
        assumeTrue("Only run in fixed-signature upgrade verification", phase != null)
        assertTrue("Unknown upgrade phase: $phase", phase == "seed" || phase == "verify")
        val today = LocalDate.now()
        val walletName = "CI upgrade wallet"
        val entryNote = "升级验证账目"
        val mealDish = "升级验证午餐"
        val todoTitle = "CI upgrade todo"
        val memoTitle = "CI upgrade memo"
        val memoContent = "升级前写入\n保留多行正文"
        compose.waitUntilAtLeastOneExists(hasText("日常记录"), 20_000)
        val repository = runBlocking { (compose.activity.application as KitsuneApplication).repository() }
        runBlocking {
            if (phase == "seed") {
                assertTrue(repository.read().wallets.none { it.name == walletName })
                repository.saveWallet(WalletDraft(null, walletName, "JPY", "12345", 0, false, false))
                val afterWallet = repository.read()
                val seededWallet = afterWallet.wallets.single { it.name == walletName }
                val expenseCategory = afterWallet.categories.first { it.scope == Scope.EXPENSE && it.walletId == null }
                repository.saveEntry(
                    EntryDraft(
                        id = null,
                        date = today.toString(),
                        time = "12:00",
                        type = EntryType.EXPENSE,
                        walletId = seededWallet.id,
                        amount = "500",
                        categoryId = expenseCategory.id,
                        newCategory = "",
                        toWalletId = null,
                        toAmount = "",
                        originalExpenseId = null,
                        note = entryNote,
                    ),
                )
                repository.saveMeal(
                    MealDraft(
                        date = today.toString(),
                        slot = MealSlot.LUNCH,
                        atHome = true,
                        methodId = afterWallet.methods.first().id,
                        preparationIds = emptyList(),
                        newPreparations = emptyList(),
                        dishes = mealDish,
                        note = "番茄炒蛋",
                    ),
                )
                repository.saveNoteCategory(null, "升级验证分类", null, false, defaultHidden = true)
                val records = repository.read()
                assertTrue(records.notes.isEmpty())
                val hiddenCategoryId = records.noteCategories.single().id
                repository.saveNote(
                    NoteDraft(
                        recordedDate = "2026-11-29",
                        recordedTime = "10:30",
                        dueDate = null,
                        authorId = records.notePreferences.defaultAuthorId,
                        categoryId = hiddenCategoryId,
                        title = memoTitle,
                        content = memoContent,
                        status = NoteStatus.NOTE,
                        pinned = true,
                    ),
                )
                repository.saveNote(
                    NoteDraft(
                        recordedDate = "2026-11-30",
                        recordedTime = "09:15",
                        dueDate = today.plusDays(2).toString(),
                        authorId = records.notePreferences.defaultAuthorId,
                        categoryId = null,
                        title = todoTitle,
                        content = "待办正文",
                        status = NoteStatus.TODO,
                        pinned = false,
                    ),
                )
                repository.updateNotePreferences { it.copy(defaultRange = NoteRange.ALL, showCompletedInAll = true) }
            }
            val records = repository.read()
            val wallet = records.wallets.single { it.name == walletName }
            assertEquals("JPY", wallet.currencyCode)
            assertEquals(12345L, wallet.openingBalanceMinor)
            val entry = records.entries.single { it.note == entryNote }
            assertEquals(wallet.id, entry.walletId)
            assertEquals(500L, entry.amountMinor)
            val meal = records.meals.single { it.dishes == mealDish }
            assertEquals(MealSlot.LUNCH, meal.mealSlot)
            assertTrue(meal.plannedAtHome)
            val category = records.noteCategories.single { it.name == "升级验证分类" }
            assertTrue(category.defaultHidden)
            val memo = records.notes.single { it.title == memoTitle }
            assertEquals(memoContent, memo.content)
            assertEquals(NoteStatus.NOTE, memo.status)
            assertTrue(memo.pinned)
            assertEquals(category.id, memo.categoryId)
            val todo = records.notes.single { it.title == todoTitle }
            assertEquals(NoteStatus.TODO, todo.status)
            assertNull(todo.categoryId)
            assertEquals("本人", records.noteAuthors.single { it.id == memo.authorId }.name)
            assertEquals(NoteRange.ALL, records.notePreferences.defaultRange)
            assertTrue(records.notePreferences.showCompletedInAll)
        }
        compose.onNodeWithText("用餐").performClick()
        compose.waitUntilAtLeastOneExists(
            hasText(MealSlot.LUNCH.label) and hasText(mealDish, substring = true),
            20_000,
        )
        compose.onNodeWithText("记账").performClick()
        compose.waitUntilAtLeastOneExists(hasText(entryNote, substring = true), 20_000)
        compose.onNodeWithText("钱包").performClick()
        compose.waitUntilAtLeastOneExists(hasText("$walletName · JPY"), 20_000)
        compose.onNodeWithText("记事").performClick()
        compose.waitUntilAtLeastOneExists(hasText(todoTitle), 20_000)
        compose.onNodeWithText(memoTitle).assertDoesNotExist()
        if (phase == "verify") {
            compose.onNodeWithText("无期限").assertDoesNotExist()
            compose.onNodeWithText("未处理").assertDoesNotExist()
        }
        compose.onNodeWithContentDescription("筛选记事").performClick()
        val allCategories = hasContentDescription("全选分类")
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog())).performScrollToNode(allCategories)
        compose.onNode(allCategories).performClick()
        compose.onNodeWithText("应用筛选").performClick()
        compose.waitUntilAtLeastOneExists(hasText(memoTitle), 20_000)
    }
}
