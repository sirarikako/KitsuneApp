package com.kitsuneapp.feature.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kitsuneapp.AppViewModel
import com.kitsuneapp.R
import com.kitsuneapp.data.*
import com.kitsuneapp.ui.*
import java.time.LocalDate
import kotlin.math.roundToInt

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
    active: Boolean = true,
    returningFromRecord: Boolean = false,
) {
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    NotesPageContent(
        records = records,
        today = today,
        range = range,
        changeRange = changeRange,
        filter = filter,
        changeFilter = changeFilter,
        busy = busy,
        error = error,
        toggleCompleted = { id, checked -> model.save { setNoteCompleted(id, checked) } },
        open = open,
        viewNote = viewNote,
        active = active,
        returningFromRecord = returningFromRecord,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotesPageContent(
    records: Records,
    today: LocalDate,
    range: NoteRange,
    changeRange: (NoteRange) -> Unit,
    filter: NoteFilter,
    changeFilter: (NoteFilter) -> Unit,
    busy: Boolean,
    error: String?,
    toggleCompleted: (String, Boolean) -> Unit,
    open: (String) -> Unit,
    viewNote: (String) -> Unit,
    active: Boolean = true,
    returningFromRecord: Boolean = false,
) {
    val preferences = records.notePreferences
    var showFilter by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    var selectedSort by rememberSaveable(preferences.sort) { mutableStateOf<NoteSort?>(null) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    val sort = selectedSort ?: preferences.sort
    val listState = rememberLazyListState()
    var titleHeight by remember { mutableIntStateOf(0) }
    var sortHeight by remember { mutableIntStateOf(0) }
    var collapsed by rememberSaveable { mutableFloatStateOf(0f) }
    var compactFab by rememberSaveable { mutableStateOf(false) }
    val searchOpen = showSearch || filter.query.isNotEmpty()
    val categoryOptions = remember(records.noteCategories) { allNoteCategories(records.noteCategories) }
    val defaultCategories = remember(records.noteCategories) { defaultNoteCategories(records.noteCategories) }
    val filterActive = filter.hasConditions(defaultCategories, categoryOptions)
    val searchLabel = if (showSearch && filter.query.isEmpty()) "收起搜索" else "搜索记事"
    val fullyCollapsed by remember { derivedStateOf { collapsed >= 1f } }
    val compactActionsActive by remember { derivedStateOf { collapsed >= 0.5f } }
    val collapseEnabled by rememberUpdatedState(!searchOpen)

    val visible = remember(records.notes, range, preferences.showCompletedInAll, filter, sort, today, defaultCategories) {
        records.notes.asSequence()
            .filter { it.inRange(range, preferences.showCompletedInAll) && filter.matches(it, today, defaultCategories) }
            .sortedWith(noteOrder(sort, today)).toList()
    }
    val authorNames = remember(records.noteAuthors) { records.noteAuthors.associate { it.id to it.name } }
    val categoryNames = remember(records.noteCategories) { records.noteCategories.associate { it.id to it.name } }

    LaunchedEffect(active) {
        // Restoring the list alone would shift the return target if the header were expanded.
        if (active && !returningFromRecord) {
            collapsed = 0f
            compactFab = false
        }
    }
    LaunchedEffect(searchOpen) {
        if (searchOpen && collapsed > 0f) collapsed = 0f
    }

    // The scroll position returns with the page and resets only when its query changes in place.
    var viewKey by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(range, filter, sort) {
        val next = "$range/$filter/$sort"
        if (viewKey.isNotEmpty() && viewKey != next) listState.scrollToItem(0)
        viewKey = next
    }

    val scroll = remember(listState, active) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!collapseEnabled || available.y <= 0f || collapsed == 0f) return Offset.Zero
                val height = titleHeight + sortHeight
                if (height == 0) return Offset.Zero
                // Give the first part of a reverse gesture to the header, keeping the current list item anchored.
                val expanded = minOf(available.y, height * collapsed)
                collapsed = (collapsed - expanded / height).coerceAtLeast(0f)
                return Offset(0f, expanded)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!listState.canScrollBackward) {
                    collapsed = 0f
                    compactFab = false
                } else if (consumed.y < 0f) {
                    if (collapseEnabled) {
                        val height = titleHeight + sortHeight
                        if (height > 0) collapsed = (collapsed - consumed.y / height).coerceAtMost(1f)
                    }
                    compactFab = true
                }
                return Offset.Zero
            }
        }
    }
    if (active) {
        LaunchedEffect(listState) {
            snapshotFlow { listState.canScrollBackward }.collect { awayFromTop ->
                if (!awayFromTop) {
                    collapsed = 0f
                    compactFab = false
                }
            }
        }
    }

    val onSearchClick = {
        if (collapsed > 0f) {
            collapsed = 0f
            showSearch = true
            focusSearch = true
        } else {
            showSearch = !showSearch || filter.query.isNotEmpty()
            focusSearch = showSearch
        }
    }
    val onFilterClick = { showFilter = true }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.collapsibleHeaderPart(fullyCollapsed, { collapsed }) { titleHeight = it }) {
                Header("记事", action = {
                    val actionModifier = if (compactActionsActive) Modifier.inert("expanded-header-actions") else Modifier
                    NoteHeaderIconButton(
                        icon = designIcon(R.drawable.ks_search),
                        label = searchLabel,
                        active = null,
                        modifier = actionModifier,
                        onClick = onSearchClick,
                    )
                    NoteHeaderIconButton(
                        icon = designIcon(R.drawable.ks_list_filter),
                        label = "筛选记事",
                        active = filterActive,
                        modifier = actionModifier,
                        onClick = onFilterClick,
                    )
                })
            }
            NotesTabBar(
                selected = range,
                onSelect = changeRange,
                collapsed = { collapsed },
                actionsActive = compactActionsActive,
                searchLabel = searchLabel,
                filterActive = filterActive,
                onSearch = onSearchClick,
                onFilter = onFilterClick,
            )
            if (searchOpen) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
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
            }
            Box(Modifier.collapsibleHeaderPart(fullyCollapsed, { collapsed }) { sortHeight = it }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                        if (filterActive || filter.query.isNotEmpty()) {
                            TextAction("清除筛选", { changeFilter(NoteFilter()) }, leading = designIcon(R.drawable.ks_x))
                        }
                        TextAction(sort.label, { showSort = true }, leading = designIcon(R.drawable.ks_arrow_down_wide_narrow),
                            modifier = Modifier.semantics { contentDescription = "记事排序" })
                    }
                }
            }
            error?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 16.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().then(if (active) Modifier.nestedScroll(scroll) else Modifier),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = ListAddFabBottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (visible.isEmpty()) item {
                    EmptyState(if (filterActive || filter.query.isNotBlank()) "没有符合条件的记事"
                        else if (range == NoteRange.ALL) "暂无记事" else "暂无${range.label}事项")
                }
                items(visible, key = { it.id }) { note ->
                    NoteCard(
                        note, today, authorNames.getValue(note.authorId), categoryNames[note.categoryId] ?: "未分类",
                        busy, { viewNote(note.id) },
                    ) { checked -> toggleCompleted(note.id, checked) }
                }
            }
        }
        ListAddFab("新增记事", !compactFab, { open("noteForm/-") },
            remember(listState, scroll) { ListFabScrollTarget(listState, scroll) }, enabled = !busy)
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
private fun NotesTabBar(
    selected: NoteRange,
    onSelect: (NoteRange) -> Unit,
    collapsed: () -> Float,
    actionsActive: Boolean,
    searchLabel: String,
    filterActive: Boolean,
    onSearch: () -> Unit,
    onFilter: () -> Unit,
) {
    val actionAlpha = { ((collapsed() - 0.35f) / 0.65f).coerceIn(0f, 1f) }
    val actionModifier = (if (actionsActive) Modifier else Modifier.inert("collapsed-toolbar-actions"))
        .graphicsLayer { alpha = actionAlpha() }
    Column(Modifier.fillMaxWidth()) {
        Layout(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).clipToBounds(),
            content = {
                FlowRow(
                    Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    NoteRange.entries.forEach { option ->
                        val active = option == selected
                        Column(
                            Modifier.width(IntrinsicSize.Max).widthIn(min = 44.dp).heightIn(min = 48.dp).fillMaxRowHeight()
                                .selectable(active, role = Role.Tab, onClick = { onSelect(option) }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                option.label,
                                Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(
                                Modifier.fillMaxWidth().height(2.dp)
                                    .background(if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent),
                            )
                        }
                    }
                }
                Box(
                    Modifier.padding(horizontal = 4.dp).width(1.dp).height(18.dp)
                        .graphicsLayer { alpha = actionAlpha() }
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Row(actionModifier, verticalAlignment = Alignment.CenterVertically) {
                    NoteCompactIconButton(
                        icon = designIcon(R.drawable.ks_search),
                        label = searchLabel,
                        active = null,
                        onClick = onSearch,
                    )
                    NoteCompactIconButton(
                        icon = designIcon(R.drawable.ks_list_filter),
                        label = "筛选记事",
                        active = filterActive,
                        onClick = onFilter,
                    )
                }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val dividerPlaceable = measurables[1].measure(loose)
            val actionsPlaceable = measurables[2].measure(loose)
            val maxH = if (constraints.hasBoundedHeight) constraints.maxHeight else 10_000
            val tabsSingleRowWidth = measurables[0].maxIntrinsicWidth(maxH)
            val singleRow = tabsSingleRowWidth + dividerPlaceable.width + actionsPlaceable.width <= constraints.maxWidth
            if (singleRow) {
                val maxTabsWidth = (constraints.maxWidth - dividerPlaceable.width - actionsPlaceable.width).coerceAtLeast(0)
                val tabsPlaceable = measurables[0].measure(loose.copy(maxWidth = maxTabsWidth))
                val height = maxOf(tabsPlaceable.height, actionsPlaceable.height)
                layout(constraints.maxWidth, height) {
                    tabsPlaceable.placeRelative(0, height - tabsPlaceable.height)
                    dividerPlaceable.placeRelative(
                        constraints.maxWidth - actionsPlaceable.width - dividerPlaceable.width,
                        (height - dividerPlaceable.height) / 2,
                    )
                    actionsPlaceable.placeRelative(
                        constraints.maxWidth - actionsPlaceable.width,
                        (height - actionsPlaceable.height) / 2,
                    )
                }
            } else {
                val tabsPlaceable = measurables[0].measure(loose.copy(maxWidth = constraints.maxWidth))
                val extraHeight = (actionsPlaceable.height * actionAlpha()).roundToInt()
                val height = tabsPlaceable.height + extraHeight
                layout(constraints.maxWidth, height) {
                    tabsPlaceable.placeRelative(0, 0)
                    if (extraHeight > 0) {
                        actionsPlaceable.placeRelative(
                            constraints.maxWidth - actionsPlaceable.width,
                            tabsPlaceable.height,
                        )
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun NoteHeaderIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isActive = active == true
    val semanticsModifier = if (active == null) Modifier else Modifier.semantics { selected = active }
    Box(
        modifier.size(48.dp)
            .then(semanticsModifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(44.dp).clip(ControlShape)
                .background(if (isActive) colors.primaryContainer else colors.surface)
                .border(1.dp, if (isActive) colors.primary else colors.outlineVariant, ControlShape),
            contentAlignment = Alignment.Center,
        ) {
            NoteActionGlyph(icon, label, isActive, if (isActive) colors.primary else colors.onSurface)
        }
    }
}

@Composable
private fun NoteCompactIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isActive = active == true
    val semanticsModifier = if (active == null) Modifier else Modifier.semantics { selected = active }
    Box(
        Modifier.size(48.dp)
            .clip(CircleShape)
            .then(semanticsModifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NoteActionGlyph(icon, label, isActive, if (isActive) colors.primary else colors.onSurfaceVariant)
    }
}

@Composable
private fun NoteActionGlyph(icon: ImageVector, label: String, active: Boolean, tint: Color) {
    Box(contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(18.dp), tint = tint)
        if (active) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-3).dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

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
    val scheme = MaterialTheme.colorScheme
    val completed = note.status == NoteStatus.DONE
    val overdue = note.overdue(today)
    Surface(
        modifier = recordBounds(Modifier, note.id).fillMaxWidth().clip(CardShape).clickable(enabled = !busy, onClick = onClick),
        shape = CardShape,
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (note.status == NoteStatus.NOTE) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        designIcon(R.drawable.ks_notebook_pen),
                        "备忘",
                        Modifier.size(18.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            } else {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Checkbox(
                        checked = completed,
                        onCheckedChange = toggle,
                        enabled = !busy,
                        modifier = Modifier.semantics {
                            contentDescription = if (completed) "恢复为未处理" else "完成记事"
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = scheme.primary,
                            uncheckedColor = scheme.onSurfaceVariant,
                            checkmarkColor = scheme.onPrimary,
                        ),
                    )
                }
            }
            Column(
                Modifier.weight(1f).padding(top = 12.dp, bottom = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        note.displayTitle,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (completed) scheme.onSurfaceVariant else scheme.onSurface,
                        textDecoration = if (completed) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.pinned) {
                        Icon(
                            designIcon(R.drawable.ks_pin),
                            "已置顶",
                            Modifier.padding(top = 3.dp).size(14.dp),
                            tint = if (completed) scheme.onSurfaceVariant else scheme.primary,
                        )
                    }
                    Icon(
                        designIcon(R.drawable.ks_chevron_right),
                        null,
                        Modifier.padding(top = 3.dp).size(14.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val statusNote = when (note.status) {
                        NoteStatus.IN_PROGRESS, NoteStatus.ON_HOLD -> note.status.label
                        else -> null
                    }
                    val categoryText = buildAnnotatedString {
                        withStyle(SpanStyle(color = scheme.onSurfaceVariant)) {
                            append(category)
                        }
                        if (statusNote != null) {
                            withStyle(SpanStyle(color = scheme.onSurfaceVariant)) {
                                append(" · ")
                            }
                            withStyle(
                                SpanStyle(
                                    color = if (note.status == NoteStatus.IN_PROGRESS) scheme.primary else scheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                ),
                            ) {
                                append(statusNote)
                            }
                        }
                    }
                    Text(
                        categoryText,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val dueDate = note.dueDate
                    if (dueDate != null) {
                        val dueColor = when {
                            overdue -> scheme.error
                            completed -> scheme.onSurfaceVariant
                            else -> scheme.primary
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                designIcon(R.drawable.ks_calendar_days),
                                null,
                                Modifier.size(13.dp),
                                tint = dueColor,
                            )
                            Text(
                                formatNoteDate(dueDate, today),
                                style = MaterialTheme.typography.bodySmall,
                                color = dueColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    "$author · ${formatNoteDate(note.recordedDate, today)} ${note.recordedTime}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
