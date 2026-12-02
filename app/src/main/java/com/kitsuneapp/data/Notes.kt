package com.kitsuneapp.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.Serializable
import java.time.LocalDateTime

enum class NoteStatus(val label: String) {
    TODO("未处理"), IN_PROGRESS("处理中"), ON_HOLD("保留中"), DONE("已完成"), NOTE("仅记录");

    val pending get() = this == TODO || this == IN_PROGRESS || this == ON_HOLD
}

enum class NoteRange(val label: String) { ALL("全部"), PENDING("待办"), MEMOS("备忘"), DONE("完成") }
enum class NoteSort(val label: String) {
    PRIORITY("默认优先级"), RECORDED("记入日期"), DUE("期限"), UPDATED("最后更新时间"),
}

internal const val SELF_NOTE_AUTHOR_ID = "30000000-0000-4000-8000-000000000001"

@Entity(indices = [Index(value = ["normalizedName"], unique = true)])
data class NoteAuthor(
    @PrimaryKey val id: String,
    val name: String,
    val normalizedName: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: String,
    val updatedAt: String,
)

@Entity(indices = [Index(value = ["normalizedName"], unique = true)])
data class NoteCategory(
    @PrimaryKey val id: String,
    val name: String,
    val normalizedName: String,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: String,
    val updatedAt: String,
    @ColumnInfo(defaultValue = "0") val defaultHidden: Boolean = false,
)

@Entity(
    foreignKeys = [
        ForeignKey(entity = NoteAuthor::class, parentColumns = ["id"], childColumns = ["authorId"], deferred = true),
        ForeignKey(entity = NoteCategory::class, parentColumns = ["id"], childColumns = ["categoryId"], deferred = true),
    ],
    indices = [Index("authorId"), Index("categoryId")],
)
data class NoteRecord(
    @PrimaryKey val id: String,
    val recordedDate: String,
    val recordedTime: String,
    val dueDate: String?,
    val authorId: String,
    val categoryId: String?,
    val title: String,
    val content: String,
    val status: NoteStatus,
    val pinned: Boolean,
    val completedAt: String?,
    val createdAt: String,
    val updatedAt: String,
)

@Entity(
    foreignKeys = [
        ForeignKey(entity = NoteAuthor::class, parentColumns = ["id"], childColumns = ["defaultAuthorId"], deferred = true),
    ],
    indices = [Index("defaultAuthorId")],
)
data class NotePreferences(
    @PrimaryKey val key: Int = 0,
    val defaultAuthorId: String = SELF_NOTE_AUTHOR_ID,
    val defaultRange: NoteRange = NoteRange.ALL,
    val sort: NoteSort = NoteSort.PRIORITY,
    val showCompletedInAll: Boolean = false,
    val showHomeOverview: Boolean = true,
)

data class NoteDraft(
    val id: String? = null,
    val recordedDate: String,
    val recordedTime: String,
    val dueDate: String? = null,
    val authorId: String,
    val categoryId: String? = null,
    val title: String = "",
    val content: String = "",
    val status: NoteStatus = NoteStatus.TODO,
    val pinned: Boolean = false,
) : Serializable {
    companion object {
        fun new(now: LocalDateTime, preferences: NotePreferences) = NoteDraft(
            recordedDate = now.toLocalDate().toString(),
            recordedTime = now.toLocalTime().withSecond(0).withNano(0).toString(),
            authorId = preferences.defaultAuthorId,
        )

        fun edit(note: NoteRecord) = NoteDraft(
            note.id, note.recordedDate, note.recordedTime, note.dueDate, note.authorId,
            note.categoryId, note.title, note.content, note.status, note.pinned,
        )
    }
}

internal fun initialNoteAuthor(now: String) =
    NoteAuthor(SELF_NOTE_AUTHOR_ID, "本人", "本人", 0, false, now, now)

internal fun validateNoteText(title: String, content: String) {
    validateField("标题", title)
    require(content.isNotBlank()) { "请填写记事内容" }
    validateField("内容", content)
}

internal fun validateNoteCompletion(status: NoteStatus, completedAt: String?) {
    require((status == NoteStatus.DONE) == (completedAt != null)) { "已完成状态和完成时间必须一致" }
}

internal fun validateNoteCategoryName(clean: String) {
    require(normalizedName(clean) != "未分类") { "“未分类”是保留名称" }
}
