package com.kitsuneapp.data

suspend fun Repository.saveNote(draft: NoteDraft) = change {
    val original = draft.id?.let { requireNotNull(dao.note(it)) { "记事已不存在" } }
    val author = requireNotNull(dao.noteAuthor(draft.authorId)) { "记入者已不存在" }
    require(!author.archived || author.id == original?.authorId) { "请选择可用的记入者" }
    draft.categoryId?.let { id ->
        val category = requireNotNull(dao.noteCategory(id)) { "记事分类已不存在" }
        require(!category.archived || id == original?.categoryId) { "请选择可用的分类" }
    }
    val title = draft.title.trim()
    validateNoteText(title, draft.content)
    val now = utcNow()
    val note = NoteRecord(
        original?.id ?: newId(), validateDate(draft.recordedDate), validateTime(draft.recordedTime),
        draft.dueDate?.let(::validateDate), author.id, draft.categoryId, title, draft.content,
        draft.status, draft.pinned, completionTime(draft.status, original, now),
        original?.createdAt ?: now, now,
    )
    if (original != null && note.copy(updatedAt = original.updatedAt) == original) return@change false
    dao.put(note)
    true
}

suspend fun Repository.setNoteCompleted(id: String, completed: Boolean) = change {
    val note = requireNotNull(dao.note(id)) { "记事已不存在" }
    val status = when {
        completed && note.status.pending -> NoteStatus.DONE
        !completed && note.status == NoteStatus.DONE -> NoteStatus.TODO
        else -> return@change false
    }
    val now = utcNow()
    dao.put(note.copy(status = status, completedAt = completionTime(status, note, now), updatedAt = now))
    true
}

private fun completionTime(status: NoteStatus, previous: NoteRecord?, now: String): String? =
    if (status == NoteStatus.DONE) previous?.completedAt ?: now else null

suspend fun Repository.setNotePinned(id: String, pinned: Boolean) = change {
    val note = requireNotNull(dao.note(id)) { "记事已不存在" }
    if (note.pinned == pinned) return@change false
    dao.put(note.copy(pinned = pinned, updatedAt = utcNow()))
    true
}

suspend fun Repository.deleteNote(id: String) = change { dao.deleteNote(id) > 0 }

suspend fun Repository.saveNoteAuthor(id: String?, name: String, order: Int?, archived: Boolean) = change {
    val original = id?.let { requireNotNull(dao.noteAuthor(it)) { "记入者已不存在" } }
    val clean = cleanName(name)
    val normalized = normalizedName(clean)
    require(dao.noteAuthorByName(normalized)?.id.let { it == null || it == id }) { "已有同名记入者" }
    val sort = order ?: original?.sortOrder ?: nextSortOrder(dao.maxNoteAuthorOrder())
    require(sort >= 0) { "排序必须为非负整数" }
    val now = utcNow()
    val author = NoteAuthor(id ?: newId(), clean, normalized, sort, archived, original?.createdAt ?: now, now)
    if (original != null && author.copy(updatedAt = original.updatedAt) == original) return@change false
    dao.put(author)
    if (archived) {
        val replacement = requireNotNull(dao.activeNoteAuthor()) { "至少保留一个可用记入者" }
        val preferences = checkNotNull(dao.notePreferences())
        if (preferences.defaultAuthorId == author.id) dao.put(preferences.copy(defaultAuthorId = replacement.id))
    }
    true
}

suspend fun Repository.saveNoteCategory(
    id: String?, name: String, order: Int?, archived: Boolean, defaultHidden: Boolean = false,
) = change {
    val original = id?.let { requireNotNull(dao.noteCategory(it)) { "记事分类已不存在" } }
    val clean = cleanName(name)
    val normalized = normalizedName(clean)
    validateNoteCategoryName(clean)
    require(dao.noteCategoryByName(normalized)?.id.let { it == null || it == id }) { "已有同名记事分类" }
    val sort = order ?: original?.sortOrder ?: nextSortOrder(dao.maxNoteCategoryOrder())
    require(sort >= 0) { "排序必须为非负整数" }
    val now = utcNow()
    val category = NoteCategory(id ?: newId(), clean, normalized, sort, archived, original?.createdAt ?: now, now, defaultHidden)
    if (original != null && category.copy(updatedAt = original.updatedAt) == original) return@change false
    dao.put(category)
    true
}

internal suspend fun Repository.updateNotePreferences(update: (NotePreferences) -> NotePreferences): DataState {
    lateinit var previous: DataState
    val changed = change { state ->
        previous = state
        val original = checkNotNull(dao.notePreferences())
        val preferences = update(original)
        require(preferences.key == original.key && dao.noteAuthor(preferences.defaultAuthorId)?.archived == false) {
            "请选择可用的默认记入者"
        }
        if (original == preferences) return@change false
        dao.put(preferences)
        true
    }
    return if (changed) previous.copy(revision = previous.revision + 1) else previous
}
