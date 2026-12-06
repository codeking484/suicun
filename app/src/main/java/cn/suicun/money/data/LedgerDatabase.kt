package cn.suicun.money.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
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

@Database(entities = [Account::class, Category::class, Entry::class, Goal::class, GoalEvent::class, Budget::class, RecurringRule::class], version = 1, exportSchema = true)
abstract class LedgerDatabase : RoomDatabase() { abstract fun dao(): LedgerDao }
