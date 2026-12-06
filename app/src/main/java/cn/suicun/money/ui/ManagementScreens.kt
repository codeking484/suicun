package cn.suicun.money.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import cn.suicun.money.Preferences
import cn.suicun.money.data.*
import cn.suicun.money.domain.money
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val PagePadding = PaddingValues(20.dp, 8.dp, 20.dp, 32.dp)

@Composable
fun AccountsScreen(d: LedgerData, hidden: Boolean, onAdd: () -> Unit, onEdit: (Account) -> Unit) {
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) { Muted("账户净资产"); Amount(d.netAssets, hidden, large = true); Muted("资产 ${money(d.accounts.sumOf { d.balance(it.id).coerceAtLeast(0) }, hidden)}   负债 ${money(-d.accounts.sumOf { d.balance(it.id).coerceAtMost(0) }, hidden)}") } }
        item { SectionHeading("我的账户", "添加账户", onAdd) }
        items(d.accounts.sortedBy { it.archived }, key = { it.id }) { account ->
            AppCard(Modifier.clickable { onEdit(account) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(if (account.kind == "CREDIT") Icons.Outlined.CreditCard else if (account.kind == "CASH") Icons.Outlined.Payments else Icons.Outlined.AccountBalanceWallet)
                    Column(Modifier.weight(1f)) { Text(account.name, style = MaterialTheme.typography.titleMedium); Muted(if (account.archived) "已归档 · 仍保留历史与余额" else accountKind(account.kind)) }
                    Icon(Icons.Outlined.ChevronRight, null)
                }
                Amount(d.balance(account.id), hidden, color = if (d.balance(account.id) < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }
        }
        item { Muted("初次使用时，点击账户设置已有余额。信用卡欠款请填写负数；账户余额由初始余额与所有流水自动计算。归档不会删除数据或改变净资产。") }
    }
}
fun accountKind(kind: String) = when (kind) { "CASH" -> "现金账户"; "BANK" -> "银行账户"; "WALLET" -> "电子钱包"; "CREDIT" -> "信用卡 / 负债"; else -> "其他账户" }

@Composable
fun CategoriesScreen(d: LedgerData, onAdd: (String) -> Unit, onEdit: (Category) -> Unit) {
    var type by rememberSaveable { mutableStateOf(EntryType.EXPENSE) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ChoiceChips(listOf(EntryType.EXPENSE to "支出分类", EntryType.INCOME to "收入分类"), type) { type = it }; SectionHeading("自定义你的账本", "添加分类") { onAdd(type) }; Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showArchived, { showArchived = it }); Muted("显示已归档分类") } }
        items(d.categories.filter { it.type == type && (!it.archived || showArchived) }, key = { it.id }) { cat ->
            AppCard(Modifier.clickable { onEdit(cat) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CategoryBadge(cat); Column(Modifier.weight(1f)) { Text(cat.name, style = MaterialTheme.typography.titleSmall); if (cat.archived) Muted("已归档") }; Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
        item { Muted("用不到的分类可以归档，历史记录仍保留原有分类。") }
    }
}

@Composable
fun BudgetScreen(d: LedgerData, hidden: Boolean, month: YearMonth, onMonth: (YearMonth) -> Unit, onEdit: (String) -> Unit, onCopy: () -> Unit) {
    val spent = d.total(month, EntryType.EXPENSE); val budget = d.budget(month)
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { MonthPicker(month, onMonth) } }
        item { AppCard { SectionHeading("总预算", "设置") { onEdit("*") }; Amount(budget, hidden, large = true); Muted(if (budget == 0L) "还未设置本月总预算" else if (spent <= budget) "剩余 ¥ ${money(budget - spent, hidden)}" else "超支 ¥ ${money(spent - budget, hidden)}"); Text("本月已支出 ¥ ${money(spent, hidden)}", style = MaterialTheme.typography.bodyMedium); if (budget > 0) LinearProgressIndicator(progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = if (spent > budget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) } }
        item { SectionHeading("分类预算", "沿用上月", onCopy); Muted("总预算与分类预算独立设置，分类额度不会自动相加。") }
        items(d.categories.filter { it.type == EntryType.EXPENSE && (!it.archived || d.budget(month, it.id) > 0) }, key = { it.id }) { cat ->
            val limit = d.budget(month, cat.id); val used = d.monthEntries(month).filter { it.type == EntryType.EXPENSE && it.categoryId == cat.id }.sumOf { it.amountCents }
            AppCard(Modifier.clickable { onEdit(cat.id) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { CategoryBadge(cat); Column(Modifier.weight(1f)) { Text(cat.name, style = MaterialTheme.typography.titleSmall); Muted("已花 ${money(used, hidden)}") }; Column(horizontalAlignment = Alignment.End) { Text(if (limit == 0L) "设置额度" else money(limit, hidden), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary); if (limit > 0) Muted(if (used > limit) "已超支 ${money(used - limit, hidden)}" else "剩余 ${money(limit - used, hidden)}") } }
                if (limit > 0) LinearProgressIndicator(progress = { (used.toFloat() / limit).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = if (used > limit) MaterialTheme.colorScheme.error else Palette[cat.colorIndex])
            }
        }
    }
}

@Composable
fun RecurringScreen(d: LedgerData, hidden: Boolean, onAdd: () -> Unit, onEdit: (RecurringRule) -> Unit, onToggle: (RecurringRule) -> Unit) {
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Outlined.EventRepeat, null); Text("固定账单，少记一次也不怕", style = MaterialTheme.typography.titleMedium); Text("每次打开应用时自动补记已到期的账单，关闭应用时不运行后台任务。", style = MaterialTheme.typography.bodyMedium) } }
        item { SectionHeading("每月定期记账", "添加账单", onAdd) }
        if (d.rules.isEmpty()) item { EmptyState("让固定收支自动入账", "适合房租、订阅费、工资等每月重复的收支。", Icons.Outlined.EventRepeat, "添加定期账单", onAdd) }
        items(d.rules, key = { it.id }) { rule ->
            AppCard(Modifier.clickable { onEdit(rule) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CategoryBadge(d.category(rule.categoryId)); Column(Modifier.weight(1f)) { Text(rule.title, style = MaterialTheme.typography.titleMedium); Muted("每月 ${rule.dayOfMonth} 日 · ${d.accountName(rule.accountId)}") }; Switch(rule.enabled, { onToggle(rule) }) }
                Amount(rule.amountCents, hidden, prefix = if (rule.type == EntryType.INCOME) "+ ¥ " else "− ¥ ")
                Muted(if (rule.enabled) "下次记账：${LocalDate.ofEpochDay(rule.nextDate)}" else "已暂停，恢复时不补记暂停期间的账单")
            }
        }
        item { Muted("短月会在月末执行。例如每月 31 日的账单在 2 月最后一天执行，3 月仍在 31 日执行。") }
    }
}

