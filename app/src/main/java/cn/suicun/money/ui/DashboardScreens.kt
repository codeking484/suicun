package cn.suicun.money.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import cn.suicun.money.data.*
import cn.suicun.money.domain.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val ScreenPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)

@Composable
fun HomeScreen(d: LedgerData, hidden: Boolean, month: YearMonth, onMonth: (YearMonth) -> Unit, onRoute: (String) -> Unit, onEdit: (Entry) -> Unit, onAdd: () -> Unit) {
    val income = d.total(month, EntryType.INCOME); val expense = d.total(month, EntryType.EXPENSE)
    val budget = d.budget(month)
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Muted("好好记账，慢慢存钱")
                MonthPicker(month, onMonth)
            }
            Surface(color = Forest, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("本月结余", color = Color(0xFFD8E6D7), style = MaterialTheme.typography.bodyMedium)
                        Surface(color = Color.White.copy(alpha = .12f), shape = CircleShape) { Text("每一笔，都算数", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Leaf, style = MaterialTheme.typography.labelSmall) }
                    }
                    Amount(income - expense, hidden, large = true, color = Color.White)
                    HorizontalDivider(color = Color.White.copy(alpha = .15f))
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("收入", color = Color(0xFFC5D8C6), style = MaterialTheme.typography.bodySmall); Amount(income, hidden, color = Color.White) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("支出", color = Color(0xFFC5D8C6), style = MaterialTheme.typography.bodySmall); Amount(expense, hidden, color = Color.White) }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(Triple("账户", Icons.Outlined.AccountBalanceWallet, "accounts"), Triple("预算", Icons.Outlined.DonutLarge, "budgets"), Triple("定期记账", Icons.Outlined.EventRepeat, "recurring"), Triple("备份", Icons.Outlined.FolderCopy, "backup")).forEach { (label, icon, route) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onRoute(route) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { IconTile(icon); Text(label, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        item {
            AppCard(modifier = Modifier.clickable { onRoute("accounts") }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Muted("账户净资产 · 含负债"); Amount(d.netAssets, hidden) }
                    Muted("${d.accounts.count { !it.archived }} 个账户"); Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            AppCard {
                SectionHeading("本月预算", if (budget > 0) "管理" else "设置预算") { onRoute("budgets") }
                if (budget > 0) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column { Muted(if (budget >= expense) "还可以花" else "已超出预算"); Amount(abs(budget - expense), hidden, color = if (expense > budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
                        Text("${(expense * 100 / budget)}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(progress = { (expense.toFloat() / budget).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), color = if (expense > budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                    Muted("已花 ¥ ${money(expense, hidden)} / 预算 ¥ ${money(budget, hidden)}")
                } else Muted("给支出一个范围，让生活更有余地。")
            }
        }
        if (d.goals.isNotEmpty()) item {
            val goal = d.goals.firstOrNull { d.saved(it.id) < it.targetCents } ?: d.goals.first()
            SectionHeading("正在靠近的心愿", "全部目标") { onRoute("savings") }
            GoalCard(goal, d, hidden) { onRoute("goal:${goal.id}") }
        }
        item { SectionHeading("最近记录", "全部明细") { onRoute("records") } }
        val recent = d.monthEntries(month).take(5)
        if (recent.isEmpty()) item { AppCard { EmptyState("从第一笔开始", "记录今天的小开销，也是认真生活的一部分。", button = "记下第一笔", onClick = onAdd) } }
        else item { AppCard { recent.forEachIndexed { i, entry -> if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant); EntryRow(entry, d, hidden) { onEdit(entry) } } } }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Lock, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(5.dp)); Muted("只在你的手机里，安心记录") } }
    }
}

