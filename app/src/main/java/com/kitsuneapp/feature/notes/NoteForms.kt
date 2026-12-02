package com.kitsuneapp.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kitsuneapp.AppViewModel
import com.kitsuneapp.R
import com.kitsuneapp.data.*
import com.kitsuneapp.feature.settings.Setting
import com.kitsuneapp.ui.*
import java.time.LocalDate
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

private enum class NoteFormPicker { CATEGORY, STATUS, DUE, DATE, TIME, AUTHOR }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoteForm(records: Records, id: String?, now: LocalDateTime, model: AppViewModel, active: Boolean, back: () -> Unit) {
    val original = records.notes.find { it.id == id }
    val initial = rememberSaveable { original?.let(NoteDraft::edit) ?: NoteDraft.new(now, records.notePreferences) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    var picker by rememberSaveable { mutableStateOf<NoteFormPicker?>(null) }
    val dismiss = { picker = null }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val close = rememberNoteFormExit(draft != initial, active, busy, back)
    val authors = records.noteAuthors.filter { !it.archived || it.id == original?.authorId }
    val categories = records.noteCategories.filter { !it.archived || it.id == original?.categoryId }
    Column(Modifier.fillMaxSize()) {
        Header(if (id == null) "新增记事" else "编辑记事", back = close)
        if (id != null && original == null) {
            EmptyState("记事已不存在")
            return
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Paper(padding = 12) {
                Field("标题（选填）", draft.title, { draft = draft.copy(title = it) })
                Field("内容（必填）", draft.content, { draft = draft.copy(content = it) }, multiline = true, minLines = 3)
            }
            Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    NoteFormChoice("分类", categories.find { it.id == draft.categoryId }?.name ?: "未分类") {
                        picker = NoteFormPicker.CATEGORY
                    }
                    HorizontalDivider()
                    NoteFormChoice("状态", draft.status.label) { picker = NoteFormPicker.STATUS }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NoteFormChoice("期限", draft.dueDate ?: "无期限", Modifier.weight(1f),
                            icon = R.drawable.ks_calendar_days) { picker = NoteFormPicker.DUE }
                        if (draft.dueDate != null) {
                            IconButton({ draft = draft.copy(dueDate = null) }) {
                                Icon(designIcon(R.drawable.ks_x), "清空期限", Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        Text("记入日期时间", Modifier.align(Alignment.CenterVertically).padding(vertical = 8.dp))
                        Spacer(Modifier.weight(1f))
                        NoteFormValue("记入日期", draft.recordedDate, R.drawable.ks_calendar_days,
                            Modifier.width(IntrinsicSize.Max).clickable(role = Role.Button) { picker = NoteFormPicker.DATE })
                        NoteFormValue("记入时间", draft.recordedTime, R.drawable.ks_clock,
                            Modifier.width(IntrinsicSize.Max).clickable(role = Role.Button) { picker = NoteFormPicker.TIME })
                    }
                    HorizontalDivider()
                    NoteFormChoice("记入者", authors.find { it.id == draft.authorId }?.name ?: "请选择") {
                        picker = NoteFormPicker.AUTHOR
                    }
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(draft.pinned, role = Role.Checkbox, onValueChange = { draft = draft.copy(pinned = it) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("置顶", Modifier.weight(1f))
                        Checkbox(draft.pinned, onCheckedChange = null)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            SaveActions(busy, error, { model.save(onSuccess = back) { saveNote(draft) } })
        }
    }

    if (!active) return
    when (picker) {
        NoteFormPicker.CATEGORY -> SingleSelectSheet(
            "选择分类", draft.categoryId.orEmpty(), listOf(UNCATEGORIZED_NOTE) + categories.map { it.id }, { it },
            { key -> categories.find { it.id == key }?.name ?: "未分类" },
            { draft = draft.copy(categoryId = it.ifEmpty { null }) }, dismiss,
            secondary = { key -> "已停用".takeIf { categories.find { it.id == key }?.archived == true } },
        )
        NoteFormPicker.STATUS -> SingleSelectSheet(
            "选择状态", draft.status, NoteStatus.entries, { it.name }, { it.label },
            { draft = draft.copy(status = it) }, dismiss,
        )
        NoteFormPicker.DUE -> DateSelectionDialog("期限", draft.dueDate?.let(LocalDate::parse) ?: now.toLocalDate(), dismiss) {
            draft = draft.copy(dueDate = it.toString())
            dismiss()
        }
        NoteFormPicker.DATE -> DateSelectionDialog("记入日期", LocalDate.parse(draft.recordedDate), dismiss) {
            draft = draft.copy(recordedDate = it.toString())
            dismiss()
        }
        NoteFormPicker.TIME -> TimeSelectionDialog(draft.recordedTime, dismiss) { draft = draft.copy(recordedTime = it) }
        NoteFormPicker.AUTHOR -> SingleSelectSheet(
            "选择记入者", authors.find { it.id == draft.authorId }, authors, { it.id }, { it.name },
            { draft = draft.copy(authorId = it.id) }, dismiss,
            secondary = { "已停用".takeIf { _ -> it.archived } },
        )
        null -> Unit
    }
}

@Composable
private fun NoteFormChoice(
    label: String, value: String, modifier: Modifier = Modifier, icon: Int = R.drawable.ks_chevron_down,
    onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        NoteFormValue(null, value, icon, Modifier.weight(2f))
    }
}

@Composable
private fun NoteFormValue(label: String?, value: String, icon: Int, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = 48.dp).semantics { if (label != null) contentDescription = label }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        Text(value, Modifier.weight(1f, fill = false), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
        Icon(designIcon(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun NoteSettings(model: AppViewModel, open: (String) -> Unit, back: () -> Unit) {
    val settings by model.noteSettings.collectAsState(initial = model.noteSettingsSnapshot())
    val preferences = settings.preferences
    val authors = settings.authors.filterNot { it.archived }
    val authorIds = authors.map { it.id }
    val enabled = settings.enabled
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
            SheetSelect("默认记入者", preferences.defaultAuthorId.takeIf { it in authorIds }, authorIds,
                { id -> authors.first { it.id == id }.name },
                { id -> model.saveNotePreference { it.copy(defaultAuthorId = id) } }, enabled = enabled)
            Select("默认显示范围", preferences.defaultRange, NoteRange.entries, { it.label },
                { range -> model.saveNotePreference { it.copy(defaultRange = range) } }, enabled = enabled)
            Select("默认排序", preferences.sort, NoteSort.entries, { it.label },
                { sort -> model.saveNotePreference { it.copy(sort = sort) } }, enabled = enabled)
            Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Toggle("在「全部」显示已完成", preferences.showCompletedInAll, enabled = enabled) { checked ->
                        model.saveNotePreference { it.copy(showCompletedInAll = checked) }
                    }
                    HorizontalDivider()
                    Toggle("首页显示记事概览", preferences.showHomeOverview, enabled = enabled) { checked ->
                        model.saveNotePreference { it.copy(showHomeOverview = checked) }
                    }
                }
            }
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        }
    }
}

internal enum class NoteVocabulary(val label: String) { AUTHOR("记入者"), CATEGORY("记事分类") }

private data class NoteOption(
    val id: String, val name: String, val order: Int, val archived: Boolean, val defaultHidden: Boolean = false,
)

private fun NoteVocabulary.options(records: Records) = when (this) {
    NoteVocabulary.AUTHOR -> records.noteAuthors.map { NoteOption(it.id, it.name, it.sortOrder, it.archived) }
    NoteVocabulary.CATEGORY -> records.noteCategories.map { NoteOption(it.id, it.name, it.sortOrder, it.archived, it.defaultHidden) }
}

@Composable
internal fun NoteVocabularyPage(records: Records, kind: NoteVocabulary, open: (String) -> Unit, back: () -> Unit) {
    val options = remember(records.noteAuthors, records.noteCategories, kind) { kind.options(records) }
    val path = "noteOption/${kind.name}"
    Column {
        Header(kind.label, back = back)
        Form {
            if (options.isEmpty()) EmptyState("暂无${kind.label}")
            else Paper(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    options.forEachIndexed { index, option ->
                        if (index > 0) HorizontalDivider()
                        Setting(option.name, hint = "已停用".takeIf { option.archived }, statusIcon = {
                            if (option.defaultHidden) {
                                Icon(designIcon(R.drawable.ks_eye_off), "默认隐藏", Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }) { open("$path/${option.id}") }
                    }
                }
            }
            Primary("新增${kind.label}", { open("$path/-") }, Modifier.fillMaxWidth(), icon = designIcon(R.drawable.ks_plus))
        }
    }
}

@Composable
internal fun NoteVocabularyForm(
    records: Records, kind: NoteVocabulary, id: String?, model: AppViewModel, active: Boolean, back: () -> Unit,
) {
    val options = remember(records.noteAuthors, records.noteCategories, kind) { kind.options(records) }
    val original = options.find { it.id == id }
    val initialName = original?.name.orEmpty()
    val initialOrder = (original?.order ?: nextSortOrder(options.maxOfOrNull { it.order })).toString()
    val initialArchived = original?.archived ?: false
    val initialDefaultHidden = original?.defaultHidden ?: false
    var name by rememberSaveable { mutableStateOf(initialName) }
    var order by rememberSaveable { mutableStateOf(initialOrder) }
    var archived by rememberSaveable { mutableStateOf(initialArchived) }
    var defaultHidden by rememberSaveable { mutableStateOf(initialDefaultHidden) }
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val dirty = name != initialName || order != initialOrder || archived != initialArchived ||
        defaultHidden != initialDefaultHidden
    val close = rememberNoteFormExit(dirty, active, busy, back)
    Column {
        Header((if (id == null) "新增" else "编辑") + kind.label, back = close)
        if (id != null && original == null) EmptyState("此项目已不存在")
        else Form {
            Field("名称", name, { name = it }, placeholder = "输入名称")
            Field("排序（数字越小越靠前）", order, { order = it }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = "留空使用原有顺序或追加到末尾")
            Toggle("停用", archived, enabled = !busy) { archived = it }
            if (kind == NoteVocabulary.CATEGORY) {
                Column {
                    Toggle("默认隐藏", defaultHidden, enabled = !busy) { defaultHidden = it }
                    Secondary("该分类的记事默认不在列表中显示，可通过筛选手动查看。")
                }
            }
            if (id != null) Secondary("已有记事会保留此引用")
            SaveActions(busy, error, {
                model.save(onSuccess = back) {
                    val sort = order.trim().takeIf(String::isNotEmpty)?.let {
                        requireNotNull(it.toIntOrNull()) { "排序必须为非负整数" }
                    }
                    when (kind) {
                        NoteVocabulary.AUTHOR -> saveNoteAuthor(id, name, sort, archived)
                        NoteVocabulary.CATEGORY -> saveNoteCategory(id, name, sort, archived, defaultHidden)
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
