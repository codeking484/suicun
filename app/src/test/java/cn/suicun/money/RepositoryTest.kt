package cn.suicun.money

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.suicun.money.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryTest {
    private lateinit var db: LedgerDatabase
    private lateinit var repo: LedgerRepository
    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LedgerDatabase::class.java).allowMainThreadQueries().build(); repo = LedgerRepository(db); runBlocking { repo.initialize() } }
    @After fun cleanup() { db.close() }
    @Test fun editingAndDeletingTransactionsRecomputesBalances() = runBlocking {
        repo.saveAccount(Account("cash", "现金", "CASH", 10000)); val entry = Entry("e", EntryType.EXPENSE, 1200, "cash", categoryId = "expense_0"); repo.saveEntry(entry); assertEquals(8800L, repo.snapshot().balance("cash")); repo.saveEntry(entry.copy(amountCents = 2500)); assertEquals(7500L, repo.snapshot().balance("cash")); repo.dao.deleteEntry(entry); assertEquals(10000L, repo.snapshot().balance("cash"))
    }
    @Test fun goalWithdrawalsAndEditsCannotCreateNegativeBalances() = runBlocking {
        val goal = Goal("goal", "旅行", 100000); repo.saveGoal(goal); val deposit = GoalEvent("in", goal.id, 5000); repo.addGoalEvent(deposit); repo.addGoalEvent(GoalEvent("out", goal.id, -2000)); assertEquals(3000L, repo.snapshot().saved(goal.id))
        assertTrue(runCatching { repo.addGoalEvent(GoalEvent(goalId = goal.id, amountCents = -4000)) }.isFailure); assertTrue(runCatching { repo.addGoalEvent(deposit.copy(amountCents = 1000)) }.isFailure); assertTrue(runCatching { repo.deleteGoalEvent(deposit) }.isFailure); assertEquals(3000L, repo.snapshot().saved(goal.id))
    }
    @Test fun repeatedRecurringProcessingIsIdempotent() = runBlocking {
        val start = LocalDate.of(2026, 1, 31); val rule = RecurringRule("rent", "房租", EntryType.EXPENSE, 200000, "bank", "expense_3", 31, start.toEpochDay())
        repo.dao.putRule(rule); assertEquals(3, repo.processRecurring(LocalDate.of(2026, 3, 31))); assertEquals(0, repo.processRecurring(LocalDate.of(2026, 3, 31))); val data = repo.snapshot(); assertEquals(3, data.entries.size); assertEquals(listOf(31, 28, 31), data.entries.sortedBy { it.date }.map { LocalDate.ofEpochDay(it.date).dayOfMonth }); assertEquals(LocalDate.of(2026, 4, 30).toEpochDay(), data.rules.single().nextDate)
    }
    @Test fun pausedRecurringDoesNotCreateEntries() = runBlocking {
        repo.dao.putRule(RecurringRule("p", "订阅", EntryType.EXPENSE, 1000, "cash", "expense_4", 1, LocalDate.of(2026, 1, 1).toEpochDay(), false)); assertEquals(0, repo.processRecurring()); assertTrue(repo.snapshot().entries.isEmpty())
    }
    @Test fun budgetCopyAndCancelAreScopedToMonthAndCategory() = runBlocking {
        val month = YearMonth.now(); repo.saveBudget(month.minusMonths(1), "*", 300000); repo.saveBudget(month.minusMonths(1), "expense_0", 50000); repo.copyBudgets(month); assertEquals(300000L, repo.snapshot().budget(month)); repo.saveBudget(month, "expense_0", 0); assertEquals(0L, repo.snapshot().budget(month, "expense_0")); assertEquals(50000L, repo.snapshot().budget(month.minusMonths(1), "expense_0"))
    }
    @Test fun validRestoreReplacesAllTablesAndInvalidRestoreChangesNothing() = runBlocking {
        val sample = TestLedger.sample(); repo.restore(sample); assertEquals(sample.entries.size, repo.snapshot().entries.size); val before = repo.snapshot(); val bad = sample.copy(entries = sample.entries + Entry(type = EntryType.INCOME, amountCents = 100, accountId = "missing", categoryId = "income_0")); assertTrue(runCatching { repo.restore(bad) }.isFailure); assertEquals(before.entries, repo.snapshot().entries); assertEquals(before.netAssets, repo.snapshot().netAssets)
    }
    @Test fun cannotArchiveTheLastActiveAccount() = runBlocking { val accounts = repo.snapshot().accounts; accounts.drop(1).forEach { repo.saveAccount(it.copy(archived = true)) }; assertTrue(runCatching { repo.saveAccount(accounts.first().copy(archived = true)) }.isFailure) }
    @Test fun resumingRuleSkipsPausedMonths() = runBlocking {
        val today = LocalDate.of(2026, 12, 6)
        val rule = RecurringRule("paused", "订阅", EntryType.EXPENSE, 2000, "cash", "expense_4", 1, LocalDate.of(2026, 1, 1).toEpochDay(), false)
        repo.dao.putRule(rule); repo.toggleRule(rule, today)
        assertEquals(LocalDate.of(2027, 1, 1).toEpochDay(), repo.snapshot().rules.single().nextDate)
        assertEquals(0, repo.processRecurring(today))
    }
    @Test fun cannotResumeRuleWithArchivedAccount() = runBlocking {
        val rule = RecurringRule("paused", "订阅", EntryType.EXPENSE, 2000, "cash", "expense_4", 1, LocalDate.now().toEpochDay(), false)
        repo.dao.putRule(rule); repo.saveAccount(repo.snapshot().accounts.first { it.id == "cash" }.copy(archived = true))
        assertTrue(runCatching { repo.toggleRule(rule) }.isFailure)
        assertFalse(repo.snapshot().rules.single().enabled)
    }
}
