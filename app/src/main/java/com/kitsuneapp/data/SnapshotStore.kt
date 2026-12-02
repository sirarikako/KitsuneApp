package com.kitsuneapp.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class BackupKind { AUTO, MANUAL, PRE_RESTORE }
private const val BACKUP_FORMAT_VERSION = 4

data class SnapshotInfo(
    val datasetId: String, val snapshotId: String, val revision: Long, val exportedAt: String, val kind: BackupKind,
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
) {
    val includesNotes get() = formatVersion >= 3
}
data class SnapshotCounts(
    val meals: Int, val wallets: Int, val entries: Int, val notes: Int, val noteAuthors: Int, val noteCategories: Int,
)
class StagedSnapshot internal constructor(
    val info: SnapshotInfo,
    val counts: SnapshotCounts,
    internal val db: KitsuneDatabase,
    private val context: Context,
    private val name: String,
) : Closeable {
    private val closed = AtomicBoolean()

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                db.close()
            } finally {
                context.deleteDatabase(name)
            }
        }
    }
}

class SnapshotStore(private val context: Context, private val repository: Repository) {
    suspend fun export(kind: BackupKind, output: OutputStream): SnapshotInfo = withContext(Dispatchers.IO) {
        repository.database.withTransaction {
            val data = repository.ownedState()
            val dao = repository.dao
            require(dao.fitsSnapshot(dao.countElements())) { "当前数据超过完整备份的记录上限" }
            val info = SnapshotInfo(data.datasetId, newId(), data.revision, backupTimestamp(), kind)
            jsonWriter(output).use { writer ->
                writer.beginObject()
                writer.field("format", "kitsune-backup")
                writer.field("formatVersion", BACKUP_FORMAT_VERSION)
                writer.field("datasetId", info.datasetId)
                writer.field("snapshotId", info.snapshotId)
                writer.field("revision", info.revision.toString())
                writer.field("exportedAt", info.exportedAt)
                writer.field("backupKind", info.kind)
                writer.name("data").beginObject()
                writer.array("categories", dao::categoryPage, Category::id) {
                    row(categoryFields, it.id, it.scope, it.walletId, it.name, it.sortOrder, it.archived, it.isDefault,
                        it.icon?.name, it.createdAt, it.updatedAt)
                }
                writer.name("meals").beginObject()
                writer.array("methods", dao::methodPage, MealMethod::id) {
                    row(methodFields, it.id, it.name, it.sortOrder, it.archived, it.showPreparationCategories,
                        it.createdAt, it.updatedAt)
                }
                writer.array("records", dao::mealPage, MealRecord::id) {
                    row(mealFields, it.id, it.date, it.mealSlot, it.plannedAtHome, it.mealMethodId, dao.preparationIds(it.id),
                        it.dishes, it.note, it.createdAt, it.updatedAt)
                }
                writer.endObject()
                writer.name("ledger").beginObject()
                writer.array("wallets", dao::walletPage, Wallet::id) {
                    row(walletFields, it.id, it.name, it.currencyCode, it.currencyScale, it.openingBalanceMinor.toString(),
                        it.sortOrder, it.archived, it.separateAccounting, it.incomeCategoryMode, it.expenseCategoryMode,
                        it.createdAt, it.updatedAt)
                }
                writer.array("entries", dao::entryPage, FinancialEntry::id) {
                    row(entryFields, it.id, it.date, it.time, it.type, it.walletId, it.amountMinor.toString(), it.categoryId,
                        it.toWalletId, it.toAmountMinor?.toString(), it.originalExpenseId, it.note,
                        it.createdAt, it.updatedAt)
                }
                writer.endObject()
                writer.name("notes").beginObject()
                writer.array("authors", dao::noteAuthorPage, NoteAuthor::id) {
                    row(noteOptionFields, it.id, it.name, it.sortOrder, it.archived, it.createdAt, it.updatedAt)
                }
                writer.array("categories", dao::noteCategoryPage, NoteCategory::id) {
                    row(noteCategoryFields, it.id, it.name, it.sortOrder, it.archived, it.createdAt, it.updatedAt, it.defaultHidden)
                }
                writer.array("records", dao::notePage, NoteRecord::id) {
                    row(noteFields, it.id, it.recordedDate, it.recordedTime, it.dueDate, it.authorId, it.categoryId, it.title,
                        it.content, it.status, it.pinned, it.completedAt, it.createdAt, it.updatedAt)
                }
                writer.endObject()
                writer.name("settings").beginObject()
                writer.name("theme")
                val theme = checkNotNull(dao.theme())
                writer.row(themeFields, theme.themeMode, theme.colorSource, theme.presetId, theme.customSeedColor)
                val notes = checkNotNull(dao.notePreferences())
                writer.name("notes").row(noteSettingsFields, notes.defaultAuthorId, notes.defaultRange, notes.sort,
                    notes.showCompletedInAll, notes.showHomeOverview)
                writer.endObject()
                writer.name("importReceipts").beginArray()
                walkReceipts(dao) { receipt ->
                    writer.row(receiptFields, receipt.kind, receipt.sha256, receipt.importedAt)
                }
                writer.endArray()
                writer.endObject().endObject()
            }
            info
        }
    }

