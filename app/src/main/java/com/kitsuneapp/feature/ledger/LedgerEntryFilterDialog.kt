package com.kitsuneapp.feature.ledger

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.kitsuneapp.data.Category
import com.kitsuneapp.data.EntryType
import com.kitsuneapp.data.LedgerEntryFilters
import com.kitsuneapp.data.toggleFilterSelection
import com.kitsuneapp.ui.*

@Composable
internal fun LedgerEntryFilterDialog(
    applied: LedgerEntryFilters,
    categories: List<Category>,
    dismiss: () -> Unit,
    apply: (LedgerEntryFilters) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(applied) }
    val allTypes = remember { EntryType.entries.toSet() }
    val allCategories = remember(categories) { categories.mapTo(mutableSetOf()) { it.normalizedName } }
    val types = draft.types ?: allTypes
    val categoryNames = draft.categoryNames ?: allCategories
    val categoryCount = remember(allCategories, categoryNames) { allCategories.count { it in categoryNames } }

    SelectionSheet("筛选流水", dismiss, footer = {
        FilterSheetActions(reset = { draft = LedgerEntryFilters() }, apply = { apply(draft) })
    }) {
        item {
            FilterSection(first = true) {
                FilterGroupHeader("类型", null, { draft = draft.copy(types = null) },
                    { draft = draft.copy(types = emptySet()) })
                FilterChips(EntryType.entries, EntryType::label, { it in types }) { type ->
                    draft = draft.copy(types = toggleFilterSelection(draft.types, allTypes, type))
                }
            }
        }
        item {
            FilterSection {
                FilterGroupHeader("分类", "$categoryCount/${allCategories.size}",
                    { draft = draft.copy(categoryNames = null) },
                    { draft = draft.copy(categoryNames = emptySet()) })
            }
        }
        if (categories.isEmpty()) item { Secondary("当前钱包范围没有可选分类") }
        items(categories, key = { "category:${it.normalizedName}" }) { category ->
            val name = category.normalizedName
            MultiSelectionRow(category.name, name in categoryNames, {
                draft = draft.copy(categoryNames = toggleFilterSelection(draft.categoryNames, allCategories, name))
            }, icon = categoryGlyph(category.icon))
        }
        item {
            FilterSection {
                SelectionGroupTitle("备注关键词")
                Field("备注关键词", draft.note, { draft = draft.copy(note = it) }, showLabel = false)
            }
        }
    }
}
