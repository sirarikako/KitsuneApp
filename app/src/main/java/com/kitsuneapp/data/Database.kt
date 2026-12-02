package com.kitsuneapp.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Database(
    entities = [MealMethod::class, Category::class, MealRecord::class, MealPreparationCategory::class,
        Wallet::class, FinancialEntry::class, ThemePreferences::class, ImportReceipt::class, DataState::class,
        NoteAuthor::class, NoteCategory::class, NoteRecord::class, NotePreferences::class],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = SeedNotesOnMigration::class),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class KitsuneDatabase : RoomDatabase() {
    abstract fun records(): RecordsDao
}

internal suspend fun RecordsDao.fitsSnapshot(elements: Int): Boolean =
    elements <= MAX_ARRAY_ELEMENTS ||
        (elements == arrayElementLimit(true) && noteAuthor(SELF_NOTE_AUTHOR_ID) != null)

class SeedNotesOnMigration : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        val author = initialNoteAuthor(utcNow())
        val settings = NotePreferences()
        connection.prepare(
            "INSERT INTO NoteAuthor (id, name, normalizedName, sortOrder, archived, createdAt, updatedAt) VALUES (?, ?, ?, 0, 0, ?, ?)",
        ).use { statement ->
            statement.bindText(1, author.id)
            statement.bindText(2, author.name)
            statement.bindText(3, author.normalizedName)
            statement.bindText(4, author.createdAt)
            statement.bindText(5, author.updatedAt)
            statement.step()
        }
        connection.prepare(
            "INSERT INTO NotePreferences (`key`, defaultAuthorId, defaultRange, sort, showCompletedInAll, showHomeOverview) VALUES (0, ?, ?, ?, 0, 1)",
        ).use { statement ->
            statement.bindText(1, settings.defaultAuthorId)
            statement.bindText(2, settings.defaultRange.name)
            statement.bindText(3, settings.sort.name)
            statement.step()
        }
        connection.execSQL("UPDATE DataState SET arrayElements = arrayElements + 1 WHERE `key` = 0")
    }
}

@Dao
interface RecordsDao {
    @Query("SELECT * FROM DataState WHERE `key` = 0") suspend fun state(): DataState?
    @Upsert suspend fun put(state: DataState)
    @Query("UPDATE DataState SET revision = :revision, arrayElements = :count WHERE `key` = 0")
    suspend fun updateRevision(revision: Long, count: Int)
    @Query("UPDATE DataState SET defaultWalletId = :id WHERE `key` = 0")
    suspend fun setDefaultWallet(id: String?)
    @Query("SELECT * FROM ThemePreferences WHERE `key` = 0") suspend fun theme(): ThemePreferences?
    @Upsert suspend fun put(theme: ThemePreferences)

    @Query("SELECT * FROM NoteRecord ORDER BY recordedDate DESC, recordedTime DESC, id") suspend fun notes(): List<NoteRecord>
    @Query("SELECT * FROM NoteRecord WHERE id = :id") suspend fun note(id: String): NoteRecord?
    @Upsert suspend fun put(note: NoteRecord)
    @Query("DELETE FROM NoteRecord WHERE id = :id") suspend fun deleteNote(id: String): Int

    @Query("SELECT * FROM NoteAuthor ORDER BY sortOrder, id") suspend fun noteAuthors(): List<NoteAuthor>
    @Query("SELECT * FROM NoteAuthor WHERE id = :id") suspend fun noteAuthor(id: String): NoteAuthor?
    @Query("SELECT * FROM NoteAuthor WHERE normalizedName = :name") suspend fun noteAuthorByName(name: String): NoteAuthor?
    @Query("SELECT * FROM NoteAuthor WHERE archived = 0 ORDER BY sortOrder, id LIMIT 1") suspend fun activeNoteAuthor(): NoteAuthor?
    @Query("SELECT MAX(sortOrder) FROM NoteAuthor") suspend fun maxNoteAuthorOrder(): Int?
    @Upsert suspend fun put(author: NoteAuthor)

