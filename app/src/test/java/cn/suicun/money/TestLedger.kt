package cn.suicun.money

import cn.suicun.money.data.*
import java.time.LocalDate
import java.time.YearMonth

object TestLedger {
    fun sample(): LedgerData {
        val today = LocalDate.now(); val month = YearMonth.now()
        val accounts = listOf(Account("cash", "现金", "CASH", 68_000), Account("bank", "招商银行卡", openingCents = 2_000_000), Account("wechat", "微信钱包", "WALLET", 128_000), Account("alipay", "支付宝", "WALLET", 80_000))
        val entries = mutableListOf(Entry("salary", EntryType.INCOME, 1_280_000, "bank", categoryId = "income_0", date = month.atDay(1).toEpochDay(), note = "本月工资"))
        val expenses = listOf(Triple("expense_0", 2850L, "和朋友吃了顿好饭"), Triple("expense_2", 600L, "通勤地铁"), Triple("expense_1", 12900L, "一本书和一束花"), Triple("expense_5", 3890L, "补充日常用品"), Triple("expense_3", 180000L, "本月房租"), Triple("expense_4", 4500L, "周末电影"))
        expenses.forEachIndexed { i, (cat, cents, note) -> entries += Entry("expense_demo_$i", EntryType.EXPENSE, cents, if (i == 4) "bank" else "wechat", categoryId = cat, date = today.minusDays((i % today.dayOfMonth).toLong()).toEpochDay(), note = note, createdAt = 100L - i) }
        for (m in 1L..5L) { val date = month.minusMonths(m).atDay(1).toEpochDay(); entries += Entry("history_income_$m", EntryType.INCOME, 1_100_000 + m * 15000, "bank", categoryId = "income_0", date = date); entries += Entry("history_expense_$m", EntryType.EXPENSE, 450_000 + m * 18000, "bank", categoryId = "expense_3", date = date) }
        val goals = listOf(Goal("travel", "去看一次山和海", 1_000_000, today.plusDays(120).toEpochDay(), 0, "不赶路，去感受路。"), Goal("emergency", "给自己一份底气", 3_000_000, null, 2, "攒下六个月的生活费"))
        val events = listOf(GoalEvent("s1", "travel", 320_000, today.minusDays(2).toEpochDay(), "这个月的心愿基金"), GoalEvent("s2", "emergency", 1_200_000, today.minusDays(1).toEpochDay(), "稳稳地积累"))
        return LedgerData(accounts, LedgerRepository.defaultCategories(), entries.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.createdAt }), goals, events, listOf(Budget("$month|*", month.toString(), amountCents = 450_000), Budget("$month|expense_0", month.toString(), "expense_0", 100_000)), emptyList(), true)
    }
}
