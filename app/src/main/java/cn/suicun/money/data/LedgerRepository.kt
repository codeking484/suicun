package cn.suicun.money.data

import androidx.room.withTransaction
import cn.suicun.money.domain.MAX_CENTS
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.YearMonth

class LedgerRepository(val database: LedgerDatabase) {
    val dao = database.dao()
    private val initialized = MutableStateFlow(false)
    val data: Flow<LedgerData> = combine(dao.accounts(), dao.categories(), dao.entries(), dao.goals(), dao.goalEvents()) { a, c, e, g, ge -> LedgerData(a, c, e, g, ge) }
        .combine(dao.budgets()) { d, b -> d.copy(budgets = b) }
        .combine(dao.rules()) { d, r -> d.copy(rules = r) }
        .combine(initialized) { d, ready -> d.copy(ready = ready) }

    suspend fun initialize() {
        database.withTransaction {
            if (dao.allAccounts().isEmpty()) {
                dao.putAccount(Account(id = "cash", name = "现金", kind = "CASH"))
                dao.putAccount(Account(id = "bank", name = "银行卡"))
                dao.putAccount(Account(id = "wechat", name = "微信钱包", kind = "WALLET"))
                dao.putAccount(Account(id = "alipay", name = "支付宝", kind = "WALLET"))
            }
            if (dao.allCategories().isEmpty()) defaultCategories().forEach { dao.putCategory(it) }
        }
        initialized.value = true
    }
    suspend fun snapshot(): LedgerData = database.withTransaction {
        LedgerData(dao.allAccounts(), dao.allCategories(), dao.allEntries(), dao.allGoals(), dao.allGoalEvents(), dao.allBudgets(), dao.allRules(), true)
    }
    suspend fun saveEntry(entry: Entry) = database.withTransaction {
        validateEntry(entry, dao.allAccounts(), dao.allCategories())
        require(entry.date <= LocalDate.now().toEpochDay()) { "未来账单请使用定期记账" }
        dao.putEntry(entry)
    }
    suspend fun saveAccount(account: Account) = database.withTransaction {
        require(account.name.isNotBlank() && account.name.length <= 20) { "账户名称需为 1–20 个字" }
        require(account.openingCents in -MAX_CENTS..MAX_CENTS) { "余额超出范围" }
        val accounts = dao.allAccounts()
        require(accounts.none { it.id != account.id && it.name == account.name }) { "已经有同名账户了" }
        if (account.archived) {
            require(accounts.any { it.id != account.id && !it.archived }) { "至少保留一个使用中的账户" }
            require(dao.allRules().none { it.enabled && it.accountId == account.id }) { "请先停用这个账户的定期记账" }
        }
        dao.putAccount(account)
    }
    suspend fun saveCategory(category: Category) = database.withTransaction {
        require(category.name.isNotBlank() && category.name.length <= 12) { "分类名称需为 1–12 个字" }
        val categories = dao.allCategories()
        require(categories.none { it.id != category.id && it.name == category.name && it.type == category.type }) { "已经有同名分类了" }
        if (category.archived) {
            require(categories.any { it.id != category.id && !it.archived && it.type == category.type }) { "每种收支至少保留一个分类" }
            require(dao.allRules().none { it.enabled && it.categoryId == category.id }) { "请先停用这个分类的定期记账" }
        }
        dao.putCategory(category)
    }
    suspend fun saveGoal(goal: Goal) {
        require(goal.name.isNotBlank() && goal.name.length <= 24) { "目标名称需为 1–24 个字" }
        require(goal.targetCents in 1..MAX_CENTS) { "目标金额需要大于 0" }
        dao.putGoal(goal)
    }
    suspend fun addGoalEvent(event: GoalEvent) = database.withTransaction {
        require(event.amountCents != 0L && event.amountCents in -MAX_CENTS..MAX_CENTS) { "请输入有效金额" }
        val saved = dao.allGoalEvents().filter { it.goalId == event.goalId && it.id != event.id }.sumOf { it.amountCents }
        require(saved + event.amountCents >= 0) { "取出金额不能超过已存金额" }
        require(event.date <= LocalDate.now().toEpochDay() && event.note.length <= 500) { "请检查日期与备注" }
        dao.putGoalEvent(event)
    }
    suspend fun deleteGoalEvent(event: GoalEvent) = database.withTransaction {
        val remaining = dao.allGoalEvents().filter { it.goalId == event.goalId && it.id != event.id }.sumOf { it.amountCents }
        require(remaining >= 0) { "删除后已存余额会小于 0，请先调整其他存取记录" }
        dao.deleteGoalEvent(event)
    }
    suspend fun saveBudget(month: YearMonth, categoryId: String, amount: Long) {
        require(amount in 0..MAX_CENTS) { "预算金额超出范围" }
        val id = "$month|$categoryId"
        if (amount == 0L) dao.deleteBudget(id) else dao.putBudget(Budget(id, month.toString(), categoryId, amount))
    }
    suspend fun copyBudgets(month: YearMonth) = database.withTransaction {
        val previous = month.minusMonths(1).toString()
        val values = dao.allBudgets().filter { it.month == previous }
        require(values.isNotEmpty()) { "上个月还没有设置预算" }
        values.forEach { dao.putBudget(it.copy(id = "$month|${it.categoryId}", month = month.toString())) }
    }
    suspend fun saveRule(rule: RecurringRule) = database.withTransaction {
        require(rule.title.isNotBlank() && rule.title.length <= 40) { "请填写 1–40 字的账单名称" }
        require(rule.type in listOf(EntryType.INCOME, EntryType.EXPENSE) && rule.dayOfMonth in 1..31) { "定期账单设置无效" }
        require(rule.nextDate >= LocalDate.now().toEpochDay()) { "首次执行日期不能早于今天" }
        validateEntry(Entry(type = rule.type, amountCents = rule.amountCents, accountId = rule.accountId, categoryId = rule.categoryId), dao.allAccounts(), dao.allCategories())
        dao.putRule(rule)
    }
    suspend fun processRecurring(today: LocalDate = LocalDate.now()): Int = database.withTransaction {
        var added = 0
        dao.allRules().filter { it.enabled }.forEach { rule ->
            var next = LocalDate.ofEpochDay(rule.nextDate)
            var iterations = 0
            while (!next.isAfter(today) && iterations < 1200) {
                val entry = Entry(id = "recurring_${rule.id}_${next.toEpochDay()}", type = rule.type, amountCents = rule.amountCents, accountId = rule.accountId, categoryId = rule.categoryId, date = next.toEpochDay(), note = rule.title)
                dao.putEntry(entry)
                added++; iterations++
                next = nextOccurrence(next, rule.dayOfMonth)
            }
            dao.putRule(rule.copy(nextDate = next.toEpochDay()))
        }
        added
    }
    suspend fun toggleRule(rule: RecurringRule, today: LocalDate = LocalDate.now()) = database.withTransaction {
        if (!rule.enabled) {
            require(dao.allAccounts().any { it.id == rule.accountId && !it.archived } && dao.allCategories().any { it.id == rule.categoryId && !it.archived }) { "请先恢复这项账单的账户和分类，或编辑为使用中的账户与分类" }
        }
        val next = if (!rule.enabled && rule.nextDate < today.toEpochDay()) {
            val candidate = YearMonth.from(today).atDay(rule.dayOfMonth.coerceAtMost(today.lengthOfMonth()))
            if (candidate < today) nextOccurrence(candidate, rule.dayOfMonth) else candidate
        } else LocalDate.ofEpochDay(rule.nextDate)
        dao.putRule(rule.copy(enabled = !rule.enabled, nextDate = next.toEpochDay()))
    }
    suspend fun restore(data: LedgerData) {
        BackupCodec.validate(data)
        database.withTransaction {
            dao.clearAutoRecords(); dao.clearAutoSources()
            dao.clearRules(); dao.clearGoalEvents(); dao.clearEntries(); dao.clearBudgets(); dao.clearGoals(); dao.clearCategories(); dao.clearAccounts()
            data.accounts.forEach { dao.putAccount(it) }; data.categories.forEach { dao.putCategory(it) }
            data.entries.forEach { dao.putEntry(it) }; data.goals.forEach { dao.putGoal(it) }
            data.goalEvents.forEach { dao.putGoalEvent(it) }; data.budgets.forEach { dao.putBudget(it) }; data.rules.forEach { dao.putRule(it) }
        }
    }
    companion object {
        fun nextOccurrence(current: LocalDate, desiredDay: Int): LocalDate {
            val next = YearMonth.from(current).plusMonths(1)
            return next.atDay(desiredDay.coerceAtMost(next.lengthOfMonth()))
        }
        fun validateEntry(entry: Entry, accounts: List<Account>, categories: List<Category>) {
            require(entry.amountCents in 1..MAX_CENTS) { "请输入大于 0 的有效金额" }
            require(entry.type in listOf(EntryType.INCOME, EntryType.EXPENSE, EntryType.TRANSFER)) { "收支类型无效" }
            require(accounts.any { it.id == entry.accountId }) { "请选择账户" }
            require(entry.note.length <= 500) { "备注最多 500 个字" }
            if (entry.type == EntryType.TRANSFER) {
                require(entry.toAccountId != entry.accountId && accounts.any { it.id == entry.toAccountId }) { "请选择不同的转入账户" }
                require(entry.categoryId == null) { "转账不需要消费分类" }
            } else {
                require(entry.toAccountId == null) { "收支记录不能有转入账户" }
                require(categories.any { it.id == entry.categoryId && it.type == entry.type }) { "请选择对应的收支分类" }
            }
        }
        fun defaultCategories(): List<Category> {
            val expense = listOf("餐饮" to "food", "购物" to "shopping", "交通" to "transport", "居住" to "home", "娱乐" to "play", "日用" to "daily", "医疗" to "health", "学习" to "study", "人情" to "gift", "宠物" to "pet", "旅行" to "travel", "其他" to "other")
            val income = listOf("工资" to "work", "奖金" to "gift", "兼职" to "work", "理财" to "growth", "红包" to "gift", "其他收入" to "other")
            return expense.mapIndexed { i, (n, icon) -> Category("expense_$i", n, EntryType.EXPENSE, icon, i % 6) } + income.mapIndexed { i, (n, icon) -> Category("income_$i", n, EntryType.INCOME, icon, i % 6) }
        }
    }
}
