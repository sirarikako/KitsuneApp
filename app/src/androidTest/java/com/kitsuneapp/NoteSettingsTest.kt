package com.kitsuneapp

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.kitsuneapp.backup.BackupCoordinator
import com.kitsuneapp.data.KitsuneDatabase
import com.kitsuneapp.data.NoteRange
import com.kitsuneapp.data.NoteSort
import com.kitsuneapp.data.Repository
import com.kitsuneapp.data.newId
import com.kitsuneapp.data.saveNoteAuthor
import com.kitsuneapp.feature.notes.NoteSettings
import com.kitsuneapp.ui.KitsuneTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class NoteSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var database: KitsuneDatabase
    private lateinit var repository: Repository
    private lateinit var model: AppViewModel
    private lateinit var authorId: String

    private val completed get() = compose.onAllNodes(isToggleable())[0]
    private val overview get() = compose.onAllNodes(isToggleable())[1]
    private val author get() = compose.onNodeWithContentDescription("默认记入者")
    private val range get() = compose.onNodeWithContentDescription("默认显示范围")
    private val sort get() = compose.onNodeWithContentDescription("默认排序")

    @Before
    fun setUp() {
        val app = compose.activity.application
        database = Room.inMemoryDatabaseBuilder(app, KitsuneDatabase::class.java).build()
        repository = Repository(database, newId())
        authorId = runBlocking {
            repository.initialize(true)
            repository.saveNoteAuthor(null, "测试记入者", null, false)
            repository.read().noteAuthors.single { it.name == "测试记入者" }.id
        }
        val backup = BackupCoordinator(app, repository)
        compose.activityRule.scenario.onActivity { activity ->
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppViewModel(app) { repository to backup } as T
            }
            model = ViewModelProvider(activity, factory)[AppViewModel::class.java]
        }
        compose.setContent {
            var showSettings by remember { mutableStateOf(true) }
            KitsuneTheme(null) {
                if (showSettings) NoteSettings(model, {}, { showSettings = false })
                else TextButton(onClick = { showSettings = true }) { Text("打开记事设置") }
            }
        }
        compose.waitUntil(20_000) { model.state.value.records != null }
    }

    @After
    fun tearDown() {
        compose.activityRule.scenario.onActivity { it.viewModelStore.clear() }
        database.close()
    }

    @Test
    fun allPreferencesStayEnabledAndSaveWhileAnEarlierWriteIsPending() {
        val before = runBlocking { repository.read() }
        pauseWrites {
            completed.performScrollTo().assertIsOff().performClick().assertIsOn().assertIsEnabled()
            assertTrue(model.isBusy)
            overview.assertIsOn().assertIsEnabled()
            author.assertIsEnabled()
            range.assertIsEnabled()
            sort.assertIsEnabled()

            overview.performScrollTo().performClick().assertIsOff()
            select(author, "测试记入者")
            select(range, "待办")
            select(sort, "期限")
            assertDisplayedPreferences()
            assertEquals(before, runBlocking { repository.read() })
        }

        compose.waitUntil(20_000) { !model.isBusy }
        val after = runBlocking { repository.read() }
        assertEquals(before.state.revision + 5, after.state.revision)
        assertEquals(before.notePreferences.copy(defaultAuthorId = authorId, defaultRange = NoteRange.PENDING,
            sort = NoteSort.DUE, showCompletedInAll = true, showHomeOverview = false), after.notePreferences)
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("打开记事设置").performClick()
        assertDisplayedPreferences()
    }

    @Test
    fun failedSwitchRevertsAndShowsAnErrorWhileTheNextSwitchStillSaves() {
        // Reject just this field's requested value inside the real write transaction.
        database.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER reject_completed_preference BEFORE UPDATE ON NotePreferences
            WHEN NEW.showCompletedInAll = 1 BEGIN SELECT RAISE(ABORT, 'test write failure'); END
        """.trimIndent())
        val before = runBlocking { repository.read() }

        pauseWrites {
            completed.performScrollTo().performClick().assertIsOn()
            overview.performScrollTo().assertIsEnabled().performClick().assertIsOff()
        }

        compose.waitUntil(20_000) { !model.isBusy }
        completed.assertIsOff().assertIsEnabled()
        overview.assertIsOff().assertIsEnabled()
        compose.onNodeWithText("无法保存记事设置，请重试").performScrollTo().assertIsDisplayed()
        val after = runBlocking { repository.read() }
        assertEquals(before.state.revision + 1, after.state.revision)
        assertEquals(before.notePreferences.copy(showHomeOverview = false), after.notePreferences)
    }

    private fun select(control: SemanticsNodeInteraction, option: String) {
        control.performScrollTo().performClick()
        compose.onNode(hasText(option) and hasAnyAncestor(isDialog())).performClick()
        control.assert(hasText(option))
    }

    private fun assertDisplayedPreferences() {
        author.assert(hasText("测试记入者"))
        range.assert(hasText("待办"))
        sort.assert(hasText("期限"))
        completed.assertIsOn()
        overview.assertIsOff()
    }

    private fun pauseWrites(test: () -> Unit) {
        runBlocking { repository.writes.lock() }
        try {
            test()
        } finally {
            repository.writes.unlock()
        }
    }
}
