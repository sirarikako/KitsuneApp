package com.kitsuneapp.feature.meals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitsuneapp.AppViewModel
import com.kitsuneapp.R
import com.kitsuneapp.data.*
import com.kitsuneapp.ui.*
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

internal data class MealFilterChip(
    val label: String,
    val cleared: MealFilter,
)

data class MealFilter(
    val start: String = "",
    val end: String = "",
    val slots: List<MealSlot>? = null,
    val atHome: List<Boolean> = emptyList(),
    val methods: List<String>? = null,
    val categories: List<String>? = null,
    val query: String = "",
) : Serializable {
    // Saved states from before explicit empty selections have this field unset.
    private val supportsEmptySelections = true

    private fun readResolve(): Any = if (supportsEmptySelections) this else copy(
        slots = slots?.takeIf { it.isNotEmpty() },
        atHome = listOfNotNull(atHome.singleOrNull()),
        methods = methods?.takeIf { it.isNotEmpty() },
        categories = categories?.takeIf { it.isNotEmpty() },
    )

    /** True when there are no conditions, independent of whether the filter is applied. */
    val isEmpty: Boolean
        get() = start.isEmpty() && end.isEmpty() && slots == null && atHome.isEmpty() &&
            methods == null && categories == null && query.isBlank()

    fun matches(meal: MealRecord, records: Records): Boolean =
        (start.isEmpty() || meal.date >= start) && (end.isEmpty() || meal.date <= end) &&
            (slots == null || meal.mealSlot in slots) && (atHome.isEmpty() || meal.plannedAtHome in atHome) &&
            (methods == null || (meal.mealMethodId ?: NO_METHOD) in methods) &&
            (categories == null || records.preparation[meal.id].orEmpty().let { ids ->
                if (ids.isEmpty()) NO_PREPARATION_CATEGORY in categories else ids.any { it in categories }
            }) &&
            (meal.dishes.contains(query.trim(), true) || meal.note.contains(query.trim(), true))

    internal fun chips(records: Records): List<MealFilterChip> = buildList {
        slots?.takeUnless { it.containsAll(MealSlot.entries) }?.let {
            add(MealFilterChip(groupLabel("餐次", it, MealSlot::label), copy(slots = null)))
        }
        atHome.distinct().singleOrNull()?.let { value ->
            add(MealFilterChip("计划在家：${if (value) "是" else "否"}", copy(atHome = emptyList())))
        }
        // Explicit IDs from older filters can still exclude missing or newly added options.
        methods?.let {
            val label = groupLabel("方式", it) { id ->
                if (id == NO_METHOD) "方式未填写" else records.methodName(id)
            }
            add(MealFilterChip(label, copy(methods = null)))
        }
        categories?.let {
            val label = groupLabel("分类", it) { id ->
                if (id == NO_PREPARATION_CATEGORY) UNFILLED_PREPARATION_LABEL
                else records.categoryNames[id] ?: "已删除的分类"
            }
            add(MealFilterChip(label, copy(categories = null)))
        }
        if (query.isNotBlank()) {
            add(MealFilterChip("关键词：${query.trim()}", copy(query = "")))
        }
    }

    internal fun datesOnly() = MealFilter(start = start, end = end)

    fun hasSameDates(other: MealFilter) = start == other.start && end == other.end

    /**
     * Drops conditions that reference meal methods or preparation categories no longer in [records].
     * Such stale IDs cannot match any record, cannot be shown as a label, and cannot be unchecked in the filter sheet.
     */
    fun validIn(records: Records): MealFilter {
        val validMethods = methods.prune { it == NO_METHOD || it in records.methodNames }
        val validCategories = categories.prune { it == NO_PREPARATION_CATEGORY || it in records.preparationCategoryIds }
        return if (validMethods == methods && validCategories == categories) this
        else copy(methods = validMethods, categories = validCategories)
    }

    private fun List<String>?.prune(valid: (String) -> Boolean): List<String>? =
        if (isNullOrEmpty()) this else filter(valid).takeIf { it.isNotEmpty() }

    fun dateSummary(currentMonth: MealFilter): String {
        if (start.isEmpty() && end.isEmpty()) return "所有时间"
        if (start.isEmpty()) return "截至 $end"
        if (end.isEmpty()) return "从 $start 起"
        if (hasSameDates(currentMonth)) return "本月"
        val month = YearMonth.from(LocalDate.parse(start))
        return if (hasSameDates(forMonth(month))) "${month.year}年${month.monthValue}月" else "$start 至 $end"
    }

    fun withMonth(month: YearMonth) = copy(start = month.atDay(1).toString(), end = month.atEndOfMonth().toString())

    companion object {
        // Match the Java serialization ID of MealFilter before it could store explicit empty selections.
        private const val serialVersionUID = 5680048573965784035L

        /** Method filter value for meals whose method was left empty. */
        const val NO_METHOD = "none"

        /** Filter-only value for meals with no preparation category associations. */
        internal const val NO_PREPARATION_CATEGORY = ""

        fun forMonth(month: YearMonth) = MealFilter().withMonth(month)
    }
}

