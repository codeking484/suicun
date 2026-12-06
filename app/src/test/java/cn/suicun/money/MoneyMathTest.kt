package cn.suicun.money

import cn.suicun.money.data.*
import cn.suicun.money.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MoneyMathTest {
    @Test fun decimalArithmeticNeverLosesCents() { assertEquals(30L, MoneyMath.cents("0.1+0.2")); assertEquals(4200L, MoneyMath.cents("18+12×2")); assertEquals(1500L, MoneyMath.cents("(10+20)÷2")) }
    @Test fun roundsOnlyAtFinalMonetaryBoundary() { assertEquals(101L, MoneyMath.cents("1.005")); assertEquals(33L, MoneyMath.cents("1/3")); assertEquals(100L, MoneyMath.cents("1/3*3")) }
    @Test fun validatesAmountsAndSupportsDebt() { assertEquals(-12345L, MoneyMath.cents("-123.45", true)); assertEquals(0L, MoneyMath.cents("0", true)); listOf("", "0", "-5", "1/0", "1..2", "3+", "(4+5", "1000000000").forEach { input -> assertTrue(input, runCatching { MoneyMath.cents(input) }.isFailure) } }
    @Test fun transfersConserveAssetsAndNeverBecomeExpenses() {
        val today = LocalDate.now().toEpochDay(); val d = LedgerData(accounts = listOf(Account("a", "现金", openingCents = 100_000), Account("b", "银行", openingCents = -20_000)), entries = listOf(Entry("t", EntryType.TRANSFER, 25_000, "a", "b", date = today), Entry("i", EntryType.INCOME, 50_000, "a", categoryId = "income_0", date = today), Entry("e", EntryType.EXPENSE, 1000, "b", categoryId = "expense_0", date = today)))
        assertEquals(125_000L, d.balance("a")); assertEquals(4_000L, d.balance("b")); assertEquals(129_000L, d.netAssets); assertEquals(1000L, d.total(YearMonth.now(), EntryType.EXPENSE)); assertEquals(50_000L, d.total(YearMonth.now(), EntryType.INCOME))
    }
    @Test fun monthEndScheduleRetainsRequestedDay() {
        val feb = LedgerRepository.nextOccurrence(LocalDate.of(2026, 1, 31), 31); assertEquals(LocalDate.of(2026, 2, 28), feb); assertEquals(LocalDate.of(2026, 3, 31), LedgerRepository.nextOccurrence(feb, 31)); assertEquals(LocalDate.of(2028, 2, 29), LedgerRepository.nextOccurrence(LocalDate.of(2028, 1, 31), 31))
    }
    @Test fun categoryValidationRejectsMismatchedTypesAndSelfTransfers() {
        val accounts = listOf(Account("a", "现金")); val categories = LedgerRepository.defaultCategories()
        assertTrue(runCatching { LedgerRepository.validateEntry(Entry(type = EntryType.TRANSFER, amountCents = 100, accountId = "a", toAccountId = "a"), accounts, categories) }.isFailure)
        assertTrue(runCatching { LedgerRepository.validateEntry(Entry(type = EntryType.EXPENSE, amountCents = 100, accountId = "a", categoryId = "income_0"), accounts, categories) }.isFailure)
    }
}
