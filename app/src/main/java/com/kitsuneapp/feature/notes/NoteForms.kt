package com.kitsuneapp.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kitsuneapp.AppViewModel
import com.kitsuneapp.R
import com.kitsuneapp.data.*
import com.kitsuneapp.feature.settings.Setting
import com.kitsuneapp.ui.*
import java.time.LocalDateTime

@Composable
internal fun NoteDetail(
    records: Records, id: String, now: LocalDateTime, model: AppViewModel, open: (String) -> Unit, back: () -> Unit,
) {
    val note = records.notes.find { it.id == id }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    var deleting by rememberSaveable { mutableStateOf(false) }
    Column {
        Header("记事详情", back = back, action = {
            if (note != null) SquareIcon(designIcon(R.drawable.ks_pencil), "编辑记事", enabled = !busy) {
                open("noteForm/$id")
            }
        })
        if (note == null) EmptyState("记事已不存在")
        else Form {
            Paper {
                if (note.title.isNotEmpty()) Text(note.title, style = MaterialTheme.typography.titleLarge)
                Text(note.content, style = MaterialTheme.typography.bodyLarge)
            }
            Paper {
                Secondary("记入 ${note.recordedDate} ${note.recordedTime}")
                Secondary("记入者 · ${records.noteAuthors.find { it.id == note.authorId }?.name.orEmpty()}")
                Secondary("分类 · ${records.noteCategories.find { it.id == note.categoryId }?.name ?: "未分类"}")
                Secondary("状态 · ${note.status.label}")
                NoteDeadline(note, now.toLocalDate())
                note.completedAt?.let {
                    Secondary("完成于 " + java.time.Instant.parse(it).atZone(java.time.ZoneId.systemDefault())
                        .toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")))
                }
            }
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(if (note.pinned) "取消置顶" else "置顶", {
                    model.save { setNotePinned(id, !note.pinned) }
                }, Modifier.weight(1f), enabled = !busy, selected = note.pinned)
                if (note.status != NoteStatus.NOTE) {
                    val done = note.status == NoteStatus.DONE
                    Choice(if (done) "恢复为未处理" else "标记完成", {
                        model.save { setNoteCompleted(id, !done) }
                    }, Modifier.weight(1f), enabled = !busy)
                }
            }
            DeleteAction("删除记事", { deleting = true }, enabled = !busy)
        }
    }
    if (deleting && note != null) ConfirmDelete("删除「${note.displayTitle.take(60)}」？", { deleting = false }, {
        deleting = false
        model.save(onSuccess = back) { deleteNote(id) }
    })
}

@Composable
internal fun NoteForm(records: Records, id: String?, now: LocalDateTime, model: AppViewModel, active: Boolean, back: () -> Unit) {
    val original = records.notes.find { it.id == id }
    val initial = rememberSaveable { original?.let(NoteDraft::edit) ?: NoteDraft.new(now, records.notePreferences) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val close = rememberNoteFormExit(draft != initial, active, busy, back)
    val authors = records.noteAuthors.filter { !it.archived || it.id == original?.authorId }
    val categories = records.noteCategories.filter { !it.archived || it.id == original?.categoryId }
    Column {
        Header(if (id == null) "新增记事" else "编辑记事", back = close)
        if (id != null && original == null) EmptyState("记事已不存在")
        else Form {
            Field("标题（选填）", draft.title, { draft = draft.copy(title = it) })
            Field("内容（必填）", draft.content, { draft = draft.copy(content = it) }, multiline = true, minLines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateControl("记入日期", draft.recordedDate, { draft = draft.copy(recordedDate = it) }, Modifier.weight(1f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FieldLabel("记入时间")
                    TimeControl(draft.recordedTime, { draft = draft.copy(recordedTime = it) }, Modifier.fillMaxWidth())
                }
            }
            DateControl("期限", draft.dueDate.orEmpty(), { draft = draft.copy(dueDate = it.ifEmpty { null }) },
                allowEmpty = true, emptyLabel = "无期限")
            SheetSelect("记入者", draft.authorId, authors.map { it.id },
                { id -> authors.first { it.id == id }.name }, { draft = draft.copy(authorId = it) },
                secondary = { id -> "已停用".takeIf { authors.first { it.id == id }.archived } },
                currentLabel = authors.find { it.id == draft.authorId }?.name ?: "请选择")
            SheetSelect("分类", draft.categoryId.orEmpty(), listOf(UNCATEGORIZED_NOTE) + categories.map { it.id },
                { id -> categories.find { it.id == id }?.name ?: "未分类" },
                { draft = draft.copy(categoryId = it.ifEmpty { null }) },
                secondary = { id -> "已停用".takeIf { categories.find { it.id == id }?.archived == true } })
            Select("状态", draft.status, NoteStatus.entries, { it.label }, { draft = draft.copy(status = it) })
            MultiSelectionRow("置顶", draft.pinned, { draft = draft.copy(pinned = !draft.pinned) })
            SaveActions(busy, error, { model.save(onSuccess = back) { saveNote(draft) } })
        }
    }
}

@Composable
internal fun NoteSettings(records: Records, model: AppViewModel, open: (String) -> Unit, back: () -> Unit) {
    val preferences = records.notePreferences
    val authors = records.noteAuthors.filterNot { it.archived }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    Column {
        Header("记事设置", back = back)
        Form {
            Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Setting("记事分类", designIcon(R.drawable.ks_tags)) { open("noteVocabulary/CATEGORY") }
                    HorizontalDivider()
                    Setting("记入者", designIcon(R.drawable.ks_notebook_pen)) { open("noteVocabulary/AUTHOR") }
                }
            }
            SheetSelect("默认记入者", preferences.defaultAuthorId, authors.map { it.id },
                { id -> authors.first { it.id == id }.name },
                { id -> model.save { updateNotePreferences { it.copy(defaultAuthorId = id) } } },
                enabled = !busy)
            Select("默认显示范围", preferences.defaultRange, NoteRange.entries, { it.label },
                { range -> model.save { updateNotePreferences { it.copy(defaultRange = range) } } }, enabled = !busy)
            Select("默认排序", preferences.sort, NoteSort.entries, { it.label },
                { sort -> model.save { updateNotePreferences { it.copy(sort = sort) } } }, enabled = !busy)
            Paper {
                MultiSelectionRow("在「全部」显示已完成", preferences.showCompletedInAll, {
                    if (!busy) model.save { updateNotePreferences { it.copy(showCompletedInAll = !it.showCompletedInAll) } }
                })
                MultiSelectionRow("首页显示记事概览", preferences.showHomeOverview, {
                    if (!busy) model.save { updateNotePreferences { it.copy(showHomeOverview = !it.showHomeOverview) } }
                })
            }
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        }
    }
}