@Composable
fun RecordsScreen(d: LedgerData, hidden: Boolean, month: YearMonth, onMonth: (YearMonth) -> Unit, onEdit: (Entry) -> Unit, onAdd: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }; var type by rememberSaveable { mutableStateOf("ALL") }
    var account by rememberSaveable { mutableStateOf("ALL") }; var allDates by rememberSaveable { mutableStateOf(false) }
    val filtered = remember(d.entries, d.accounts, d.categories, month, query, type, account, allDates) {
        d.entries.filter { e -> (allDates || YearMonth.from(LocalDate.ofEpochDay(e.date)) == month) && (type == "ALL" || e.type == type) && (account == "ALL" || e.accountId == account || e.toAccountId == account) && (query.isBlank() || listOf(e.note, d.category(e.categoryId)?.name.orEmpty(), d.accountName(e.accountId), e.toAccountId?.let { d.accountName(it) }.orEmpty(), plainMoney(e.amountCents)).any { it.contains(query.trim(), ignoreCase = true) }) }.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.createdAt })
    }
    val grouped = remember(filtered) { filtered.groupBy { it.date } }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), placeholder = { Text("搜索备注、分类、账户或金额") }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, trailingIcon = { if (query.isNotBlank()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, "清除搜索") } }, singleLine = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { MonthPicker(month, onMonth); FilterChip(allDates, { allDates = !allDates }, label = { Text("全部日期") }) }
            ChoiceChips(listOf("ALL" to "全部", EntryType.EXPENSE to "支出", EntryType.INCOME to "收入", EntryType.TRANSFER to "转账"), type) { type = it }
            SelectField("筛选账户", account, listOf("ALL" to "全部账户") + d.accounts.map { it.id to (it.name + if (it.archived) "（已归档）" else "") }) { account = it }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Muted("共 ${filtered.size} 笔"); Muted("收入 ${money(filtered.filter { it.type == EntryType.INCOME }.sumOf { it.amountCents }, hidden)}   支出 ${money(filtered.filter { it.type == EntryType.EXPENSE }.sumOf { it.amountCents }, hidden)}") }
        }
        if (filtered.isEmpty()) item { EmptyState("这里还没有记录", if (query.isNotBlank() || type != "ALL" || account != "ALL") "试试其他关键词或筛选条件。" else "记下每一笔，收支自然清楚。", button = "记一笔", onClick = onAdd) }
        grouped.forEach { (date, entries) ->
            item(key = "day_$date") {
                val day = LocalDate.ofEpochDay(date)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(day.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)), style = MaterialTheme.typography.titleSmall)
                    Muted("支出 ${money(entries.filter { it.type == EntryType.EXPENSE }.sumOf { it.amountCents }, hidden)}")
                }
            }
            items(entries, key = { it.id }) { entry -> Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) { Box(Modifier.padding(horizontal = 14.dp)) { EntryRow(entry, d, hidden) { onEdit(entry) } } } }
        }
    }
}

@Composable
fun GoalCard(goal: Goal, d: LedgerData, hidden: Boolean, onClick: () -> Unit) {
    val saved = d.saved(goal.id); val color = Palette[goal.colorIndex.coerceIn(0, 5)]
    AppCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(if (saved >= goal.targetCents) Icons.Outlined.TaskAlt else Icons.Outlined.Savings, color)
            Column(Modifier.weight(1f)) { Text(goal.name, style = MaterialTheme.typography.titleMedium); Muted(if (saved >= goal.targetCents) "心愿达成，真棒！" else goal.deadline?.let { "目标日期 ${LocalDate.ofEpochDay(it)}" } ?: "按自己的节奏，慢慢攒") }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Amount(saved, hidden, color = color)
            Muted("目标 ${money(goal.targetCents, hidden)}")
        }
        LinearProgressIndicator(progress = { (saved.toFloat() / goal.targetCents).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), color = color, trackColor = color.copy(alpha = .13f))
        Muted("已完成 ${saved * 100 / goal.targetCents}%")
    }
}

@Composable
fun SavingsScreen(d: LedgerData, hidden: Boolean, onGoal: (Goal) -> Unit, onAdd: () -> Unit) {
    var showCompleted by rememberSaveable { mutableStateOf(true) }
    val total = d.goalEvents.sumOf { it.amountCents }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Icon(Icons.Outlined.Spa, null, tint = MaterialTheme.colorScheme.primary); Text("给未来，留一点期待", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                Muted("目标中已存金额"); Amount(total, hidden, large = true)
                Text("${d.goals.count { d.saved(it.id) < it.targetCents }} 个进行中 · ${d.goals.count { d.saved(it.id) >= it.targetCents }} 个已完成", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("我的存钱目标", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(onAdd) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("新目标") }
            }
            if (d.goals.any { d.saved(it.id) >= it.targetCents }) FilterChip(showCompleted, { showCompleted = !showCompleted }, label = { Text("显示已完成") })
        }
        if (d.goals.isEmpty()) item { EmptyState("把心愿变成计划", "一笔应急金、一次旅行，或一个小小的奖励。", Icons.Outlined.Savings, "创建第一个目标", onAdd) }
        items(d.goals.filter { showCompleted || d.saved(it.id) < it.targetCents }, key = { it.id }) { goal -> GoalCard(goal, d, hidden) { onGoal(goal) } }
        item { Muted("存钱目标用于记录储蓄进度，不会额外计入资产或收支。实际账户间划转，请在记账时选择「转账」。") }
    }
}