    @Query("SELECT * FROM NoteCategory ORDER BY sortOrder, id") suspend fun noteCategories(): List<NoteCategory>
    @Query("SELECT * FROM NoteCategory WHERE id = :id") suspend fun noteCategory(id: String): NoteCategory?
    @Query("SELECT * FROM NoteCategory WHERE normalizedName = :name") suspend fun noteCategoryByName(name: String): NoteCategory?
    @Query("SELECT MAX(sortOrder) FROM NoteCategory") suspend fun maxNoteCategoryOrder(): Int?
    @Upsert suspend fun put(category: NoteCategory)

    @Query("SELECT * FROM NotePreferences WHERE `key` = 0") suspend fun notePreferences(): NotePreferences?
    @Upsert suspend fun put(preferences: NotePreferences)

    @Query("SELECT * FROM MealMethod ORDER BY sortOrder, id") suspend fun methods(): List<MealMethod>
    @Query("SELECT MAX(sortOrder) FROM MealMethod") suspend fun maxMethodOrder(): Int?
    @Query("SELECT * FROM MealMethod WHERE id = :id") suspend fun method(id: String): MealMethod?
    @Query("SELECT * FROM MealMethod WHERE normalizedName = :name") suspend fun methodByName(name: String): MealMethod?
    @Upsert suspend fun put(method: MealMethod)
    @Insert suspend fun insert(methods: List<MealMethod>)
    @Query("SELECT COUNT(*) FROM MealRecord WHERE mealMethodId = :id") suspend fun methodUses(id: String): Int
    @Query("DELETE FROM MealMethod WHERE id = :id") suspend fun deleteMethod(id: String): Int

    @Query("SELECT * FROM Category ORDER BY sortOrder, id") suspend fun categories(): List<Category>
    @Query("SELECT * FROM Category WHERE id = :id") suspend fun category(id: String): Category?
    @Query("SELECT * FROM Category WHERE scope = :scope AND ownerKey = :owner AND normalizedName = :name")
    suspend fun categoryByName(scope: Scope, owner: String, name: String): Category?
    @Query("SELECT MAX(sortOrder) FROM Category WHERE scope = :scope AND ownerKey = :owner")
    suspend fun maxCategoryOrder(scope: Scope, owner: String): Int?
    @Upsert suspend fun put(category: Category)
    @Insert suspend fun insertCategories(categories: List<Category>)
    @Query("SELECT (SELECT COUNT(*) FROM MealPreparationCategory WHERE categoryId = :id) + (SELECT COUNT(*) FROM FinancialEntry WHERE categoryId = :id)")
    suspend fun categoryUses(id: String): Int
    @Query("SELECT COUNT(*) FROM Category WHERE walletId = :id") suspend fun ownedCategories(id: String): Int
    @Query("DELETE FROM Category WHERE id = :id") suspend fun deleteCategory(id: String): Int

    @Query("SELECT * FROM MealRecord ORDER BY date DESC, CASE mealSlot WHEN 'BREAKFAST' THEN 0 WHEN 'LUNCH' THEN 1 WHEN 'DINNER' THEN 2 ELSE 3 END, id")
    suspend fun meals(): List<MealRecord>
    @Query("SELECT * FROM MealRecord WHERE id = :id") suspend fun meal(id: String): MealRecord?
    @Query("SELECT * FROM MealRecord WHERE date = :date AND mealSlot = :slot")
    suspend fun mealAt(date: String, slot: MealSlot): MealRecord?
    @Query("SELECT categoryId FROM MealPreparationCategory WHERE mealId = :id ORDER BY categoryId")
    suspend fun preparationIds(id: String): List<String>
    @Query("SELECT * FROM MealPreparationCategory ORDER BY mealId, categoryId") suspend fun preparation(): List<MealPreparationCategory>
    @Query("DELETE FROM MealPreparationCategory WHERE mealId = :id") suspend fun deletePreparation(id: String): Int
    @Insert suspend fun insertPreparation(links: List<MealPreparationCategory>)
    @Upsert suspend fun put(meal: MealRecord)
    @Query("DELETE FROM MealRecord WHERE id = :id") suspend fun deleteMeal(id: String): Int

