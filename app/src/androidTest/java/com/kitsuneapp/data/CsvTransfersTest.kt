package com.kitsuneapp.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CsvTransfersTest {
    private lateinit var database: KitsuneDatabase
    private lateinit var repository: Repository
    private lateinit var csv: CsvTransfers

    @Before
    fun setUp() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, KitsuneDatabase::class.java).build()
        repository = Repository(database, newId())
        repository.initialize(true)
        csv = CsvTransfers(repository, SnapshotStore(context, repository))
    }

    @After
    fun tearDown() { database.close() }

    @Test
    fun mealPreviewRollsBackAndReceiptStopsRepeatOfIdlessFile() = runBlocking {
        val source = mealColumns.joinToString(",") + "\n,2026-11-21,LUNCH,true,下厨,\"[\"\"凉菜\"\"]\",面,\n"
        val document = CsvDocument.load(CsvKind.MEALS, source.byteInputStream())
        val before = repository.read()
        val preview = csv.preview(document, CsvMappings(), estimateCloud = true)
        assertEquals(1, preview.additions)
        assertTrue(checkNotNull(preview.snapshotBytes) > 0L)
        assertEquals(before, repository.read())
        csv.commit(document, CsvMappings())
        val applied = repository.read()
        assertEquals(1L, applied.state.revision)
        assertEquals(listOf("凉菜"), applied.preparationNames(applied.meals.single().id))
        assertEquals(1, csv.commit(document, CsvMappings()).duplicates)
        assertEquals(applied, repository.read())
    }

    @Test
    fun explicitMappingsResolveUnknownMethodAndSameCurrencyWallet() = runBlocking {
        repository.saveWallet(WalletDraft(null, "常规", "CNY", "0", 0, false, false))
        repository.saveWallet(WalletDraft(null, "旅行", "JPY", "0", 1, false, true))
        val before = repository.read()
        val method = before.methods.single { it.name == "外卖" }
        val regular = before.wallets.single { it.currencyCode == "CNY" }
        val travel = before.wallets.single { it.currencyCode == "JPY" }
        val source = mealColumns.joinToString(",") + "\n,2026-11-23,LUNCH,true,外送,[],汤,\n"
        val meal = CsvDocument.load(CsvKind.MEALS, source.byteInputStream())
        assertTrue(csv.preview(meal, CsvMappings()).errors.isNotEmpty())
        assertEquals(1, csv.commit(meal, CsvMappings(methods = mapOf("外送" to method.id))).additions)
        assertEquals(method.id, repository.read().meals.single().mealMethodId)

        val ledgerSource = ledgerColumns.joinToString(",") + "\n,2026-11-23,10:20,EXPENSE,另一钱包,CNY,2,早餐,,,,,\n"
        val entry = CsvDocument.load(CsvKind.LEDGER, ledgerSource.byteInputStream())
        val key = "另一钱包" to "CNY"
        assertTrue(csv.preview(entry, CsvMappings(wallets = mapOf(key to travel.id))).errors.isNotEmpty())
        assertEquals(1, csv.commit(entry, CsvMappings(wallets = mapOf(key to regular.id))).additions)
        assertEquals(regular.id, repository.read().entries.single().walletId)
    }

    @Test
    fun ledgerImportResolvesSameBatchRefundsAndRejectsTheWholeIncorrectBatch() = runBlocking {
        repository.saveWallet(WalletDraft(null, "常规", "CNY", "0", 0, false, false))
        val id = newId()
        val source = ledgerColumns.joinToString(",") + "\n,2026-11-21,10:20,REFUND,常规,CNY,2,早餐,,,,$id,\n" +
            "$id,2026-11-21,09:30,EXPENSE,常规,CNY,3,早餐,,,,,\n"
        val file = CsvDocument.load(CsvKind.LEDGER, source.byteInputStream())
        val invalid = CsvDocument.load(CsvKind.LEDGER, source.replace(",2,早餐", ",4,早餐").byteInputStream())
        val before = repository.read()
        assertTrue(csv.preview(invalid, CsvMappings()).errors.isNotEmpty())
        assertTrue(runCatching { csv.commit(invalid, CsvMappings()) }.isFailure)
        assertEquals(before, repository.read())
        assertEquals(2, csv.commit(file, CsvMappings()).additions)
        assertEquals(2, repository.read().entries.size)
    }

    @Test
    fun notesCsvMapsAuthorsAndRoundTripsArchivedReferences() = runBlocking {
        val id = newId()
        val lines = listOf(id, "2026-11-29T08:45", "", "外部记入者", "生活,家务",
            "任务“标题”", "含逗号, 引号\"\n下一行", "DONE", "true", "2026-11-29T09:30:00.000+08:00")
        val noteSource = notesCsv(lines, lines)
        val before = repository.read()
        assertEquals(listOf("外部记入者"), noteSource.noteAuthors())
        assertTrue(csv.preview(noteSource, CsvMappings()).errors.all { it.contains("请映射记入者") })
        val mappings = CsvMappings(noteAuthors = mapOf("外部记入者" to before.notePreferences.defaultAuthorId))
        val preview = csv.preview(noteSource, mappings, estimateCloud = true)
        assertEquals(1, preview.additions)
        assertEquals(1, preview.duplicates)
        assertTrue(preview.errors.isEmpty())
        assertEquals(before.state.arrayElements + 3, preview.elements)
        assertEquals(before, repository.read())
        csv.commit(noteSource, mappings)
        val inserted = repository.read()
        assertEquals(before.state.revision + 1, inserted.state.revision)
        assertEquals(lines[6], inserted.notes.single().content)
        assertEquals("2026-11-29T01:30:00.000Z", inserted.notes.single().completedAt)
        val author = inserted.noteAuthors.single()
        val category = inserted.noteCategories.single()
        repository.saveNoteAuthor(null, "替代", null, false)
        repository.saveNoteAuthor(author.id, author.name, null, true)
        repository.saveNoteCategory(category.id, category.name, null, true)
        val archived = repository.read()
        val output = java.io.ByteArrayOutputStream().also { csv.export(CsvKind.NOTES, it) }
        val exported = CsvDocument.load(CsvKind.NOTES, output.toByteArray().inputStream())
        assertEquals(1, csv.commit(exported, CsvMappings()).duplicates)
        assertTrue(csv.commit(exported, CsvMappings()).errors.isEmpty())
        assertEquals(archived, repository.read())
    }

    @Test
    fun notesCsvChecksExplicitIdsEvenWhenFileContainsPreviouslyImportedRowsWithoutIds() = runBlocking {
        val id = newId()
        val provided = listOf(id, "2026-11-29T07:31", "", "本人", "", "", "保留文本", "TODO", "false", "")
        val generated = provided.toMutableList().apply { this[0] = ""; this[6] = "无 ID" }
        val file = notesCsv(provided, generated)
        assertEquals(2, csv.commit(file, CsvMappings()).additions)
        val committed = repository.read()
        assertEquals(2, csv.commit(file, CsvMappings()).duplicates)
        assertEquals(committed, repository.read())
        repository.saveNote(NoteDraft.edit(committed.notes.single { it.id == id }).copy(content = "已在本机更新"))
        val changed = repository.read()
        assertEquals(1, csv.preview(file, CsvMappings()).duplicates)
        assertTrue(csv.preview(file, CsvMappings()).errors.single().contains("相同 ID"))
        assertTrue(runCatching { csv.commit(file, CsvMappings()) }.isFailure)
        assertEquals(changed, repository.read())
    }

    @Test
    fun notesCsvRollsBackNotesCategoriesReceiptsAndRevisionOnAnyInvalidRow() = runBlocking {
        val valid = listOf(newId(), "2026-11-29T23:59", "2026-11-30", "本人", "新建分类", "",
            "有效", "IN_PROGRESS", "false", "")
        val invalid = valid.toMutableList().apply {
            this[0] = newId()
            this[7] = "DONE"
        }
        val conflict = valid.toMutableList().apply { this[6] = "相同 ID 的不同文本" }
        val initial = repository.read()
        for (file in listOf(notesCsv(valid, invalid), notesCsv(valid, conflict))) {
            val preview = csv.preview(file, CsvMappings())
            assertEquals(1, preview.additions)
            assertEquals(1, preview.errors.size)
            assertTrue(runCatching { csv.commit(file, CsvMappings()) }.isFailure)
            assertEquals(initial, repository.read())
            assertTrue(database.records().receipts().isEmpty())
        }
    }

    private suspend fun notesCsv(vararg records: List<String>): CsvDocument {
        val writer = java.io.StringWriter()
        writer.write("\uFEFF")
        writer.writeCsvRow(noteColumns)
        records.forEach { writer.writeCsvRow(it) }
        return CsvDocument.load(CsvKind.NOTES, writer.toString().byteInputStream())
    }

}