private fun <T> groupLabel(group: String, selection: List<T>, name: (T) -> String): String {
    val options = selection.distinct()
    return when (options.size) {
        0 -> "${group}：全不选"
        1 -> name(options.single())
        else -> "${group}：${options.size}项"
    }
}

private const val UNFILLED_PREPARATION_LABEL = "未填写分类"

private enum class MealFilterTarget {
    RECORDS, STATS
}

private data class MealsContent(
    val date: String? = null,
    val filter: MealFilter? = null,
    val statsFilter: MealFilter? = null,
)

private fun MealSlot.glyph() = when (this) {
    MealSlot.BREAKFAST -> R.drawable.ks_sunrise
    MealSlot.LUNCH -> R.drawable.ks_sun
    MealSlot.DINNER -> R.drawable.ks_moon
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealsPage(
    records: Records,
    date: String,
    today: LocalDate,
    tab: Int,
    selectTab: (Int) -> Unit,
    onDateChange: (String) -> Unit,
    filter: MealFilter?,
    statsFilter: MealFilter,
    currentMonth: MealFilter,
    active: Boolean = true,
    updateFilter: (MealFilter?) -> Unit,
    updateStatsFilter: (MealFilter) -> Unit,
    selectStatsMonth: (YearMonth) -> Unit,
    openMeal: (String, MealSlot, String?) -> Unit,
    openExisting: (MealRecord) -> Unit,
) {
    var statsMonthPicker by rememberSaveable { mutableStateOf(false) }
    var filterTarget by rememberSaveable { mutableStateOf<MealFilterTarget?>(null) }
    val statsFiltered = remember(records, statsFilter) { statsFilter.chips(records).isNotEmpty() }

    BackHandler(active && tab == 0 && filter != null && filterTarget == null && !statsMonthPicker) {
        updateFilter(null)
    }

    Column {
        Header("用餐")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tabs(listOf("记录", "统计"), tab, selectTab)
            Spacer(Modifier.height(4.dp))
            if (tab == 0) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filter == null) {
                        val selectedDay = LocalDate.parse(date)
                        MealDateControl(selectedDay, onDateChange, Modifier.weight(1f))
                        TextButton(
                            onClick = { onDateChange(today.toString()) },
                            enabled = selectedDay != today,
                            modifier = Modifier.height(48.dp).testTag("meal-go-today"),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("今天", maxLines = 1, softWrap = false)
                        }
                    } else {
                        OutlinedAction(
                            { filterTarget = MealFilterTarget.RECORDS },
                            Modifier.weight(1f).semantics { contentDescription = "选择筛选范围" },
                            spread = true,
                        ) {
                            Text(
                                "范围：${filter.dateSummary(currentMonth)}",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                designIcon(R.drawable.ks_chevron_down),
                                null,
                                Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    StatefulIconButton(designIcon(R.drawable.ks_list_filter), "筛选用餐", filter != null) {
                        filterTarget = MealFilterTarget.RECORDS
                    }
                }
                if (filter == null) WeekStrip(LocalDate.parse(date), today) { onDateChange(it.toString()) }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedAction(
                        { statsMonthPicker = true },
                        Modifier.weight(1f).semantics { contentDescription = "选择统计月份" },
                        spread = true,
                    ) {
                        Text(
                            statsFilter.dateSummary(currentMonth),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            designIcon(R.drawable.ks_chevron_down),
                            null,
                            Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    StatefulIconButton(designIcon(R.drawable.ks_list_filter), "筛选用餐", statsFiltered) {
                        filterTarget = MealFilterTarget.STATS
                    }
                }
            }
        }
        val content = when {
            tab == 1 -> MealsContent(statsFilter = statsFilter)
            filter != null -> MealsContent(filter = filter)
            else -> MealsContent(date = date)
        }
        ContentFade(content, Modifier.weight(1f)) { shown ->
            if (shown.statsFilter != null) {
                MealStats(records, shown.statsFilter) { next -> updateStatsFilter(next) }
            } else if (shown.date != null) {
                val today = records.meals.filter { it.date == shown.date }.associateBy { it.mealSlot }
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Section("三餐记录") }
                    items(MealSlot.entries, key = { it.name }) { slot ->
                        val meal = today[slot]
                        if (meal == null) RecordRow(slot.label, "添加记录", icon = designIcon(slot.glyph()),
                            empty = true, singleLine = true, onClick = { openMeal(shown.date, slot, null) })
                        else MealRow(records, meal, daily = true) { openExisting(meal) }
                    }
                }
            } else {
                val applied = requireNotNull(shown.filter)
                val matches = remember(records, applied) {
                    records.meals.filter { applied.matches(it, records) }
                        .sortedWith(compareByDescending<MealRecord> { it.date }.thenBy { it.mealSlot.ordinal })
                }
                val resultChips = applied.chips(records)
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        if (resultChips.isNotEmpty()) {
                            MealFilterTags(resultChips) { updateFilter(it) }
                        }
                        Section("筛选结果", titleLines = 1) {
                            Secondary("${matches.size} 条", lines = 1)
                            Spacer(Modifier.width(8.dp))
                            ClearFilterAction { updateFilter(null) }
                        }
                    }
                    if (matches.isEmpty()) item { EmptyState("没有符合条件的记录\n试试调整日期范围或筛选条件") }
                    items(matches, key = { it.id }) { meal ->
                        MealRow(records, meal) { openExisting(meal) }
                    }
                }
            }
        }
    }
    if (statsMonthPicker) {
        val dateInRange = statsFilter.start.ifEmpty { statsFilter.end }.ifEmpty { currentMonth.start }
        MonthPickerDialog(YearMonth.from(LocalDate.parse(dateInRange)), { statsMonthPicker = false }) { month ->
            statsMonthPicker = false
            selectStatsMonth(month)
        }
    }
    filterTarget?.let { target ->
        val statistics = target == MealFilterTarget.STATS
        val defaults = if (statistics) currentMonth else MealFilter()
        val initial = if (statistics) statsFilter else filter ?: MealFilter()
        MealFilterDialog(
            records = records,
            initial = initial,
            defaults = defaults,
            currentMonth = currentMonth,
            dismiss = { filterTarget = null },
        ) { applied ->
            if (statistics) updateStatsFilter(applied)
            else updateFilter(applied)
            filterTarget = null
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealFilterTags(chips: List<MealFilterChip>, updateFilter: (MealFilter) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { chip -> FilterChipTag(chip.label) { updateFilter(chip.cleared) } }
    }
}

@Composable
private fun FilterChipTag(label: String, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onRemove,
        modifier = Modifier
            .heightIn(min = 32.dp)
            .semantics { contentDescription = "移除筛选条件：$label" },
        shape = RoundedCornerShape(8.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        border = BorderStroke(1.dp, colors.primary),
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium)
            Icon(designIcon(R.drawable.ks_x), contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun MealDateControl(date: LocalDate, select: (String) -> Unit, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val label = "用餐日期"
    OutlinedAction({ open = true }, modifier.semantics { contentDescription = label }, spread = true) {
        val style = MaterialTheme.typography.bodyLarge
        BasicText(
            date.toString(),
            Modifier.weight(1f),
            style = style.copy(color = LocalContentColor.current),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(8.sp, style.fontSize),
        )
        Icon(designIcon(R.drawable.ks_calendar_days), null, Modifier.size(16.dp))
    }
    if (open) {
        DateSelectionDialog(label, date, dismiss = { open = false }) {
            select(it.toString())
            open = false
        }
    }
}

@Composable
private fun WeekStrip(day: LocalDate, today: LocalDate, select: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val monday = day.minusDays((day.dayOfWeek.value - 1).toLong())
    val previous = day.minusWeeks(1)
    val next = day.plusWeeks(1)
    val canGoBack = previous.year >= 1
    val canGoForward = next.year <= 9999
    val selectDate by rememberUpdatedState(select)
    Paper(padding = 4) {
        Row(
            Modifier.fillMaxWidth().testTag("meal-week").pointerInput(day) {
                val threshold = 40.dp.toPx()
                var distance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { distance = 0f },
                    onDragEnd = {
                        when {
                            distance >= threshold && canGoBack -> selectDate(previous)
                            distance <= -threshold && canGoForward -> selectDate(next)
                        }
                    },
                    onHorizontalDrag = { _, amount -> distance += amount },
                )
            }.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeekArrow(R.drawable.ks_chevron_left, "上一周", canGoBack) { select(previous) }
            Row(Modifier.weight(7f).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { index, label ->
                    val date = monday.plusDays(index.toLong())
                    val selected = date == day
                    val isToday = date == today
                    val available = date.year in 1..9999
                    val style = Modifier
                        .then(if (selected) Modifier.background(colors.primaryContainer) else Modifier)
                        .then(if (selected || isToday) Modifier.border(1.dp, colors.primary, ControlShape) else Modifier)
                    Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(ControlShape).then(style)
                        .selectable(selected, enabled = available, role = Role.RadioButton, onClick = { select(date) })
                        .semantics {
                            val dayLabel = if (isToday) "今天" else "星期$label"
                            contentDescription = "${date.monthValue} 月 ${date.dayOfMonth} 日，$dayLabel"
                        }
                        .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        val weekdayStyle = MaterialTheme.typography.labelSmall
                        if (isToday) {
                            BasicText(
                                "今天",
                                style = weekdayStyle.copy(
                                    color = if (selected) colors.onPrimaryContainer else colors.primary,
                                    textAlign = TextAlign.Center,
                                ),
                                maxLines = 1,
                                softWrap = false,
                                autoSize = TextAutoSize.StepBased(6.sp, weekdayStyle.fontSize),
                            )
                        } else {
                            Text(label, style = weekdayStyle, textAlign = TextAlign.Center,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                color = when {
                                    selected -> colors.onPrimaryContainer
                                    available -> colors.onSurfaceVariant
                                    else -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                                })
                        }
                        Text(date.dayOfMonth.toString(), textAlign = TextAlign.Center,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            color = when {
                                selected -> colors.onPrimaryContainer
                                isToday -> colors.primary
                                available -> colors.onSurface
                                else -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                            })
                    }
                }
            }
            WeekArrow(R.drawable.ks_chevron_right, "下一周", canGoForward) { select(next) }
        }
    }
}

@Composable
private fun RowScope.WeekArrow(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight().clip(ControlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(designIcon(icon), label, Modifier.size(18.dp),
            tint = if (enabled) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun MealRow(records: Records, meal: MealRecord, daily: Boolean = false, onClick: () -> Unit) {
    val prep = records.preparationNames(meal.id).map(String::asMealSummary).filter(String::isNotEmpty)
    val plan = "计划在家：${if (meal.plannedAtHome) "是" else "否"}"
    val method = if (meal.mealMethodId == null) "方式未填写" else records.methodName(meal.mealMethodId).asMealSummary()
    val dishes = meal.dishes.asMealSummary()
    val summary = prep + listOfNotNull(meal.note.asMealSummary().takeIf(String::isNotEmpty)?.let { "备注：$it" })
    val title = if (daily) meal.mealSlot.label else dishes.ifBlank { "未填写菜品" }
    val subtitle = if (daily) (listOf(dishes).filter(String::isNotEmpty) + summary).joinToString(" · ")
        else "${meal.date} · ${meal.mealSlot.label}"
    val detail = if (daily) "" else (listOf(plan) + summary).joinToString(" · ")
    RecordRow(title, subtitle, detail, designIcon(meal.mealSlot.glyph()), onClick,
        badge = method, sharedId = meal.id, badgeInSubtitle = !daily, singleLine = true)
}

private fun String.asMealSummary() = mealLineBreaks.replace(this, " ").trim()

@Composable
private fun MealStats(records: Records, filter: MealFilter, updateFilter: (MealFilter) -> Unit) {
    val matches = remember(records, filter) { records.meals.filter { filter.matches(it, records) } }
    val total = matches.size
    val home = matches.count { it.plannedAtHome }
    val methodGroups = matches.groupingBy { it.mealMethodId }.eachCount()
    val prep = matches.flatMap { records.preparation[it.id].orEmpty() }.groupingBy { it }.eachCount()
    val chips = filter.chips(records)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chips.isNotEmpty()) item { MealFilterTags(chips, updateFilter) }
        item {
            Section("用餐概览", titleLines = 1) {
                if (chips.isNotEmpty()) ClearFilterAction { updateFilter(filter.datesOnly()) }
            }
            Summary("已记录" to "$total 餐", "计划在家吃" to "$home 餐")
        }
        item {
            Paper {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("计划在家：是 $home 餐", Modifier.weight(1f))
                    Text("否 ${total - home} 餐")
                }
                if (total > 0) StatBar(home.toFloat() / total, segmented = true)
            }
        }
        item { Section("用餐方式") }
        if (methodGroups.isEmpty()) item { EmptyState("没有符合条件的用餐记录") }
        else item {
            Paper {
                methodGroups.forEach { (id, count) -> CountBar(records.methodName(id), count, total) }
            }
        }
        item { Section("制作分类") }
        if (prep.isEmpty()) item { EmptyState("暂无制作分类记录") }
        else item {
            Paper {
                prep.forEach { (id, count) -> CountBar(records.categoryNames[id].orEmpty(), count, total, "次") }
            }
        }
    }
}

@Composable
internal fun MealFilterDialog(
    records: Records,
    initial: MealFilter,
    defaults: MealFilter,
    currentMonth: MealFilter,
    dismiss: () -> Unit,
    apply: (MealFilter) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(initial) }
    var error by rememberSaveable { mutableStateOf(false) }
    val slotOptions = remember { MealSlot.entries.toSet() }
    val methodOptions = remember(records.methods) {
        records.methods.mapTo(linkedSetOf()) { it.id }.apply { add(MealFilter.NO_METHOD) }
    }
    val preparationCategories = remember(records.categories) {
        records.categories.filter { it.scope == Scope.PREPARATION }
    }
    val categoryOptions = remember(records.preparationCategoryIds) {
        records.preparationCategoryIds + MealFilter.NO_PREPARATION_CATEGORY
    }
    val selectedSlots = draft.slots?.toSet() ?: slotOptions
    val selectedMethods = draft.methods?.toSet()?.intersect(methodOptions) ?: methodOptions
    val selectedCategories = draft.categories?.toSet()?.intersect(categoryOptions) ?: categoryOptions

    fun togglePreparationCategory(id: String) {
        val selection = toggleMealSelection(draft.categories, categoryOptions, id)
        // With only the unfilled row, choosing it explicitly can still exclude classified meals.
        draft = draft.copy(categories = selection ?: listOf(id).takeIf { categoryOptions.size == 1 })
    }

    LaunchedEffect(records) {
        draft = draft.validIn(records)
    }

    SelectionSheet(
        title = "筛选用餐",
        dismiss = dismiss,
        footer = {
            if (error) {
                Text(
                    "开始日期不能晚于结束日期",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            FilterSheetActions(reset = { draft = defaults; error = false }) {
                error = draft.start.isNotEmpty() && draft.end.isNotEmpty() && draft.start > draft.end
                if (!error) {
                    apply(draft.copy(
                        slots = draft.slots.inOptionOrder(slotOptions),
                        methods = draft.methods.inOptionOrder(methodOptions),
                        categories = draft.validIn(records).categories.inOptionOrder(
                            categoryOptions, collapseAll = categoryOptions.size > 1,
                        ),
                        query = draft.query.trim(),
                    ))
                }
            }
        },
    ) {
        item(key = "query") {
            FilterSection(first = true) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 36.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SelectionGroupTitle("菜品／备注关键词", Modifier.weight(1f))
                    if (draft.query.isNotEmpty()) {
                        TextAction(
                            "清空",
                            { draft = draft.copy(query = "") },
                            modifier = Modifier.semantics { contentDescription = "清空菜品／备注关键词" },
                        )
                    }
                }
                Field(
                    "菜品／备注关键词",
                    draft.query,
                    { draft = draft.copy(query = it) },
                    placeholder = "例如：番茄、和朋友",
                    showLabel = false,
                )
            }
        }
        item(key = "dates") {
            FilterSection {
                SelectionGroupTitle("日期范围")
                FilterChips(
                    listOf(true, false),
                    label = { if (it) "本月" else "所有时间" },
                    isSelected = { if (it) draft.hasSameDates(currentMonth) else draft.start.isEmpty() && draft.end.isEmpty() },
                    singleChoice = true,
                ) { thisMonth ->
                    draft = if (thisMonth) draft.copy(start = currentMonth.start, end = currentMonth.end)
                    else draft.copy(start = "", end = "")
                    error = false
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateControl(
                        "开始日期", draft.start,
                        { draft = draft.copy(start = it); error = false },
                        Modifier.weight(1f), allowEmpty = true,
                    )
                    DateControl(
                        "结束日期", draft.end,
                        { draft = draft.copy(end = it); error = false },
                        Modifier.weight(1f), allowEmpty = true,
                    )
                }
            }
        }
        item(key = "slot") {
            FilterSection {
                FilterGroupHeader("餐次", null,
                    { draft = draft.copy(slots = null) }, { draft = draft.copy(slots = emptyList()) })
                FilterChips(slotOptions, MealSlot::label, selectedSlots::contains) { slot ->
                    draft = draft.copy(slots = toggleMealSelection(draft.slots, slotOptions, slot))
                }
            }
        }
        item(key = "atHome") {
            FilterSection {
                SelectionGroupTitle("是否计划在家吃")
                FilterChips(
                    listOf(null, true, false),
                    label = { when (it) { null -> "不限"; true -> "是"; false -> "否" } },
                    isSelected = { it == draft.atHome.singleOrNull() },
                    singleChoice = true,
                ) { draft = draft.copy(atHome = listOfNotNull(it)) }
            }
        }
        item(key = "method") {
            FilterSection {
                FilterGroupHeader("用餐方式", "${selectedMethods.size}/${methodOptions.size}",
                    { draft = draft.copy(methods = null) }, { draft = draft.copy(methods = emptyList()) })
            }
        }
        items(records.methods, key = { "method:${it.id}" }) { method ->
            MultiSelectionRow(
                method.name, method.id in selectedMethods,
                { draft = draft.copy(methods = toggleMealSelection(draft.methods, methodOptions, method.id)) },
                secondary = "已停用".takeIf { method.archived },
            )
        }
        item(key = "method:unfilled") {
            val id = MealFilter.NO_METHOD
            MultiSelectionRow("未填写方式", id in selectedMethods, {
                draft = draft.copy(methods = toggleMealSelection(draft.methods, methodOptions, id))
            })
        }
        item(key = "categories") {
            FilterSection {
                FilterGroupHeader("制作分类", "${selectedCategories.size}/${categoryOptions.size}",
                    { draft = draft.copy(categories = null) }, { draft = draft.copy(categories = emptyList()) })
            }
        }
        items(preparationCategories, key = { "category:${it.id}" }) { category ->
            MultiSelectionRow(
                category.name, category.id in selectedCategories,
                { togglePreparationCategory(category.id) },
                secondary = "已停用".takeIf { category.archived },
            )
        }
        item(key = "category:${MealFilter.NO_PREPARATION_CATEGORY}") {
            val id = MealFilter.NO_PREPARATION_CATEGORY
            MultiSelectionRow(UNFILLED_PREPARATION_LABEL, id in selectedCategories, { togglePreparationCategory(id) })
        }
    }
}

