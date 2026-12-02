package com.kitsuneapp.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kitsuneapp.AppViewModel
import com.kitsuneapp.R
import com.kitsuneapp.data.*
import com.kitsuneapp.ui.*
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotesPage(
    records: Records,
    today: LocalDate,
    range: NoteRange,
    changeRange: (NoteRange) -> Unit,
    filter: NoteFilter,
    changeFilter: (NoteFilter) -> Unit,
    model: AppViewModel,
    open: (String) -> Unit,
    viewNote: (String) -> Unit,
) {
    val preferences = records.notePreferences
    var showFilter by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    var selectedSort by rememberSaveable(preferences.sort) { mutableStateOf<NoteSort?>(null) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    val sort = selectedSort ?: preferences.sort
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val listState = rememberLazyListState()
    val categoryOptions = remember(records.noteCategories) { allNoteCategories(records.noteCategories) }
    val defaultCategories = remember(records.noteCategories) { defaultNoteCategories(records.noteCategories) }
    val filterActive = filter.hasConditions(defaultCategories, categoryOptions)
    val visible = remember(records.notes, range, preferences.showCompletedInAll, filter, sort, today, defaultCategories) {
        records.notes.asSequence()
            .filter { it.inRange(range, preferences.showCompletedInAll) && filter.matches(it, today, defaultCategories) }
            .sortedWith(noteOrder(sort, today)).toList()
    }
    val authorNames = remember(records.noteAuthors) { records.noteAuthors.associate { it.id to it.name } }
    val categoryNames = remember(records.noteCategories) { records.noteCategories.associate { it.id to it.name } }
    // The scroll position returns with the page and resets only when its query changes in place.
    var viewKey by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(range, filter, sort) {
        val next = "$range/$filter/$sort"
        if (viewKey.isNotEmpty() && viewKey != next) listState.scrollToItem(0)
        viewKey = next
    }
    Column(Modifier.fillMaxSize()) {
        Header("记事", action = {
            SquareIcon(designIcon(R.drawable.ks_search), if (showSearch && filter.query.isEmpty()) "收起搜索" else "搜索记事") {
                showSearch = !showSearch || filter.query.isNotEmpty()
                focusSearch = showSearch
            }
            SquareIcon(designIcon(R.drawable.ks_list_filter), "筛选记事", active = filterActive) { showFilter = true }
        })
        Column(Modifier.padding(horizontal = 16.dp)) {
            Tabs(NoteRange.entries.map { it.label }, range.ordinal) { changeRange(NoteRange.entries[it]) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (showSearch || filter.query.isNotEmpty()) {
                Field("搜索标题或内容", filter.query, { changeFilter(filter.copy(query = it)) },
                    Modifier.padding(top = 8.dp).focusRequester(searchFocus),
                    placeholder = "搜索标题或内容", showLabel = false)
                LaunchedEffect(focusSearch) {
                    if (focusSearch) {
                        searchFocus.requestFocus()
                        focusSearch = false
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                if (filterActive || filter.query.isNotEmpty()) {
                    TextAction("清除筛选", { changeFilter(NoteFilter()) }, leading = designIcon(R.drawable.ks_x))
                }
                TextAction(sort.label, { showSort = true }, leading = designIcon(R.drawable.ks_arrow_down_wide_narrow),
                    modifier = Modifier.semantics { contentDescription = "记事排序" })
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = ListAddFabBottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (visible.isEmpty()) item {
                    EmptyState(if (filterActive || filter.query.isNotBlank()) "没有符合条件的记事"
                        else if (range == NoteRange.ALL) "暂无记事" else "暂无${range.label}事项")
                }
                items(visible, key = { it.id }) { note ->
                    NoteCard(
                        note, today, authorNames.getValue(note.authorId), categoryNames[note.categoryId] ?: "未分类",
                        busy, { viewNote(note.id) },
                    ) { checked -> model.save { setNoteCompleted(note.id, checked) } }
                }
            }
            ListAddFab("新增记事", !listState.canScrollBackward, { open("noteForm/-") },
                remember(listState) { ListFabScrollTarget(listState) }, enabled = !busy)
        }
    }
    if (showFilter) {
        val statuses = remember(range, preferences.showCompletedInAll) {
            noteStatusesInRange(range, preferences.showCompletedInAll)
        }
        NotesFilterSheet(records, filter, range, statuses, { showFilter = false }) {
            changeFilter(it)
            showFilter = false
        }
    }
    if (showSort) SingleSelectSheet(
        "记事排序", sort, NoteSort.entries, { it.name }, { it.label },
        { selectedSort = it }, { showSort = false },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCard(
    note: NoteRecord,
    today: LocalDate,
    author: String,
    category: String,
    busy: Boolean,
    onClick: () -> Unit,
    toggle: (Boolean) -> Unit,
) {
    Paper(recordBounds(Modifier, note.id).clip(CardShape).clickable(enabled = !busy, onClick = onClick), padding = 8) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (note.status == NoteStatus.NOTE) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(designIcon(R.drawable.ks_notebook_pen), "备忘", Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val completed = note.status == NoteStatus.DONE
                Checkbox(completed, toggle, enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = if (completed) "恢复为未处理" else "完成记事" })
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(note.displayTitle, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val summary = remember(note) { note.summary }
                if (summary.isNotEmpty()) Secondary(summary, lines = 2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Tag(note.status.label)
                    Tag(category)
                    if (note.pinned) Tag("置顶")
                }
                NoteDeadline(note, today)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Secondary(author, lines = 1)
                    Secondary("${note.recordedDate} ${note.recordedTime}")
                }
            }
            Icon(designIcon(R.drawable.ks_chevron_right), null, Modifier.padding(top = 4.dp).size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun NoteDeadline(note: NoteRecord, today: LocalDate) {
    val date = note.dueDate
    when {
        note.overdue(today) -> Text("超期 · $date", color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        date != null -> Secondary("期限 $date")
        else -> Secondary("无期限")
    }
}

@Composable
private fun NotesFilterSheet(
    records: Records, initial: NoteFilter, range: NoteRange, statusOptions: Set<NoteStatus>,
    dismiss: () -> Unit, apply: (NoteFilter) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(initial) }
    var error by rememberSaveable { mutableStateOf(false) }
    val categoryOptions = remember(records.noteCategories) { allNoteCategories(records.noteCategories) }
    val defaultCategories = remember(records.noteCategories) { defaultNoteCategories(records.noteCategories) }
    val selectedCategories = draft.categories.selection(defaultCategories, categoryOptions)
    fun toggleCategory(id: String) {
        val next = if (id in selectedCategories) selectedCategories - id else selectedCategories + id
        draft = draft.copy(categories = when (next) {
            defaultCategories -> NoteCategoryFilter.Default
            categoryOptions -> NoteCategoryFilter.All
            else -> NoteCategoryFilter.Selected(next)
        })
    }
    val authorOptions = remember(records.noteAuthors) { records.noteAuthors.map { it.id }.toSet() }
    val selectedStatuses = draft.withCompatibleStatuses(statusOptions).statuses?.intersect(statusOptions)
    LaunchedEffect(records.noteCategories, records.noteAuthors, range) {
        draft = draft.validIn(records).withCompatibleDeadline(range)
    }
    SelectionSheet("筛选记事", dismiss, footer = {
        if (error) Text("开始日期不能晚于结束日期", color = MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("重置条件", { draft = NoteFilter(); error = false }, Modifier.weight(1f))
            Primary("应用筛选", {
                error = reversed(draft.recordedFrom, draft.recordedTo) ||
                    (draft.due == NoteDue.CUSTOM && reversed(draft.dueFrom, draft.dueTo))
                if (!error) apply(
                    draft.copy(statuses = selectedStatuses?.takeUnless { it == statusOptions })
                        .validIn(records).withCompatibleDeadline(range),
                )
            }, Modifier.weight(1f))
        }
    }) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectionGroupTitle("记入日期范围")
                NoteDateRange(draft.recordedFrom, draft.recordedTo, "记入",
                    { draft = draft.copy(recordedFrom = it); error = false },
                    { draft = draft.copy(recordedTo = it); error = false })
            }
        }
        item { NoteDueFilters(draft.withCompatibleDeadline(range), range.allowsOverdue) { draft = it; error = false } }
        item {
            NoteFilterGroup("状态", selectedStatuses?.size ?: statusOptions.size, statusOptions.size,
                { draft = draft.copy(statuses = null) }, { draft = draft.copy(statuses = emptySet()) })
        }
        items(statusOptions.toList(), key = { "status:${it.name}" }) { status ->
            MultiSelectionRow(status.label, status in (selectedStatuses ?: statusOptions), {
                draft = draft.copy(statuses = toggleNoteFilter(selectedStatuses, statusOptions, status))
            })
        }
        item {
            NoteFilterGroup("分类", selectedCategories.size, categoryOptions.size,
                { draft = draft.copy(categories = NoteCategoryFilter.All) },
                { draft = draft.copy(categories = NoteCategoryFilter.Selected(emptySet())) })
            MultiSelectionRow("未分类", UNCATEGORIZED_NOTE in selectedCategories, { toggleCategory(UNCATEGORIZED_NOTE) })
        }
        items(records.noteCategories, key = { "category:${it.id}" }) { category ->
            MultiSelectionRow(category.name, category.id in selectedCategories, {
                toggleCategory(category.id)
            }, secondary = "已停用".takeIf { category.archived })
        }
        item {
            NoteFilterGroup("记入者", draft.authors?.size ?: authorOptions.size, authorOptions.size,
                { draft = draft.copy(authors = null) }, { draft = draft.copy(authors = emptySet()) })
        }
        items(records.noteAuthors, key = { "author:${it.id}" }) { author ->
            MultiSelectionRow(author.name, author.id in (draft.authors ?: authorOptions), {
                draft = draft.copy(authors = toggleNoteFilter(draft.authors, authorOptions, author.id))
            }, secondary = "已停用".takeIf { author.archived })
        }
        item {
            HorizontalDivider()
            MultiSelectionRow("仅置顶", draft.pinned, { draft = draft.copy(pinned = !draft.pinned) })
        }
    }
}

@Composable
private fun NoteFilterGroup(title: String, selected: Int, total: Int, all: () -> Unit, none: () -> Unit) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    FilterGroupHeader(title, "$selected/$total", all, none)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteDueFilters(draft: NoteFilter, allowsOverdue: Boolean, update: (NoteFilter) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        SelectionGroupTitle("期限")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NoteDue.entries.filter { it != NoteDue.OVERDUE || allowsOverdue }.forEach { due ->
                Choice(due.label, {
                    if (due != draft.due) update(draft.copy(due = due, dueFrom = "", dueTo = ""))
                }, selected = draft.due == due)
            }
        }
        if (draft.due == NoteDue.CUSTOM) {
            NoteDateRange(draft.dueFrom, draft.dueTo, "期限",
                { update(draft.copy(dueFrom = it)) }, { update(draft.copy(dueTo = it)) })
        }
    }
}

@Composable
private fun NoteDateRange(from: String, to: String, label: String, setFrom: (String) -> Unit, setTo: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DateControl("${label}开始", from, setFrom, Modifier.weight(1f), allowEmpty = true)
        DateControl("${label}结束", to, setTo, Modifier.weight(1f), allowEmpty = true)
    }
}

private fun reversed(from: String, to: String) = from.isNotEmpty() && to.isNotEmpty() && from > to
