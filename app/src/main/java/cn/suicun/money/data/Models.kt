package cn.suicun.money.data

import androidx.room.*
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
object EntryType { const val EXPENSE = "EXPENSE"; const val INCOME = "INCOME"; const val TRANSFER = "TRANSFER" }

@Entity(tableName = "accounts")
data class Account(@PrimaryKey val id: String = newId(), val name: String, val kind: String = "BANK", val openingCents: Long = 0, val archived: Boolean = false)

@Entity(tableName = "categories")
data class Category(@PrimaryKey val id: String = newId(), val name: String, val type: String, val icon: String = "other", val colorIndex: Int = 0, val archived: Boolean = false)

@Entity(tableName = "entries", foreignKeys = [
    ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["toAccountId"]),
    ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"])
], indices = [Index("accountId"), Index("toAccountId"), Index("categoryId"), Index("date")])
data class Entry(@PrimaryKey val id: String = newId(), val type: String, val amountCents: Long, val accountId: String, val toAccountId: String? = null, val categoryId: String? = null, val date: Long = LocalDate.now().toEpochDay(), val note: String = "", val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "goals")
data class Goal(@PrimaryKey val id: String = newId(), val name: String, val targetCents: Long, val deadline: Long? = null, val colorIndex: Int = 0, val note: String = "")

@Entity(tableName = "goal_events", foreignKeys = [ForeignKey(entity = Goal::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)], indices = [Index("goalId")])
data class GoalEvent(@PrimaryKey val id: String = newId(), val goalId: String, val amountCents: Long, val date: Long = LocalDate.now().toEpochDay(), val note: String = "", val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "budgets")
data class Budget(@PrimaryKey val id: String, val month: String, val categoryId: String = "*", val amountCents: Long)

@Entity(tableName = "recurring_rules", foreignKeys = [
    ForeignKey(entity = Account::class, parentColumns = ["id"], childColumns = ["accountId"]),
    ForeignKey(entity = Category::class, parentColumns = ["id"], childColumns = ["categoryId"])
], indices = [Index("accountId"), Index("categoryId")])
data class RecurringRule(@PrimaryKey val id: String = newId(), val title: String, val type: String, val amountCents: Long, val accountId: String, val categoryId: String, val dayOfMonth: Int, val nextDate: Long, val enabled: Boolean = true)

data class LedgerData(
    val accounts: List<Account> = emptyList(), val categories: List<Category> = emptyList(),
    val entries: List<Entry> = emptyList(), val goals: List<Goal> = emptyList(),
    val goalEvents: List<GoalEvent> = emptyList(), val budgets: List<Budget> = emptyList(),
    val rules: List<RecurringRule> = emptyList(), val ready: Boolean = false
) {
    fun balance(id: String): Long = (accounts.find { it.id == id }?.openingCents ?: 0) + entries.sumOf { e ->
        when { e.type == EntryType.INCOME && e.accountId == id -> e.amountCents
            e.type == EntryType.EXPENSE && e.accountId == id -> -e.amountCents
            e.type == EntryType.TRANSFER && e.accountId == id -> -e.amountCents
            e.type == EntryType.TRANSFER && e.toAccountId == id -> e.amountCents
            else -> 0L }
    }
    val netAssets: Long get() = accounts.sumOf { balance(it.id) }
    fun monthEntries(month: YearMonth) = entries.filter { YearMonth.from(LocalDate.ofEpochDay(it.date)) == month }
    fun total(month: YearMonth, type: String) = monthEntries(month).filter { it.type == type }.sumOf { it.amountCents }
    fun saved(goalId: String) = goalEvents.filter { it.goalId == goalId }.sumOf { it.amountCents }
    fun category(id: String?) = categories.find { it.id == id }
    fun accountName(id: String?) = accounts.find { it.id == id }?.name ?: "未知账户"
    fun budget(month: YearMonth, categoryId: String = "*") = budgets.find { it.month == month.toString() && it.categoryId == categoryId }?.amountCents ?: 0L
}