private fun <T> toggleMealSelection(selected: List<T>?, options: Set<T>, value: T): List<T>? =
    toggleFilterSelection(selected?.toSet(), options, value)?.toList()

private fun <T> List<T>?.inOptionOrder(options: Set<T>, collapseAll: Boolean = true): List<T>? =
    this?.let { selected ->
        options.filter { it in selected }.takeUnless { collapseAll && it.isNotEmpty() && it.size == options.size }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiCategories(
    categories: List<Category>,
    selected: List<String>,
    trailing: @Composable () -> Unit = {},
    set: (List<String>) -> Unit,
) {
    var menu by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.take(8).forEach { category ->
            val checked = category.id in selected
            Choice(category.name + if (category.archived) "（已停用）" else "",
                { set(if (checked) selected - category.id else selected + category.id) }, selected = checked,
                icon = if (checked) designIcon(R.drawable.ks_check) else null)
        }
        if (categories.size > 8) Choice("更多分类", { menu = true }, icon = designIcon(R.drawable.ks_list_filter))
        trailing()
    }
    val extra = categories.drop(8).filter { it.id in selected }
    if (extra.isNotEmpty()) Secondary("已选更多分类 · " + extra.joinToString("、") { it.name })
    if (menu) {
        val selectedSet = remember(selected) { selected.toSet() }
        MultiSelectSheet(
            title = "选择制作分类",
            selected = categories.filter { it.id in selectedSet }.toSet(),
            options = categories,
            optionKey = { it.id },
            label = { it.name + if (it.archived) "（已停用）" else "" },
            onApply = { picked -> set(picked.map { it.id }) },
            dismiss = { menu = false },
            searchable = true,
            searchLabel = "搜索分类",
            empty = "没有匹配分类",
        )
    }
}