    suspend fun measure(): Long {
        var size = 0L
        export(BackupKind.AUTO, object : OutputStream() {
            override fun write(value: Int) { size++ }
            override fun write(value: ByteArray, offset: Int, length: Int) { size += length }
        })
        return size
    }

    suspend fun stage(input: InputStream): StagedSnapshot = withContext(Dispatchers.IO) {
        val name = File(context.cacheDir, "stage-" + newId() + ".db").path
        val stage = Room.databaseBuilder(context, KitsuneDatabase::class.java, name)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE).build()
        try {
            val info = stage.withTransaction {
                val parsed = jsonReader(input).use { parse(JsonInput(it), stage.records()) }
                stage.records().validateStaged()
                parsed
            }
            val dao = stage.records()
            currentCoroutineContext().ensureActive()
            val counts = SnapshotCounts(dao.mealCount(), dao.walletCount(), dao.entryCount(),
                dao.noteCount(), dao.noteAuthorCount(), dao.noteCategoryCount())
            StagedSnapshot(info, counts, stage, context, name)
        } catch (error: Throwable) {
            stage.close()
            context.deleteDatabase(name)
            throw error
        }
    }

    suspend fun restore(staged: StagedSnapshot, beforeCommit: suspend () -> Unit = {},
                        protect: suspend (DataState) -> Unit) = withContext(Dispatchers.IO) {
        repository.writes.withLock {
            val state = repository.ownedState()
            if (state.revision != 0L || repository.dao.noteCount() != 0) protect(state)
            beforeCommit()
            val source = staged.db.records()
            val target = repository.dao
            repository.database.withTransaction {
                check(repository.ownedState() == state) { "本机数据已变化，请重新确认恢复" }
                val sameDataset = state.datasetId == staged.info.datasetId
                val incomeDefaultWalletIds = if (sameDataset) target.incomeDefaultWalletIds().toSet() else emptySet()
                target.clearEntries()
                target.clearPreparation()
                target.clearMeals()
                target.clearMethods()
                target.clearCategories()
                target.clearWallets()
                target.clearNotes()
                target.clearNotePreferences()
                target.clearNoteAuthors()
                target.clearNoteCategories()
                target.clearReceipts()
                walk(source::walletPage, Wallet::id) { wallet ->
                    target.insertWallet(wallet.copy(defaultToIncome = wallet.id in incomeDefaultWalletIds))
                }
                walk(source::categoryPage, Category::id) { target.insertCategory(it) }
                walk(source::methodPage, MealMethod::id) { target.insertMethod(it) }
                walk(source::mealPage, MealRecord::id) { meal ->
                    target.insertMeal(meal)
                    source.preparationIds(meal.id).chunked(128).forEach { ids ->
                        target.insertPreparation(ids.map { MealPreparationCategory(meal.id, it) })
                    }
                }
                walk(source::entryPage, FinancialEntry::id) { target.insertEntry(it) }
                walk(source::noteAuthorPage, NoteAuthor::id) { target.insertNoteAuthor(it) }
                walk(source::noteCategoryPage, NoteCategory::id) { target.insertNoteCategory(it) }
                walk(source::notePage, NoteRecord::id) { target.insertNote(it) }
                target.put(checkNotNull(source.notePreferences()))
                walkReceipts(source) { target.insert(it) }
                target.put(checkNotNull(source.theme()))
                val defaultWalletId = state.defaultWalletId?.takeIf {
                    sameDataset && target.wallet(it)?.archived == false
                }
                target.put(state.copy(datasetId = staged.info.datasetId,
                    revision = Math.addExact(state.revision, 1L), generation = Math.addExact(state.generation, 1L),
                    arrayElements = target.countElements(), defaultWalletId = defaultWalletId))
            }
            repository.notifyChanged()
        }
    }

    private suspend fun parse(input: JsonInput, dao: RecordsDao): SnapshotInfo = with(input) {
        val values = mutableMapOf<String, String>()
        var version = 0
        val sections = DataSections()
        val envelope = setOf("format", "formatVersion", "datasetId", "snapshotId", "revision", "exportedAt", "backupKind", "data")
        obj(envelope) { key ->
            when (key) {
                "format" -> require(string() == "kitsune-backup") { "文件不是 Kitsune 完整备份" }
                "formatVersion" -> {
                    version = int()
                    require(version in 1..BACKUP_FORMAT_VERSION) { "不支持此备份格式版本" }
                }
                "data" -> readData(this, dao, sections)
                else -> values[key] = string()
            }
        }
        require(version != 1 || !sections.hasCategoryIcons) { "备份版本 1 不支持分类图标字段" }
        if (version >= 4) {
            require(!sections.missingDefaultHidden) { "备份缺少记事分类的默认隐藏字段" }
        } else {
            require(!sections.hasDefaultHidden) { "此备份版本不支持记事分类的默认隐藏字段" }
        }
        val exportedAt = values.getValue("exportedAt")
        if (version >= 3) {
            require(sections.hasNotes && sections.hasNoteSettings) { "备份缺少记事模块或记事设置" }
            require(!sections.missingCurrentFields) { "备份缺少当前版本的分类或钱包字段" }
            require(dao.fitsSnapshot(count)) { ARRAY_CAPACITY_ERROR }
        } else {
            require(count <= MAX_ARRAY_ELEMENTS) { ARRAY_CAPACITY_ERROR }
            require(!sections.hasNotes && !sections.hasNoteSettings && !sections.hasNoteReceipts) {
                "此备份版本不支持记事模块"
            }
            dao.insertNoteAuthor(initialNoteAuthor(canonicalTimestamp(exportedAt)))
            dao.put(NotePreferences())
        }
        require(reader.peek() == JsonToken.END_DOCUMENT) { "备份文件末尾包含多余内容" }
        SnapshotInfo(validateId(values.getValue("datasetId")), validateId(values.getValue("snapshotId")),
            parseLongString(values.getValue("revision")).also { require(it >= 0) { "修订号不能为负数" } },
            backupTimestamp(exportedAt), BackupKind.valueOf(values.getValue("backupKind")), version)
    }

    private class DataSections {
        var hasCategoryIcons = false
        var missingCurrentFields = false
        var hasNotes = false
        var hasNoteSettings = false
        var hasNoteReceipts = false
        var hasDefaultHidden = false
        var missingDefaultHidden = false
    }

    private suspend fun readData(input: JsonInput, dao: RecordsDao, sections: DataSections) = with(input) {
        obj(setOf("categories", "meals", "ledger", "settings", "importReceipts"), setOf("notes")) { key ->
            when (key) {
                "categories" -> list {
                    val category = row(categoryFields)
                    if (category.has("icon")) sections.hasCategoryIcons = true
                    if (!category.has("walletId") || !category.has("icon")) sections.missingCurrentFields = true
                    dao.insertCategory(category.category())
                }
                "meals" -> obj(setOf("methods", "records")) { field ->
                    if (field == "methods") list { dao.insertMethod(row(methodFields).method()) }
                    else list {
                        val row = row(mealFields)
                        val meal = row.meal()
                        dao.insertMeal(meal)
                        row.idList("preparationCategoryIds").chunked(128).forEach { ids ->
                            dao.insertPreparation(ids.map { MealPreparationCategory(meal.id, it) })
                        }
                    }
                }
                "ledger" -> obj(setOf("wallets", "entries")) { field ->
                    if (field == "wallets") list {
                        val wallet = row(walletFields)
                        if (walletFields.any { it.absent && !wallet.has(it.key) }) sections.missingCurrentFields = true
                        dao.insertWallet(wallet.wallet())
                    } else list { dao.insertEntry(row(entryFields).entry()) }
                }
                "notes" -> {
                    sections.hasNotes = true
                    obj(setOf("authors", "categories", "records")) { field ->
                        when (field) {
                            "authors" -> list { dao.insertNoteAuthor(row(noteOptionFields).noteAuthor()) }
                            "categories" -> list {
                                val category = row(noteCategoryFields)
                                if (category.has("defaultHidden")) sections.hasDefaultHidden = true
                                else sections.missingDefaultHidden = true
                                dao.insertNoteCategory(category.noteCategory())
                            }
                            "records" -> list { dao.insertNote(row(noteFields).note()) }
                        }
                    }
                }
                "settings" -> obj(setOf("theme"), setOf("notes")) { field ->
                    if (field == "theme") dao.put(row(themeFields).theme())
                    else {
                        sections.hasNoteSettings = true
                        dao.put(row(noteSettingsFields).noteSettings())
                    }
                }
                "importReceipts" -> list {
                    val receipt = row(receiptFields).receipt()
                    if (receipt.kind == CsvKind.NOTES) sections.hasNoteReceipts = true
                    dao.insert(receipt)
                }
            }
        }
    }
}

