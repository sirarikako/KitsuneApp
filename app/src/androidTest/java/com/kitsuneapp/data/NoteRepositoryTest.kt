package com.kitsuneapp.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

class NoteRepositoryTest {
    private lateinit var database: KitsuneDatabase
    private lateinit var repository: Repository
    private var changes = 0

    @Before
    fun initialize() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, KitsuneDatabase::class.java).build()
        repository = Repository(database, newId()) { changes++ }
        repository.initialize(true)
    }

    @After
    fun close() = database.close()

    @Test
    fun validatesDefaultsAndTracksCompletionWithoutRewritingIt() = runBlocking {
        val initial = repository.read()
        val draft = NoteDraft.new(LocalDateTime.of(2026, 11, 29, 0, 5, 20), initial.notePreferences)
        assertEquals("本人", initial.noteAuthors.single().name)
        assertEquals(draft.authorId, initial.noteAuthors.single().id)
        assertEquals("2026-11-29", draft.recordedDate)
        assertEquals("00:05", draft.recordedTime)
        assertEquals(NoteStatus.TODO, draft.status)
        assertNull(draft.dueDate)
        assertFalse(draft.pinned)

        assertTrue(runCatching { repository.saveNote(draft.copy(content = " \n\t")) }.isFailure)
        assertEquals(initial, repository.read())
        repository.saveNote(draft.copy(content = "第一行\n第二行", status = NoteStatus.ON_HOLD))
        val id = repository.read().notes.single().id
        repository.setNotePinned(id, true)
        repository.setNoteCompleted(id, true)
        val completed = repository.read().notes.single()
        assertEquals(NoteStatus.DONE, completed.status)
        assertNotNull(completed.completedAt)
        assertTrue(completed.pinned)
        assertFalse(repository.saveNote(NoteDraft.edit(completed)))
        repository.saveNote(NoteDraft.edit(completed).copy(title = "标题"))
        assertEquals(completed.completedAt, repository.read().notes.single().completedAt)
        repository.setNoteCompleted(id, false)
        val reopened = repository.read().notes.single()
        assertEquals(NoteStatus.TODO, reopened.status)
        assertNull(reopened.completedAt)
        repository.saveNote(NoteDraft.edit(reopened).copy(status = NoteStatus.NOTE))
        assertFalse(repository.setNoteCompleted(id, true))
        repository.deleteNote(id)
        val result = repository.read()
        assertEquals(emptyList<NoteRecord>(), result.notes)
        assertEquals(initial.state.arrayElements, result.state.arrayElements)
        assertEquals(initial.state.revision + changes, result.state.revision)
        assertEquals(7, changes)
    }

    @Test
    fun retainsArchivedReferencesAndChangesTheDefaultAtomically() = runBlocking {
        val initial = repository.read()
        val self = initial.noteAuthors.single()
        assertTrue(runCatching { repository.saveNoteAuthor(self.id, self.name, null, true) }.isFailure)
        assertEquals(initial, repository.read())
        repository.saveNoteAuthor(null, "  Café  ", null, false)
        assertTrue(runCatching { repository.saveNoteAuthor(null, "cafe\u0301", null, false) }.isFailure)
        val other = repository.read().noteAuthors.last()
        repository.saveNoteCategory(null, "工作", null, false)
        val category = repository.read().noteCategories.single()
        val draft = NoteDraft.new(LocalDateTime.of(2026, 11, 29, 12, 0), initial.notePreferences)
            .copy(content = "旧记录", categoryId = category.id)
        repository.saveNote(draft)
        repository.saveNoteAuthor(self.id, self.name, 9, true)
        repository.saveNoteCategory(category.id, category.name, 8, true)
        val archived = repository.read()
        assertEquals(other.id, archived.notePreferences.defaultAuthorId)
        assertTrue(runCatching { repository.saveNote(draft) }.isFailure)
        assertTrue(runCatching { repository.saveNote(draft.copy(authorId = other.id)) }.isFailure)
        assertEquals(archived, repository.read())
        repository.saveNote(NoteDraft.edit(archived.notes.single()).copy(title = "保留引用"))
        val updated = repository.read().notes.single()
        assertEquals(self.id, updated.authorId)
        assertEquals(category.id, updated.categoryId)
        repository.initialize(false)
        assertEquals(2, repository.read().noteAuthors.size)
    }
}