@Composable
fun GoalDetailScreen(goal: Goal, d: LedgerData, hidden: Boolean, onEdit: () -> Unit, onDeposit: (Boolean) -> Unit, onEvent: (GoalEvent) -> Unit) {
    val saved = d.saved(goal.id); val remaining = (goal.targetCents - saved).coerceAtLeast(0); val events = d.goalEvents.filter { it.goalId == goal.id }.sortedWith(compareByDescending<GoalEvent> { it.date }.thenByDescending { it.createdAt })
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
            SectionHeading(goal.name, "编辑目标", onEdit)
            Muted("已经存下"); Amount(saved, hidden, large = true)
            LinearProgressIndicator(progress = { (saved.toFloat() / goal.targetCents).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Muted("目标 ${money(goal.targetCents, hidden)} · 已完成 ${saved * 100 / goal.targetCents}%")
            if (remaining > 0) Text("距离心愿，还差 ¥ ${money(remaining, hidden)}", style = MaterialTheme.typography.titleSmall) else Text("心愿达成！每一份坚持都值得。", style = MaterialTheme.typography.titleSmall)
            goal.deadline?.let { deadline -> val days = deadline - LocalDate.now().toEpochDay(); if (remaining > 0) Muted(if (days < 0) "目标日期已过，可以按自己的节奏调整计划。" else "剩余 ${days} 天，平均每天存 ¥ ${money((remaining + days.coerceAtLeast(1) - 1) / days.coerceAtLeast(1), hidden)}") }
            if (goal.note.isNotBlank()) Text(goal.note, style = MaterialTheme.typography.bodySmall)
        } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Button({ onDeposit(true) }, Modifier.weight(1f)) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text("存一笔") }; OutlinedButton({ onDeposit(false) }, Modifier.weight(1f), enabled = saved > 0) { Text("取出") } } }
        item { Muted("这里记录储蓄进度，不改变账户余额或收支。点击存取记录可以修改或删除。"); SectionHeading("存钱足迹") }
        if (events.isEmpty()) item { EmptyState("小小一步，也算进步", "从存下第一笔开始，慢慢靠近你的目标。", Icons.Outlined.Spa) }
        items(events, key = { it.id }) { event ->
            AppCard(Modifier.clickable { onEvent(event) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { IconTile(if (event.amountCents > 0) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast); Column(Modifier.weight(1f)) { Text(if (event.amountCents > 0) "存入" else "取出", style = MaterialTheme.typography.titleSmall); Muted(LocalDate.ofEpochDay(event.date).toString() + if (event.note.isNotBlank()) " · ${event.note}" else "") }; Text((if (event.amountCents > 0) "+" else "−") + money(abs(event.amountCents), hidden), style = MaterialTheme.typography.titleMedium) } }
        }
    }
}

