package com.kitsuneapp.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SnapshotTest {
    private lateinit var database: KitsuneDatabase
    private lateinit var repository: Repository
    private lateinit var store: SnapshotStore
    private lateinit var context: Context
    private lateinit var sample: String

    @Before
    fun setUp() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        sample = instrumentation.context.assets.open("backup-v1.json").bufferedReader().use { it.readText() }
        database = Room.inMemoryDatabaseBuilder(context, KitsuneDatabase::class.java).build()
        repository = Repository(database, newId())
        repository.initialize(true)
        store = SnapshotStore(context, repository)
    }

    @After
    fun tearDown() { database.close() }

    @Test
    fun documentedFixtureRoundTripsWithHistoricalFieldsAndAccurateBalances() = runBlocking {
        store.stage(sample.byteInputStream()).use { staged ->
            assertEquals(SnapshotCounts(1, 2, 3, 0, 1, 0), staged.counts)
            assertEquals("2026-11-16T20:00:00.000+08:00", staged.info.exportedAt)
            store.restore(staged) { fail("Fresh database should not require protection") }
            assertEquals(1L, repository.read().state.revision)
            assertEquals(staged.info.datasetId, repository.read().state.datasetId)
        }
        val records = repository.read()
        assertTrue(records.categories.all { it.icon == null })
        val ledger = Ledger(records)
        val wallets = records.wallets.associateBy { it.currencyCode }
        assertEquals("8000", ledger.balance()[wallets.getValue("CNY").id].toString())
        assertEquals("200", ledger.balance()[wallets.getValue("JPY").id].toString())
        assertTrue(wallets.getValue("JPY").separateAccounting)
        val output = ByteArrayOutputStream()
        store.export(BackupKind.MANUAL, output)
        assertTrue(output.toString("UTF-8").contains("\"openingBalanceMinor\": \"10000\""))
        store.stage(output.toByteArray().inputStream()).use { assertEquals(SnapshotCounts(1, 2, 3, 0, 1, 0), it.counts) }
    }

    @Test
    fun categoryIconsRoundTripThroughFullBackup() = runBlocking {
        val preparation = repository.read().categories.first { it.scope == Scope.PREPARATION }
        assertNull(preparation.icon)
        repository.saveCategory(null, Scope.INCOME, null, "工资", null, false, CategoryIcon.WORK)
        val category = repository.read().categories.single { it.name == "工资" }
        val output = ByteArrayOutputStream()
        store.export(BackupKind.MANUAL, output)
        val backup = output.toString("UTF-8")
        assertTrue(backup.contains("\"formatVersion\": 4"))
        assertTrue(backup.contains("\"icon\": \"WORK\""))
        store.stage(backup.byteInputStream()).use { staged ->
            assertEquals(category, staged.db.records().category(category.id))
        }
    }

    @Test
    fun incomePreferenceStaysLocalAndSurvivesRestoringTheSameDataset() = runBlocking {
        store.stage(sample.byteInputStream()).use { store.restore(it) { error("Unexpected protection backup") } }
        val wallet = repository.read().wallets.single { it.currencyCode == "JPY" }
        repository.saveWallet(WalletDraft(wallet.id, wallet.name, wallet.currencyCode,
            money(wallet.openingBalanceMinor, wallet.currencyScale), wallet.sortOrder, wallet.archived,
            wallet.separateAccounting, defaultToIncome = true))
        assertTrue(repository.read().wallets.single { it.id == wallet.id }.defaultToIncome)

        val output = ByteArrayOutputStream()
        val info = store.export(BackupKind.MANUAL, output)
        val backup = output.toString("UTF-8")
        assertFalse(backup.contains("defaultToIncome"))
        store.stage(backup.byteInputStream()).use { store.restore(it) {} }
        assertTrue(repository.read().wallets.single { it.id == wallet.id }.defaultToIncome)

        store.stage(backup.replace(info.datasetId, newId()).byteInputStream()).use { store.restore(it) {} }
        assertFalse(repository.read().wallets.single { it.id == wallet.id }.defaultToIncome)
    }

    @Test
    fun allBackupKindsStorePlusEightAndRestoreCanonicalUtc() = runBlocking {
        val sha = "ab".repeat(32)
        val fixture = sample.replace("\"importReceipts\": []", """"importReceipts": [
            {"kind":"LEDGER","sha256":"$sha","importedAt":"2026-11-16T20:30:00.456Z"}
        ]""")
        store.stage(fixture.byteInputStream()).use { store.restore(it) { error("Unexpected protection backup") } }
        val source = repository.read()
        val absoluteTime = Regex(""""(?:exportedAt|createdAt|updatedAt|importedAt)": "([^"]+)"""")

        for (kind in BackupKind.entries) {
            val output = ByteArrayOutputStream()
            val info = store.export(kind, output)
            val json = output.toString("UTF-8")
            val times = absoluteTime.findAll(json).map { it.groupValues[1] }.toList()
            assertEquals(26, times.size)
            assertEquals(info.exportedAt, times.first())
            assertTrue(times.all { it.endsWith("+08:00") })
            assertTrue(json.contains("\"importedAt\": \"2026-11-17T04:30:00.456+08:00\""))
            if (kind == BackupKind.AUTO) assertEquals(output.size().toLong(), store.measure())

            store.stage(output.toByteArray().inputStream()).use { staged ->
                val dao = staged.db.records()
                assertEquals(info, staged.info)
                assertEquals(source.categories, dao.categories())
                assertEquals(source.methods, dao.methods())
                assertEquals(source.meals, dao.meals())
                assertEquals(source.wallets, dao.wallets())
                assertEquals(source.entries, dao.entries())
                assertEquals(repository.dao.receipts(), dao.receipts())
            }
        }
    }

    @Test
    fun oldV1DefaultsAndFailedProtectionPreserveCurrentDataset() = runBlocking {
        val previous = sample.replace(Regex("\"walletId\":null,"), "")
            .replace(Regex(",\"separateAccounting\":(?:true|false),\"incomeCategoryMode\":\"DEFAULT\",\"expenseCategoryMode\":\"DEFAULT\""), "")
        repository.applyTheme(ThemePreferences(themeMode = ThemeMode.DARK))
        val before = repository.read()
        store.stage(previous.byteInputStream()).use { staged ->
            assertTrue(runCatching { store.restore(staged) { error("无法保存保护文件") } }.isFailure)
            assertEquals(before, repository.read())
            assertTrue(staged.db.records().wallets().none { it.separateAccounting })
            assertTrue(staged.db.records().wallets().all { it.incomeCategoryMode == CategoryMode.DEFAULT })
        }
    }

    @Test
    fun rejectsDuplicateKeysUnknownVersionBadForeignKeysAndMissingTime() = runBlocking {
        val before = repository.read()
        val malformed = listOf(
            sample.replace("\"formatVersion\": 1", "\"formatVersion\": 9"),
            sample.replace("\"formatVersion\": 1", "\"formatVersion\": 1, \"formatVersion\": 1"),
            sample.replace("\"time\":\"18:30\",", ""),
            sample.replace("\"toWalletId\":\"40000000-0000-4000-8000-000000000002\"", "\"toWalletId\":\"40000000-0000-4000-8000-000000000099\""),
            sample.replace("\"amountMinor\":\"280\"", "\"amountMinor\":\"1281\""),
        )
        malformed.forEach { assertTrue(runCatching { store.stage(it.byteInputStream()).close() }.isFailure) }
        assertEquals(before, repository.read())
    }

    @Test
    fun documentedV3BackupRestoresMealsLedgerAndNotesTogether() = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        assets.open("backup-v3.json").use { input ->
            store.stage(input).use { staged ->
                assertEquals(SnapshotCounts(1, 2, 3, 1, 1, 0), staged.counts)
                store.restore(staged) { fail("Fresh database should not require protection") }
            }
        }
        val records = repository.read()
        val note = records.notes.single()
        assertEquals("整理购物清单", note.title)
        assertEquals("核对库存\n补充常用干货", note.content)
        assertTrue(note.pinned)
        assertEquals(NoteStatus.TODO, note.status)
        assertEquals(records.notePreferences.defaultAuthorId, note.authorId)
        assertEquals(records.state.arrayElements, database.records().countElements())
    }

    @Test
    fun notesRoundTripAndOldVersionsRequireProtectionBeforeReplacement() = runBlocking {
        val initial = repository.read()
        repository.saveNoteAuthor(null, "同事", null, false)
        repository.saveNoteCategory(null, "生活", null, false)
        val category = repository.read().noteCategories.single()
        val originalAuthor = initial.noteAuthors.single()
        repository.saveNote(NoteDraft(recordedDate = "2026-11-29", recordedTime = "08:45", dueDate = "2026-12-01",
            authorId = originalAuthor.id, categoryId = category.id, content = "第一行\n第二行", status = NoteStatus.DONE, pinned = true))
        repository.saveNoteAuthor(originalAuthor.id, originalAuthor.name, null, true)
        repository.saveNoteCategory(category.id, category.name, null, true, defaultHidden = true)
        repository.updateNotePreferences { it.copy(defaultRange = NoteRange.MEMOS, sort = NoteSort.DUE,
            showCompletedInAll = true, showHomeOverview = false) }
        val before = repository.read()
        val full = ByteArrayOutputStream().also { store.export(BackupKind.AUTO, it) }.toByteArray()
        store.stage(full.inputStream()).use { staged ->
            assertEquals(SnapshotCounts(0, 0, 0, 1, 2, 1), staged.counts)
            assertEquals(before.notes, staged.db.records().notes())
            assertEquals(before.notePreferences, staged.db.records().notePreferences())
            assertEquals(before.noteAuthors, staged.db.records().noteAuthors())
            assertEquals(before.noteCategories, staged.db.records().noteCategories())
            assertTrue(staged.db.records().noteCategories().single().defaultHidden)
        }
        val legacyJson = JsonParser.parseString(full.toString(Charsets.UTF_8)).asJsonObject
        legacyJson.getAsJsonObject("data").getAsJsonObject("notes").getAsJsonArray("categories")[0]
            .asJsonObject.remove("defaultHidden")
        assertTrue(runCatching { store.stage(legacyJson.toString().byteInputStream()).close() }.isFailure)
        legacyJson.addProperty("formatVersion", 3)
        store.stage(legacyJson.toString().byteInputStream()).use { staged ->
            assertEquals(3, staged.info.formatVersion)
            store.restore(staged) {}
        }
        assertFalse(repository.read().noteCategories.single().defaultHidden)
        assertEquals(before.notes, repository.read().notes)
        store.stage(full.inputStream()).use { staged -> store.restore(staged) {} }
        val beforeLegacyRestore = repository.read()
        assertEquals(before.noteCategories, beforeLegacyRestore.noteCategories)
        val protected = ByteArrayOutputStream()
        for (version in 1..2) {
            val legacy = sample.replace("\"formatVersion\": 1", "\"formatVersion\": $version")
            store.stage(legacy.byteInputStream()).use { staged ->
                assertEquals(version, staged.info.formatVersion)
                assertEquals(0, staged.counts.notes)
                assertTrue(runCatching { store.restore(staged) { error("保护文件写入失败") } }.isFailure)
                assertEquals(beforeLegacyRestore, repository.read())
                assertTrue(runCatching {
                    store.restore(staged, beforeCommit = { error("恢复已取消") }) {}
                }.isFailure)
                assertEquals(beforeLegacyRestore, repository.read())
                if (version == 2) store.restore(staged) { state ->
                    assertEquals(beforeLegacyRestore.state, state)
                    store.export(BackupKind.PRE_RESTORE, protected)
                }
            }
        }
        val restored = repository.read()
        assertTrue(restored.notes.isEmpty())
        assertTrue(restored.noteCategories.isEmpty())
        assertEquals(listOf("本人"), restored.noteAuthors.map { it.name })
        assertEquals(NotePreferences(), restored.notePreferences)
        assertEquals(beforeLegacyRestore.state.revision + 1, restored.state.revision)
        assertEquals(beforeLegacyRestore.state.generation + 1, restored.state.generation)
        assertEquals(beforeLegacyRestore.state.installationId, restored.state.installationId)
        store.stage(protected.toByteArray().inputStream()).use { staged ->
            assertEquals(BackupKind.PRE_RESTORE, staged.info.kind)
            assertEquals(before.notes, staged.db.records().notes())
        }
        val next = ByteArrayOutputStream().also { store.export(BackupKind.AUTO, it) }.toByteArray()
        store.stage(next.inputStream()).use { staged ->
            assertEquals(4, staged.info.formatVersion)
            assertEquals(0, staged.counts.notes)
            repository.saveNote(NoteDraft(recordedDate = "2026-11-29", recordedTime = "10:00",
                authorId = restored.notePreferences.defaultAuthorId, content = "稍后新增"))
            var protection = false
            store.restore(staged) { protection = true }
            assertTrue(protection)
            assertTrue(repository.read().notes.isEmpty())
        }
    }

    @Test
    fun fullLegacyJsonRestoresAndRoundTripsWithTheSystemAuthor() = runBlocking {
        val legacy = File.createTempFile("legacy-capacity", ".json", context.cacheDir)
        val current = File.createTempFile("current-capacity", ".json", context.cacheDir)
        try {
            val (prefix, suffix) = sample.split("\"importReceipts\": []", limit = 2)
            // The fixture contains 11 entities and one preparation association.
            val receiptCount = MAX_ARRAY_ELEMENTS - 12
            legacy.bufferedWriter().use { writer ->
                writer.append(prefix).append("\"importReceipts\": [")
                repeat(receiptCount) { index ->
                    if (index > 0) writer.append(',')
                    val sha = index.toString(16).padStart(64, '0')
                    writer.append("""{"kind":"MEALS","sha256":"$sha","importedAt":"2026-11-16T10:00:00.000Z"}""")
                }
                writer.append(']').append(suffix)
            }
            legacy.inputStream().use { input ->
                store.stage(input).use { staged ->
                    assertEquals(MAX_ARRAY_ELEMENTS + 1, staged.db.records().countElements())
                    store.restore(staged) { fail("Fresh database should not require protection") }
                }
            }
            repository.updateNotePreferences { it.copy(showHomeOverview = false) }
            val state = repository.ownedState()
            assertEquals(MAX_ARRAY_ELEMENTS + 1, state.arrayElements)
            assertTrue(runCatching { repository.saveNoteAuthor(null, "额外记入者", null, false) }.isFailure)
            assertEquals(state, repository.ownedState())
            current.outputStream().use { store.export(BackupKind.MANUAL, it) }
            current.inputStream().use { input ->
                store.stage(input).use { staged ->
                    assertEquals(4, staged.info.formatVersion)
                    assertEquals(MAX_ARRAY_ELEMENTS + 1, staged.db.records().countElements())
                    assertEquals(SELF_NOTE_AUTHOR_ID, staged.db.records().noteAuthors().single().id)
                    assertEquals(false, staged.db.records().notePreferences()?.showHomeOverview)
                }
            }
        } finally {
            legacy.delete()
            current.delete()
        }
    }

    @Test
    fun versionFiveNoteCategoriesMigrateWithDefaultHiddenOff() = runBlocking {
        val name = "note-visibility-migration-" + newId()
        val id = newId()
        val stamp = utcNow()
        val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KitsuneDatabase::class.java)
        try {
            migration.createDatabase(name, 5).use { old ->
                old.execSQL(
                    """INSERT INTO NoteCategory (id, name, normalizedName, sortOrder, archived, createdAt, updatedAt)
                        VALUES (?, '生活', '生活', 7, 1, ?, ?)""",
                    arrayOf<Any>(id, stamp, stamp),
                )
            }
            val upgraded = Room.databaseBuilder(context, KitsuneDatabase::class.java, name).build()
            try {
                assertEquals(NoteCategory(id, "生活", "生活", 7, true, stamp, stamp), upgraded.records().noteCategory(id))
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun fullVersionFourDatabaseCanBeEditedAndExportedAfterMigration() = runBlocking {
        val state = repository.ownedState()
        val name = "capacity-migration-" + newId()
        val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), KitsuneDatabase::class.java)
        try {
            migration.createDatabase(name, 4).use { old ->
                old.execSQL(
                    "INSERT INTO DataState (`key`, installationId, datasetId, revision, generation, arrayElements) VALUES (0, ?, ?, 0, 0, ?)",
                    arrayOf<Any>(state.installationId, state.datasetId, MAX_ARRAY_ELEMENTS),
                )
                old.execSQL(
                    "INSERT INTO ThemePreferences (`key`, themeMode, colorSource, presetId, customSeedColor) VALUES (0, 'SYSTEM', 'PRESET', 'apricot', '#C47A4A')",
                )
                old.execSQL(
                    """WITH RECURSIVE rows(n) AS (VALUES(1) UNION ALL SELECT n + 1 FROM rows WHERE n < $MAX_ARRAY_ELEMENTS)
                        INSERT INTO ImportReceipt (kind, sha256, importedAt)
                        SELECT 'MEALS', printf('%064x', n), '2026-11-16T10:00:00.000Z' FROM rows""",
                )
            }
            val upgraded = Room.databaseBuilder(context, KitsuneDatabase::class.java, name).build()
            try {
                val migrated = Repository(upgraded, state.installationId)
                migrated.initialize(false)
                assertEquals(MAX_ARRAY_ELEMENTS + 1, migrated.ownedState().arrayElements)
                migrated.updateNotePreferences { it.copy(defaultRange = NoteRange.DONE) }
                assertEquals(NoteRange.DONE, migrated.dao.notePreferences()?.defaultRange)
                assertEquals(1L, SnapshotStore(context, migrated).export(BackupKind.MANUAL, object : OutputStream() {
                    override fun write(value: Int) = Unit
                    override fun write(buffer: ByteArray, offset: Int, count: Int) = Unit
                }).revision)
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun rejectsMissingCurrentSectionsAndInvalidNoteReferencesAndCompletion() = runBlocking {
        val state = repository.read()
        repository.saveNote(NoteDraft(recordedDate = "2026-11-29", recordedTime = "08:45",
            authorId = state.notePreferences.defaultAuthorId, content = "待办"))
        val json = ByteArrayOutputStream().also { store.export(BackupKind.MANUAL, it) }.toString("UTF-8")
        val mutations = listOf<(com.google.gson.JsonObject) -> Unit>(
            { it.getAsJsonObject("data").remove("notes") },
            { it.getAsJsonObject("data").getAsJsonObject("settings").remove("notes") },
            { it.noteRow().remove("completedAt") },
            { it.noteRow().addProperty("status", "DONE") },
            { it.noteRow().addProperty("categoryId", newId()) },
            { it.noteRow().addProperty("authorId", newId()) },
            { it.getAsJsonObject("data").getAsJsonObject("notes").getAsJsonArray("authors")[0]
                .asJsonObject.addProperty("archived", true) },
            { it.addProperty("formatVersion", 2) },
            { it.addProperty("formatVersion", it.get("formatVersion").asInt + 1) },
        )
        val before = repository.read()
        for (mutate in mutations) {
            val broken = com.google.gson.JsonParser.parseString(json).asJsonObject.also(mutate)
            assertTrue("Malformed snapshot must fail: $broken",
                runCatching { store.stage(broken.toString().byteInputStream()).close() }.isFailure)
        }
        assertEquals(before, repository.read())
    }

    private fun com.google.gson.JsonObject.noteRow() =
        getAsJsonObject("data").getAsJsonObject("notes").getAsJsonArray("records")[0].asJsonObject

}