    @Query("SELECT * FROM Wallet ORDER BY sortOrder, id") suspend fun wallets(): List<Wallet>
    @Query("SELECT id FROM Wallet WHERE defaultToIncome = 1") suspend fun incomeDefaultWalletIds(): List<String>
    @Query("SELECT * FROM Wallet WHERE id = :id") suspend fun wallet(id: String): Wallet?
    @Query("SELECT * FROM Wallet WHERE normalizedName = :name AND currencyCode = :code")
    suspend fun walletByName(name: String, code: String): Wallet?
    @Query("SELECT * FROM Wallet WHERE currencyCode = :code AND id != :except LIMIT 1")
    suspend fun peerWallet(code: String, except: String): Wallet?
    @Query("SELECT COUNT(*) FROM FinancialEntry WHERE walletId = :id OR toWalletId = :id")
    suspend fun walletUses(id: String): Int
    @Upsert suspend fun put(wallet: Wallet)
    @Query("DELETE FROM Wallet WHERE id = :id") suspend fun deleteWallet(id: String): Int

    @Query("SELECT * FROM FinancialEntry ORDER BY date DESC, time DESC, createdAt DESC, id")
    suspend fun entries(): List<FinancialEntry>
    @Query("SELECT * FROM FinancialEntry WHERE id = :id") suspend fun entry(id: String): FinancialEntry?
    @Query("SELECT * FROM FinancialEntry WHERE originalExpenseId = :id")
    suspend fun refunds(id: String): List<FinancialEntry>
    @Upsert suspend fun put(entry: FinancialEntry)
    @Query("DELETE FROM FinancialEntry WHERE id = :id") suspend fun deleteEntry(id: String): Int

    @Query("SELECT * FROM ImportReceipt ORDER BY kind, sha256") suspend fun receipts(): List<ImportReceipt>
    @Query("SELECT * FROM ImportReceipt WHERE kind = :kind AND sha256 = :sha") suspend fun receipt(kind: CsvKind, sha: String): ImportReceipt?
    @Insert suspend fun insert(receipt: ImportReceipt)

    @Query("SELECT (SELECT COUNT(*) FROM MealMethod) + (SELECT COUNT(*) FROM Category) + (SELECT COUNT(*) FROM MealRecord) + (SELECT COUNT(*) FROM MealPreparationCategory) + (SELECT COUNT(*) FROM Wallet) + (SELECT COUNT(*) FROM FinancialEntry) + (SELECT COUNT(*) FROM ImportReceipt) + (SELECT COUNT(*) FROM NoteRecord) + (SELECT COUNT(*) FROM NoteAuthor) + (SELECT COUNT(*) FROM NoteCategory)")
    suspend fun countElements(): Int