internal enum class NoteVocabulary(val label: String) { AUTHOR("记入者"), CATEGORY("记事分类") }

private data class NoteOption(val id: String, val name: String, val order: Int, val archived: Boolean)

private fun NoteVocabulary.options(records: Records) = when (this) {
    NoteVocabulary.AUTHOR -> records.noteAuthors.map { NoteOption(it.id, it.name, it.sortOrder, it.archived) }
    NoteVocabulary.CATEGORY -> records.noteCategories.map { NoteOption(it.id, it.name, it.sortOrder, it.archived) }
}

@Composable
internal fun NoteVocabularyPage(records: Records, kind: NoteVocabulary, open: (String) -> Unit, back: () -> Unit) {
    val options = remember(records.noteAuthors, records.noteCategories, kind) { kind.options(records) }
    val path = "noteOption/${kind.name}"
    Column {
        Header(kind.label, back = back, action = {
            SquareIcon(designIcon(R.drawable.ks_plus), "新增${kind.label}") { open("$path/-") }
        })
        Form {
            if (options.isEmpty()) EmptyState("暂无${kind.label}")
            else Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    options.forEachIndexed { index, option ->
                        if (index > 0) HorizontalDivider()
                        Setting(option.name, hint = "已停用".takeIf { option.archived }) { open("$path/${option.id}") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NoteVocabularyForm(
    records: Records, kind: NoteVocabulary, id: String?, model: AppViewModel, active: Boolean, back: () -> Unit,
) {
    val original = remember(records.noteAuthors, records.noteCategories, kind, id) { kind.options(records).find { it.id == id } }
    val initialName = original?.name.orEmpty()
    val initialOrder = original?.order?.toString().orEmpty()
    val initialArchived = original?.archived ?: false
    var name by rememberSaveable { mutableStateOf(initialName) }
    var order by rememberSaveable { mutableStateOf(initialOrder) }
    var archived by rememberSaveable { mutableStateOf(initialArchived) }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val close = rememberNoteFormExit(name != initialName || order != initialOrder || archived != initialArchived, active, busy, back)
    Column {
        Header((if (id == null) "新增" else "编辑") + kind.label, back = close)
        if (id != null && original == null) EmptyState("此项目已不存在")
        else Form {
            Field("名称", name, { name = it })
            Field("排序", order, { order = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = "留空使用原有顺序或追加到末尾")
            if (id != null) MultiSelectionRow("停用", archived, { archived = !archived },
                secondary = "已有记事会保留此引用")
            SaveActions(busy, error, {
                model.save(onSuccess = back) {
                    val sort = order.trim().takeIf(String::isNotEmpty)?.let {
                        requireNotNull(it.toIntOrNull()) { "排序必须为非负整数" }
                    }
                    when (kind) {
                        NoteVocabulary.AUTHOR -> saveNoteAuthor(id, name, sort, archived)
                        NoteVocabulary.CATEGORY -> saveNoteCategory(id, name, sort, archived)
                    }
                }
            })
        }
    }
}

@Composable
private fun rememberNoteFormExit(dirty: Boolean, active: Boolean, busy: Boolean, back: () -> Unit): () -> Unit {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val request = { if (!busy) { if (dirty) confirm = true else back() } }
    BackHandler(active, request)
    if (confirm && active) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("放弃未保存的更改？") },
        confirmButton = { TextButton({ confirm = false; back() }) { Text("放弃更改") } },
        dismissButton = { TextButton({ confirm = false }) { Text("继续编辑") } },
    )
    return request
}