@Composable
fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon); Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Muted(subtitle) }; if (trailing != null) trailing() else Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
fun MineScreen(d: LedgerData, preferences: Preferences, onRoute: (String) -> Unit, onPreferences: (Preferences) -> Unit, onLock: (Boolean) -> Unit, pendingNotices: Int = 0) {
    var about by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { IconTile(Icons.Outlined.Spa, size = 56.dp); Column { Text("穗存", style = MaterialTheme.typography.headlineSmall); Text("认真生活，让小钱长成心愿。", style = MaterialTheme.typography.bodySmall) } }; Muted("${d.entries.size} 笔记录 · ${d.goals.size} 个心愿 · 全部保存在本机") } }
        item { AppCard {
            SettingsRow(Icons.Outlined.AccountBalanceWallet, "账户管理", "余额、钱包与信用卡", { onRoute("accounts") })
            SettingsRow(Icons.Outlined.Category, "分类管理", "让每笔收支各有归处", { onRoute("categories") })
            SettingsRow(Icons.Outlined.NotificationsActive, "自动记账", if (pendingNotices > 0) "有 " + pendingNotices + " 条通知待确认" else "本地识别收支通知，减少手动输入", { onRoute("automation") })
            SettingsRow(Icons.Outlined.EventRepeat, "定期记账", "工资、房租与固定订阅", { onRoute("recurring") })
            SettingsRow(Icons.Outlined.FolderCopy, "备份与导出", "加密备份、恢复与 CSV 导出", { onRoute("backup") })
        } }
        item { AppCard {
            Text("外观与隐私", style = MaterialTheme.typography.titleMedium)
            ChoiceChips(listOf("SYSTEM" to "跟随系统", "LIGHT" to "浅色", "DARK" to "深色"), preferences.theme) { onPreferences(preferences.copy(theme = it)) }
            SettingsRow(Icons.Outlined.VisibilityOff, "隐藏金额", "用圆点遮住页面上的金额", { onPreferences(preferences.copy(hidden = !preferences.hidden)) }) { Switch(preferences.hidden, { onPreferences(preferences.copy(hidden = it)) }) }
            SettingsRow(Icons.Outlined.Fingerprint, "应用锁", "使用系统验证；开启后禁止截图", { onLock(!preferences.appLock) }) { Switch(preferences.appLock, onLock) }
        } }
        item { AppCard { SettingsRow(Icons.Outlined.Info, "关于穗存", "版本 " + cn.suicun.money.BuildConfig.VERSION_NAME + " · 无广告 · 无需联网", { about = true }); Muted("请定期导出备份。卸载应用、清除应用数据或遗失手机，都可能使本机账本丢失。") } }
    }
    if (about) AlertDialog(onDismissRequest = { about = false }, title = { Text("关于穗存") }, text = { Text("一个只属于你的离线账本。\n\n• 人民币记账，金额精确到分。\n• 不注册账号、不接入广告或统计 SDK。\n• 不申请网络权限，不自动上传数据。\n• 账本存于应用私有目录；应用锁保护界面，不代表数据库已加密。\n• 备份可使用独立密码加密，密码无法找回。\n• 存钱功能只记录进度，不涉及真实转账。") }, confirmButton = { TextButton({ about = false }) { Text("知道了") } })
}
@Composable
fun BackupScreen(preferences: Preferences, busy: Boolean, onExport: () -> Unit, onImport: () -> Unit, onCsv: () -> Unit, onUndo: () -> Unit) {
    LazyColumn(contentPadding = PagePadding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Outlined.VerifiedUser, null); Text("你的账本，由你保管", style = MaterialTheme.typography.titleLarge); Text("完整备份包含账户、流水、目标、存取记录、预算和定期账单。外观与应用锁设置留在当前手机。已入账的自动流水包含在备份中；通知授权、来源配置及待确认记录不备份，恢复后需重新开启并配置。", style = MaterialTheme.typography.bodyMedium); Muted(if (preferences.lastBackup == 0L) "还没有导出过完整备份" else "最近导出：${Instant.ofEpochMilli(preferences.lastBackup).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}") } }
        item { AppCard { Text("完整备份", style = MaterialTheme.typography.titleMedium); Text("保存到你选择的位置。建议启用密码加密，并将备份另存一份。", style = MaterialTheme.typography.bodyMedium); Button(onExport, Modifier.fillMaxWidth(), enabled = !busy) { Icon(Icons.Outlined.SaveAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("导出完整备份") }; OutlinedButton(onImport, Modifier.fillMaxWidth(), enabled = !busy) { Text("从备份恢复") } } }
        item { AppCard { Text("表格导出", style = MaterialTheme.typography.titleMedium); Muted("将全部流水导出为 UTF-8 CSV，可用 Excel 打开。CSV 不含目标和预算，不能用于完整恢复。"); OutlinedButton(onCsv, Modifier.fillMaxWidth(), enabled = !busy) { Text("导出流水 CSV") } } }
        item { AppCard { Text("恢复保护", style = MaterialTheme.typography.titleMedium); Muted("每次恢复前自动在本机保留一份快照。如果导入有误，可撤销最近一次恢复。撤销会丢弃该次恢复后的新修改。"); TextButton(onUndo, enabled = !busy) { Text("撤销上次恢复") } } }
        item { Muted("恢复备份会替换当前账本，需要二次确认。备份密码无法找回。文件选择器中的保存位置由系统提供；穗存本身不会联网。") }
    }
}