internal suspend fun <T> walk(page: suspend (String) -> List<T>, id: (T) -> String, action: suspend (T) -> Unit) {
    var cursor = ""
    while (true) {
        currentCoroutineContext().ensureActive()
        val batch = page(cursor)
        if (batch.isEmpty()) return
        for (value in batch) {
            currentCoroutineContext().ensureActive()
            action(value)
        }
        cursor = id(batch.last())
    }
}

private suspend fun walkReceipts(dao: RecordsDao, action: suspend (ImportReceipt) -> Unit) {
    for (kind in CsvKind.entries.sortedBy { it.name }) walk({ dao.receiptPage(kind, it) }, ImportReceipt::sha256, action)
}

private suspend fun <T> JsonWriter.array(name: String, page: suspend (String) -> List<T>, id: (T) -> String,
                                          write: suspend JsonWriter.(T) -> Unit) {
    name(name).beginArray()
    walk(page, id) { write(it) }
    endArray()
}

private suspend fun RecordsDao.validateStaged() {
    val preferences = checkNotNull(notePreferences())
    require(noteAuthor(preferences.defaultAuthorId)?.archived == false) { "备份中的默认记入者不存在或已停用" }
    require(defaultCount(Scope.INCOME) == 1 && defaultCount(Scope.EXPENSE) == 1) { "缺少全局兜底分类" }
    require(inconsistentCurrency() == 0) { "同一币种钱包使用了不同精度" }
    require(invalidPreparation() == 0) { "制作分类关联无效" }
    require(invalidEntryCategory() == 0) { "账目引用了不属于该钱包或类型的分类" }
    require(invalidTransfer() == 0) { "同币种转账两侧金额不一致" }
    require(invalidRefund() == 0) { "退款原支出或币种无效" }
    var expense = ""
    var remaining = 0L
    var lastId = ""
    while (true) {
        currentCoroutineContext().ensureActive()
        val page = refundPage(expense, lastId)
        if (page.isEmpty()) break
        for (row in page) {
            if (expense != row.expenseId) {
                expense = row.expenseId
                remaining = row.originalAmount
            }
            require(row.refundAmount <= remaining) { "退款累计超过原支出金额" }
            remaining -= row.refundAmount
            lastId = row.refundId
        }
    }
}