    @Query("SELECT * FROM NoteAuthor WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun noteAuthorPage(after: String): List<NoteAuthor>
    @Query("SELECT * FROM NoteCategory WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun noteCategoryPage(after: String): List<NoteCategory>
    @Query("SELECT * FROM NoteRecord WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun notePage(after: String): List<NoteRecord>
    @Insert suspend fun insertNoteAuthor(author: NoteAuthor)
    @Insert suspend fun insertNoteCategory(category: NoteCategory)
    @Insert suspend fun insertNote(note: NoteRecord)
    @Query("DELETE FROM NoteRecord") suspend fun clearNotes()
    @Query("DELETE FROM NotePreferences") suspend fun clearNotePreferences()
    @Query("DELETE FROM NoteAuthor") suspend fun clearNoteAuthors()
    @Query("DELETE FROM NoteCategory") suspend fun clearNoteCategories()
    @Query("SELECT COUNT(*) FROM NoteRecord") suspend fun noteCount(): Int
    @Query("SELECT COUNT(*) FROM NoteAuthor") suspend fun noteAuthorCount(): Int
    @Query("SELECT COUNT(*) FROM NoteCategory") suspend fun noteCategoryCount(): Int

    @Query("SELECT * FROM MealMethod WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun methodPage(after: String): List<MealMethod>
    @Insert suspend fun insertMethod(value: MealMethod)
    @Query("SELECT * FROM Category WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun categoryPage(after: String): List<Category>
    @Insert suspend fun insertCategory(value: Category)
    @Query("SELECT * FROM MealRecord WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun mealPage(after: String): List<MealRecord>
    @Insert suspend fun insertMeal(value: MealRecord)
    @Query("SELECT * FROM Wallet WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun walletPage(after: String): List<Wallet>
    @Insert suspend fun insertWallet(value: Wallet)
    @Query("SELECT * FROM FinancialEntry WHERE id > :after ORDER BY id LIMIT 32")
    suspend fun entryPage(after: String): List<FinancialEntry>
    @Insert suspend fun insertEntry(value: FinancialEntry)
    @Query("DELETE FROM FinancialEntry") suspend fun clearEntries()
    @Query("DELETE FROM MealPreparationCategory") suspend fun clearPreparation()
    @Query("DELETE FROM MealRecord") suspend fun clearMeals()
    @Query("DELETE FROM MealMethod") suspend fun clearMethods()
    @Query("DELETE FROM Category") suspend fun clearCategories()
    @Query("DELETE FROM Wallet") suspend fun clearWallets()
    @Query("DELETE FROM ImportReceipt") suspend fun clearReceipts()
    @Query("SELECT COUNT(*) FROM MealRecord") suspend fun mealCount(): Int
    @Query("SELECT COUNT(*) FROM Wallet") suspend fun walletCount(): Int
    @Query("SELECT COUNT(*) FROM FinancialEntry") suspend fun entryCount(): Int
    @Query("SELECT * FROM ImportReceipt WHERE kind = :kind AND sha256 > :after ORDER BY sha256 LIMIT 64")
    suspend fun receiptPage(kind: CsvKind, after: String): List<ImportReceipt>
    @Query("SELECT COUNT(*) FROM Category WHERE scope = :scope AND isDefault = 1")
    suspend fun defaultCount(scope: Scope): Int
    @Query("SELECT COUNT(*) FROM (SELECT currencyCode FROM Wallet GROUP BY currencyCode HAVING MIN(currencyScale) != MAX(currencyScale))")
    suspend fun inconsistentCurrency(): Int
    @Query("SELECT COUNT(*) FROM MealPreparationCategory p JOIN Category c ON p.categoryId = c.id WHERE c.scope != 'PREPARATION'")
    suspend fun invalidPreparation(): Int
    @Query("""
        SELECT COUNT(*) FROM FinancialEntry e JOIN Category c ON c.id = e.categoryId
        WHERE c.scope <> e.type OR (c.walletId IS NOT NULL AND c.walletId <> e.walletId)
    """)
    suspend fun invalidEntryCategory(): Int
    @Query("""
        SELECT COUNT(*) FROM FinancialEntry e JOIN Wallet s ON s.id = e.walletId JOIN Wallet t ON t.id = e.toWalletId
        WHERE e.type = 'TRANSFER' AND s.currencyCode = t.currencyCode AND e.amountMinor <> e.toAmountMinor
    """)
    suspend fun invalidTransfer(): Int
    @Query("""
        SELECT COUNT(*) FROM FinancialEntry r JOIN FinancialEntry e ON e.id = r.originalExpenseId
        JOIN Wallet source ON source.id = e.walletId JOIN Wallet target ON target.id = r.walletId
        WHERE r.type = 'REFUND' AND (e.type <> 'EXPENSE' OR source.currencyCode <> target.currencyCode)
    """)
    suspend fun invalidRefund(): Int
    @Query("""
        SELECT e.id AS expenseId, e.amountMinor AS originalAmount, r.id AS refundId, r.amountMinor AS refundAmount
        FROM FinancialEntry r JOIN FinancialEntry e ON e.id = r.originalExpenseId
        WHERE r.originalExpenseId > :expense OR (r.originalExpenseId = :expense AND r.id > :lastRefund)
        ORDER BY r.originalExpenseId, r.id LIMIT 128
    """)
    suspend fun refundPage(expense: String, lastRefund: String): List<RefundAmounts>
}

data class RefundAmounts(val expenseId: String, val originalAmount: Long, val refundId: String, val refundAmount: Long)
