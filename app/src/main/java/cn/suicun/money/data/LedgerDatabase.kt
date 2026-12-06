package cn.suicun.money.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import cn.suicun.money.automation.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM auto_sources ORDER BY label") fun autoSources(): Flow<List<AutoSource>>
    @Query("SELECT * FROM auto_sources WHERE packageName = :packageName") suspend fun autoSource(packageName: String): AutoSource?
    @Upsert suspend fun putAutoSource(value: AutoSource)
    @Delete suspend fun deleteAutoSource(value: AutoSource)
    @Query("SELECT * FROM auto_records ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, receivedAt DESC LIMIT 200") fun autoRecords(): Flow<List<AutoRecord>>
    @Query("SELECT COUNT(*) FROM auto_records WHERE status = 'PENDING'") fun pendingNoticeCount(): Flow<Int>
    @Query("SELECT * FROM auto_records WHERE id = :id") suspend fun autoRecord(id: String): AutoRecord?
    @Query("SELECT * FROM auto_records WHERE eventKey = :eventKey LIMIT 1") suspend fun autoEvent(eventKey: String): AutoRecord?
    @Query("SELECT * FROM auto_records WHERE receivedAt >= :since") suspend fun recentAutoRecords(since: Long): List<AutoRecord>
    @Query("SELECT * FROM entries WHERE createdAt BETWEEN :since AND :until AND amountCents = :amount AND type = :type LIMIT 1") suspend fun similarEntry(amount: Long, type: String, since: Long, until: Long): Entry?
    @Query("SELECT * FROM entries WHERE id = :id") suspend fun entry(id: String): Entry?
    @Upsert suspend fun putAutoRecord(value: AutoRecord)
    @Query("DELETE FROM auto_records") suspend fun clearAutoRecords()
    @Query("DELETE FROM auto_sources") suspend fun clearAutoSources()
    @Query("SELECT * FROM accounts ORDER BY archived, rowid") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM categories ORDER BY archived, rowid") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM entries ORDER BY date DESC, createdAt DESC") fun entries(): Flow<List<Entry>>
    @Query("SELECT * FROM goals ORDER BY rowid") fun goals(): Flow<List<Goal>>
    @Query("SELECT * FROM goal_events ORDER BY date DESC, createdAt DESC") fun goalEvents(): Flow<List<GoalEvent>>
    @Query("SELECT * FROM budgets") fun budgets(): Flow<List<Budget>>
    @Query("SELECT * FROM recurring_rules ORDER BY nextDate") fun rules(): Flow<List<RecurringRule>>
    @Query("SELECT * FROM accounts") suspend fun allAccounts(): List<Account>
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM entries ORDER BY date DESC, createdAt DESC") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<Goal>
    @Query("SELECT * FROM goal_events") suspend fun allGoalEvents(): List<GoalEvent>
    @Query("SELECT * FROM budgets") suspend fun allBudgets(): List<Budget>
    @Query("SELECT * FROM recurring_rules") suspend fun allRules(): List<RecurringRule>
    @Upsert suspend fun putAccount(value: Account)
    @Upsert suspend fun putCategory(value: Category)
    @Upsert suspend fun putEntry(value: Entry)
    @Upsert suspend fun putGoal(value: Goal)
    @Upsert suspend fun putGoalEvent(value: GoalEvent)
    @Upsert suspend fun putBudget(value: Budget)
    @Upsert suspend fun putRule(value: RecurringRule)
    @Delete suspend fun deleteEntry(value: Entry)
    @Delete suspend fun deleteGoal(value: Goal)
    @Delete suspend fun deleteGoalEvent(value: GoalEvent)
    @Delete suspend fun deleteRule(value: RecurringRule)
    @Query("DELETE FROM budgets WHERE id = :id") suspend fun deleteBudget(id: String)
    @Query("DELETE FROM recurring_rules") suspend fun clearRules()
    @Query("DELETE FROM goal_events") suspend fun clearGoalEvents()
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
}

@Database(entities = [Account::class, Category::class, Entry::class, Goal::class, GoalEvent::class, Budget::class, RecurringRule::class, AutoSource::class, AutoRecord::class], version = 2, exportSchema = true)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS auto_sources (packageName TEXT NOT NULL PRIMARY KEY, label TEXT NOT NULL, accountId TEXT NOT NULL, expenseCategoryId TEXT NOT NULL, incomeCategoryId TEXT NOT NULL, exactTitle TEXT NOT NULL, autoPost INTEGER NOT NULL, enabled INTEGER NOT NULL, enabledAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS auto_records (id TEXT NOT NULL PRIMARY KEY, eventKey TEXT NOT NULL, sourcePackage TEXT NOT NULL, sourceLabel TEXT NOT NULL, amountCents INTEGER, type TEXT, accountId TEXT NOT NULL, categoryId TEXT NOT NULL, postedAt INTEGER NOT NULL, receivedAt INTEGER NOT NULL, reason TEXT NOT NULL, status TEXT NOT NULL, entryId TEXT)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_auto_records_eventKey ON auto_records(eventKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_auto_records_receivedAt ON auto_records(receivedAt)")
            }
        }
    }
}