private val mealLineBreaks = Regex("[\r\n\u2028\u2029]")
private val singleLineMealText = VisualTransformation { text ->
    // Display stored line breaks as spaces, keeping the original text and cursor offsets.
    TransformedText(AnnotatedString(mealLineBreaks.replace(text.text, " ")), OffsetMapping.Identity)
}

private enum class MealOption(val label: String) {
    METHOD("用餐方式"), PREPARATION("制作分类")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealForm(
    records: Records,
    id: String?,
    initialDate: String,
    slot: MealSlot,
    model: AppViewModel,
    back: () -> Unit,
    viewDay: (() -> Unit)? = null,
) {
    val original = records.meals.find { it.id == id }
    var date by rememberSaveable { mutableStateOf(original?.date ?: initialDate) }
    var selectedSlot by rememberSaveable { mutableStateOf(original?.mealSlot ?: slot) }
    var atHome by rememberSaveable { mutableStateOf(original?.plannedAtHome ?: true) }
    var methodId by rememberSaveable {
        mutableStateOf(if (original != null) original.mealMethodId
            else records.methods.firstOrNull { it.id == DEFAULT_COOKING_METHOD_ID && !it.archived }?.id)
    }
    var selected by rememberSaveable { mutableStateOf<List<String>>(ArrayList(records.preparation[id].orEmpty())) }
    var newName by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf<MealOption?>(null) }
    var dishes by rememberSaveable { mutableStateOf(original?.dishes.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var delete by rememberSaveable { mutableStateOf(false) }
    val method = records.methods.find { it.id == methodId }
    // Archived items already used by the record being edited stay selectable; new records only offer active items.
    val originalMethodId = original?.mealMethodId
    val originalPreparation = original?.let { records.preparation[it.id] }.orEmpty().toSet()
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    val earlier = records.meals.asSequence().filter {
        it.id != original?.id && (it.date < date || (it.date == date && it.mealSlot.ordinal < selectedSlot.ordinal))
    }.maxWithOrNull(compareBy<MealRecord> { it.date }.thenBy { it.mealSlot.ordinal })

    fun openAdd(option: MealOption) {
        model.clearError()
        newName = ""
        adding = option
    }

    fun closeAdd() {
        adding = null
        model.clearError()
    }

    Column {
        Header(
            (if (original == null) "记录" else "编辑") + selectedSlot.label,
            back = back,
            action = {
                if (original != null && viewDay != null) {
                    OutlinedAction(
                        onClick = viewDay,
                        modifier = Modifier.semantics { contentDescription = "查看当天" },
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Icon(designIcon(R.drawable.ks_calendar_days), null, Modifier.size(16.dp))
                        Text("查看当天", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            },
        )
        Form {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateControl("日期", date, { date = it }, Modifier.weight(1f))
                Select("餐次", selectedSlot, MealSlot.entries, { it.label }, { selectedSlot = it }, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FieldLabel("是否计划在家吃", "必选")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("是", { atHome = true }, selected = atHome)
                    Choice("否", { atHome = false }, selected = !atHome)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FieldLabel("用餐方式", if (atHome) "必选" else "单选 · 可不填")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    records.methods.filter { !it.archived || it.id == originalMethodId || it.id == methodId }.forEach { option ->
                        // Keep the category draft while switching; saving with the final method decides what is stored.
                        Choice(option.name + if (option.archived) "（已停用）" else "",
                            { methodId = option.id.takeUnless { it == methodId } }, selected = methodId == option.id)
                    }
                    SquareIcon(designIcon(R.drawable.ks_plus), "新增用餐方式", enabled = !busy) {
                        openAdd(MealOption.METHOD)
                    }
                }
            }
            if (method?.showPreparationCategories == true) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("制作分类", "多选 · 选填")
                    MultiCategories(records.categories.filter {
                        it.scope == Scope.PREPARATION && (!it.archived || it.id in originalPreparation || it.id in selected)
                    }, selected, trailing = {
                            SquareIcon(designIcon(R.drawable.ks_plus), "新增制作分类", enabled = !busy) {
                                openAdd(MealOption.PREPARATION)
                            }
                        },
                    ) { selected = ArrayList(it) }
                }
            } else if (method != null && method.id == original?.mealMethodId && records.preparationNames(original.id).isNotEmpty()) {
                Secondary("历史制作分类 · " + records.preparationNames(original.id).joinToString("、"))
            }
            if (earlier != null) TextButton({
                dishes = earlier.dishes
                note = earlier.note
                if (method?.showPreparationCategories == true) {
                    val valid = records.categories.filter { !it.archived || it.id in originalPreparation }
                        .map { it.id }.toSet()
                    selected = ArrayList(records.preparation[earlier.id].orEmpty().filter { it in valid })
                }
            }) { Text("复制上一餐内容") }
            Field("菜品内容", dishes, { dishes = it }, transformation = singleLineMealText, placeholder = "今天吃了什么？")
            Field("备注", note, { note = it }, transformation = singleLineMealText, placeholder = "还有什么想记下的？")
            SaveActions(busy, error.takeIf { adding == null }, {
                val draft = MealDraft(id, date, selectedSlot, atHome, methodId, selected,
                    emptyList(), dishes, note)
                model.save(back) { saveMeal(draft) }
            }, original?.let { "删除这条用餐记录" }, { delete = true }, "保存${selectedSlot.label}记录")
        }
    }
    adding?.let { option ->
        AlertDialog(
            onDismissRequest = { if (!busy) closeAdd() },
            shape = DialogShape,
            title = { Text("新增${option.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("名称", newName, { newName = it })
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Primary("确定", {
                    val name = newName
                    model.save(::closeAdd) {
                        when (option) {
                            MealOption.METHOD -> saveMethod(null, name, order = null, archived = false, show = false)
                            MealOption.PREPARATION -> saveCategory(null, Scope.PREPARATION, null, name, order = null, archived = false)
                        }
                    }
                }, enabled = !busy && newName.isNotBlank())
            },
            dismissButton = { TextButton(::closeAdd, enabled = !busy) { Text("取消") } },
        )
    }
    if (delete && original != null) ConfirmDelete(
        "${original.date} · ${original.mealSlot.label}\n" + original.dishes.take(140),
        { delete = false }, { delete = false; model.save(back) { deleteMeal(original.id) } },
        title = "删除这条用餐记录？", note = "删除后，将更新今日进度、月度及全部记录统计。")
}