@Composable
fun StatsScreen(d: LedgerData, hidden: Boolean, month: YearMonth, onMonth: (YearMonth) -> Unit) {
    var type by rememberSaveable { mutableStateOf(EntryType.EXPENSE) }
    val income = d.total(month, EntryType.INCOME); val expense = d.total(month, EntryType.EXPENSE)
    val total = if (type == EntryType.EXPENSE) expense else income
    val breakdown = remember(d.entries, month, type) { d.monthEntries(month).filter { it.type == type }.groupBy { it.categoryId }.map { it.key to it.value.sumOf { e -> e.amountCents } }.sortedByDescending { it.second } }
    val months = (5L downTo 0L).map { month.minusMonths(it) }
    val previous = d.total(month.minusMonths(1), EntryType.EXPENSE)
    val yearly = d.entries.filter { LocalDate.ofEpochDay(it.date).year == month.year }
    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { MonthPicker(month, onMonth) } }
        item { AppCard {
            Muted("本月结余"); Amount(income - expense, hidden, large = true)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) { Muted("收入"); Amount(income, hidden, color = MaterialTheme.colorScheme.primary) }
                Column(Modifier.weight(1f)) { Muted("支出"); Amount(expense, hidden, color = ExpenseColor) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val days = if (month == YearMonth.now()) LocalDate.now().dayOfMonth else month.lengthOfMonth()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Muted("日均支出 ${money(expense / days, hidden)}"); Muted(if (income > 0) "结余率 ${String.format(Locale.CHINA, "%.1f", (income - expense).toDouble() / income * 100)}%" else "暂无收入基数") }
            Muted(if (previous > 0) "支出较上月${if (expense >= previous) "增加" else "减少"} ${String.format(Locale.CHINA, "%.1f", abs(expense - previous).toDouble() / previous * 100)}%${if (month == YearMonth.now()) "（本月至今与上月整月比较）" else ""}" else "上月暂无支出，暂不计算环比")
        } }
        item { AppCard {
            SectionHeading("近半年收支")
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { Legend("收入", MaterialTheme.colorScheme.primary); Legend("支出", ExpenseColor) }
            val max = months.maxOf { maxOf(d.total(it, EntryType.EXPENSE), d.total(it, EntryType.INCOME)) }.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(152.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                months.forEach { m ->
                    val a = d.total(m, EntryType.INCOME); val b = d.total(m, EntryType.EXPENSE)
                    Column(Modifier.weight(1f).semantics { contentDescription = "${m.monthValue}月，收入${money(a, hidden)}元，支出${money(b, hidden)}元" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.height(120.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.width(11.dp).height((a.toFloat() / max * 110).coerceAtLeast(2f).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(MaterialTheme.colorScheme.primary))
                            Box(Modifier.width(11.dp).height((b.toFloat() / max * 110).coerceAtLeast(2f).dp).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(ExpenseColor.copy(alpha = .8f)))
                        }
                        Spacer(Modifier.height(8.dp)); Muted("${m.monthValue}月")
                    }
                }
            }
            Muted("单位：元 · 转账不计入收支")
        } }
        item {
            AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("分类分布", style = MaterialTheme.typography.titleMedium); Row { FilterChip(type == EntryType.EXPENSE, { type = EntryType.EXPENSE }, label = { Text("支出") }); Spacer(Modifier.width(6.dp)); FilterChip(type == EntryType.INCOME, { type = EntryType.INCOME }, label = { Text("收入") }) } }
                if (total == 0L) EmptyState("还没有${if (type == EntryType.EXPENSE) "支出" else "收入"}记录", "记账之后，在这里了解钱的去向。", Icons.Outlined.DonutLarge)
                else {
                    Box(Modifier.fillMaxWidth().height(168.dp), contentAlignment = Alignment.Center) {
                        val colors = breakdown.map { Palette[(d.category(it.first)?.colorIndex ?: 0).coerceIn(0, 5)] }
                        Canvas(Modifier.size(154.dp).padding(12.dp)) {
                            var start = -90f
                            breakdown.forEachIndexed { index, (_, value) -> val sweep = value.toFloat() / total * 360; drawArc(colors[index], start, sweep, false, style = Stroke(21.dp.toPx(), cap = StrokeCap.Butt)); start += sweep }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { Muted(if (type == EntryType.EXPENSE) "本月支出" else "本月收入"); Text(money(total, hidden), style = MaterialTheme.typography.titleMedium, maxLines = 1) }
                    }
                    breakdown.forEach { (categoryId, value) ->
                        val cat = d.category(categoryId)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CategoryBadge(cat); Column(Modifier.weight(1f)) { Text(cat?.name ?: "其他", style = MaterialTheme.typography.titleSmall); Muted("${String.format(Locale.CHINA, "%.1f", value.toDouble() / total * 100)}%") }; Amount(value, hidden, prefix = "") }
                    }
                }
            }
        }
        item { AppCard { SectionHeading("${month.year} 年度小结"); Row(Modifier.fillMaxWidth()) { Column(Modifier.weight(1f)) { Muted("全年收入"); Amount(yearly.filter { it.type == EntryType.INCOME }.sumOf { it.amountCents }, hidden) }; Column(Modifier.weight(1f)) { Muted("全年支出"); Amount(yearly.filter { it.type == EntryType.EXPENSE }.sumOf { it.amountCents }, hidden) } }; Muted("全年已记 ${yearly.count { it.type != EntryType.TRANSFER }} 笔收支 · ${yearly.map { it.date }.distinct().size} 天有记录") } }
    }
}

@Composable
private fun Legend(text: String, color: Color) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(7.dp).clip(CircleShape).background(color)); Muted(text) } }
