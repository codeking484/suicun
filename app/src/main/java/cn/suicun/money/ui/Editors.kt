@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.suicun.money.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.suicun.money.data.*
import cn.suicun.money.domain.*
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun FormShell(title: String, busy: Boolean, onClose: () -> Unit, onSave: () -> Unit, saveLabel: String = "保存", actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
                TopAppBar(title = { Text(title, style = MaterialTheme.typography.titleLarge) }, navigationIcon = { IconButton(onClose, enabled = !busy) { Icon(Icons.Outlined.Close, "关闭") } }, actions = actions, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
            }, bottomBar = {
                Surface(color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { Button(onSave, Modifier.fillMaxWidth().height(52.dp).testTag("save_button"), enabled = !busy, shape = RoundedCornerShape(16.dp)) { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary) else Text(saveLabel) } } }
            }) { padding -> Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content) }
        }
    }
}
@Composable
private fun ErrorText(error: String?) { if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("form_error")) }
@Composable
fun AmountField(value: String, onChange: (String) -> Unit, label: String = "金额", signed: Boolean = false, calculator: Boolean = true) {
    OutlinedTextField(value, { onChange(it.take(100)) }, Modifier.fillMaxWidth().testTag("amount_input"), textStyle = MaterialTheme.typography.headlineMedium, label = { Text(label) }, prefix = { Text("¥") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = RoundedCornerShape(18.dp), supportingText = {
        if (value.any { it in "+×÷*/()−" } || value.drop(1).contains('-')) Text(runCatching { "计算结果：¥ ${money(MoneyMath.cents(value, signed))}" }.getOrElse { "支持加减乘除与括号，保存时保留两位小数" })
        else Text(if (signed) "支持负数；金额精确到分" else "支持直接输入算式，例如 18+12×2")
    })
    if (calculator) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("+", "−", "×", "÷", "(", ")").forEach { op -> OutlinedButton({ onChange((value + op).take(100)) }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(10.dp)) { Text(op) } }
    }
}
@Composable
fun EntryEditor(d: LedgerData, initial: Entry?, busy: Boolean, onClose: () -> Unit, onSave: (Entry) -> Unit, onDelete: (Entry) -> Unit, draft: Boolean = false) {
    var type by rememberSaveable { mutableStateOf(initial?.type ?: EntryType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf(initial?.takeIf { it.amountCents > 0 }?.let { plainMoney(it.amountCents) } ?: "") }
    var account by rememberSaveable { mutableStateOf(initial?.accountId ?: d.accounts.firstOrNull { !it.archived }?.id.orEmpty()) }
    var toAccount by rememberSaveable { mutableStateOf(initial?.toAccountId ?: d.accounts.firstOrNull { !it.archived && it.id != account }?.id.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(initial?.categoryId ?: d.categories.firstOrNull { it.type == type && !it.archived }?.id.orEmpty()) }
    var date by rememberSaveable { mutableLongStateOf(initial?.date ?: LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf<String?>(null) }; var delete by remember { mutableStateOf(false) }
    val accounts = d.accounts.filter { !it.archived || it.id == account || it.id == toAccount }.map { it.id to it.name }
    FormShell(if (draft) "确认通知记账" else if (initial == null) "记一笔" else "编辑记录", busy, onClose, onSave = {
        runCatching { val entry = Entry(initial?.id ?: newId(), type, MoneyMath.cents(amount), account, if (type == EntryType.TRANSFER) toAccount else null, if (type == EntryType.TRANSFER) null else category, date, note.trim(), initial?.createdAt ?: System.currentTimeMillis()); LedgerRepository.validateEntry(entry, d.accounts, d.categories); onSave(entry) }.onFailure { error = it.message ?: "请检查填写内容" }
    }, saveLabel = if (draft) "确认并入账" else "保存记录", actions = { if (initial != null && !draft) IconButton({ delete = true }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "删除记录") } }) {
        if (draft) Muted("请核对金额、收支方向和实际扣款账户。重复通知可返回后忽略；自己的账户之间划转请改为转账。")
        ChoiceChips(listOf(EntryType.EXPENSE to "支出", EntryType.INCOME to "收入", EntryType.TRANSFER to "转账"), type) { newType -> type = newType; category = d.categories.firstOrNull { it.type == newType && !it.archived }?.id.orEmpty(); error = null }
        AmountField(amount, { amount = it; error = null })
        ErrorText(error)
        if (type != EntryType.TRANSFER) {
            Text("选择分类", style = MaterialTheme.typography.titleSmall)
            d.categories.filter { it.type == type && (!it.archived || it.id == category) }.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { cat ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (category == cat.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).clickable { category = cat.id }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { Icon(categoryIcon(cat.icon), null, tint = if (category == cat.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant); Text(cat.name, style = MaterialTheme.typography.labelMedium) }
                    }; repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else Muted("转账只改变两个账户的余额，不计入收入、支出或消费预算。")
        SelectField(if (type == EntryType.TRANSFER) "转出账户" else "记账账户", account, accounts) { account = it; if (toAccount == it) toAccount = accounts.firstOrNull { a -> a.first != it }?.first.orEmpty() }
        if (type == EntryType.TRANSFER) SelectField("转入账户", toAccount, accounts.filter { it.first != account }) { toAccount = it }
        DateField("记账日期", date) { date = it }
        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("备注（可选）") }, placeholder = { Text("记录一下这笔钱的故事") }, minLines = 2, maxLines = 4, shape = RoundedCornerShape(14.dp))
    }
    if (delete && initial != null) ConfirmDialog("删除这笔记录？", "对应的账户余额、预算和统计会自动重新计算。", busy = busy, onDismiss = { delete = false }) { onDelete(initial) }
}

@Composable
fun AccountEditor(initial: Account?, busy: Boolean, onClose: () -> Unit, onSave: (Account) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }; var kind by rememberSaveable { mutableStateOf(initial?.kind ?: "BANK") }; var balance by rememberSaveable { mutableStateOf(initial?.let { plainMoney(it.openingCents) } ?: "0") }; var error by remember { mutableStateOf<String?>(null) }
    FormShell(if (initial == null) "添加账户" else "编辑账户", busy, onClose, {
        runCatching { require(name.trim().isNotBlank()) { "请填写账户名称" }; onSave(Account(initial?.id ?: newId(), name.trim(), kind, MoneyMath.cents(balance.ifBlank { "0" }, true), initial?.archived ?: false)) }.onFailure { error = it.message }
    }, "保存账户") {
        OutlinedTextField(name, { name = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("账户名称") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        SelectField("账户类型", kind, listOf("BANK", "CASH", "WALLET", "CREDIT", "OTHER").map { it to accountKind(it) }) { kind = it }
        AmountField(balance, { balance = it }, "初始余额", signed = true)
        ErrorText(error)
        AppCard { Muted("填写开始使用穗存之前的余额，信用卡欠款填写负数。修改初始余额会重新计算当前余额，不会生成一笔收入或支出。") }
        if (initial != null) {
            OutlinedButton({ onSave(initial.copy(archived = !initial.archived)) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (initial.archived) "恢复使用这个账户" else "归档这个账户") }
            Muted("归档保留全部历史与余额，新增记账时不再显示该账户。至少需要保留一个使用中的账户。")
        }
    }
}

@Composable
fun ColorPicker(value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Palette.forEachIndexed { index, color ->
            Box(Modifier.size(36.dp).clip(CircleShape).background(color).clickable { onChange(index) }, contentAlignment = Alignment.Center) {
                if (value == index) Icon(Icons.Outlined.Check, "已选颜色", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(22.dp))
            }
        }
    }
}
@Composable
fun CategoryEditor(initial: Category?, type: String, busy: Boolean, onClose: () -> Unit, onSave: (Category) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }; var icon by rememberSaveable { mutableStateOf(initial?.icon ?: "other") }; var color by rememberSaveable { mutableIntStateOf(initial?.colorIndex ?: 0) }; var error by remember { mutableStateOf<String?>(null) }
    FormShell(if (initial == null) "添加分类" else "编辑分类", busy, onClose, { runCatching { require(name.trim().isNotBlank()) { "请填写分类名称" }; onSave(Category(initial?.id ?: newId(), name.trim(), initial?.type ?: type, icon, color, initial?.archived ?: false)) }.onFailure { error = it.message } }, "保存分类") {
        OutlinedTextField(name, { name = it.take(12) }, Modifier.fillMaxWidth(), label = { Text("分类名称") }, singleLine = true)
        Muted(if ((initial?.type ?: type) == EntryType.EXPENSE) "支出分类" else "收入分类")
        Text("图标", style = MaterialTheme.typography.titleSmall)
        listOf("food", "shopping", "transport", "home", "play", "daily", "health", "study", "gift", "pet", "travel", "work", "growth", "other").chunked(5).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { key -> FilledTonalIconButton({ icon = key }, Modifier.weight(1f), colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (icon == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) { Icon(categoryIcon(key), key) } }; repeat(5 - row.size) { Spacer(Modifier.weight(1f)) } } }
        Text("颜色", style = MaterialTheme.typography.titleSmall); ColorPicker(color) { color = it }; ErrorText(error)
        if (initial != null) OutlinedButton({ onSave(initial.copy(archived = !initial.archived)) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (initial.archived) "恢复使用这个分类" else "归档这个分类") }
    }
}

@Composable
fun GoalEditor(initial: Goal?, busy: Boolean, onClose: () -> Unit, onSave: (Goal) -> Unit, onDelete: (Goal) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }; var target by rememberSaveable { mutableStateOf(initial?.let { plainMoney(it.targetCents) } ?: "") }
    var deadlineEnabled by rememberSaveable { mutableStateOf(initial?.deadline != null) }; var deadline by rememberSaveable { mutableLongStateOf(initial?.deadline ?: LocalDate.now().plusMonths(3).toEpochDay()) }
    var color by rememberSaveable { mutableIntStateOf(initial?.colorIndex ?: 0) }; var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }; var error by remember { mutableStateOf<String?>(null) }; var delete by remember { mutableStateOf(false) }
    FormShell(if (initial == null) "新的存钱目标" else "编辑存钱目标", busy, onClose, {
        runCatching { require(name.trim().isNotBlank()) { "给心愿起一个名字吧" }; onSave(Goal(initial?.id ?: newId(), name.trim(), MoneyMath.cents(target), if (deadlineEnabled) deadline else null, color, note.trim())) }.onFailure { error = it.message }
    }, "保存目标", actions = { if (initial != null) IconButton({ delete = true }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "删除目标") } }) {
        OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth(), label = { Text("心愿名称") }, placeholder = { Text("例如：旅行基金、应急储备") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        AmountField(target, { target = it }, "目标金额")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Text("设置目标日期"); Switch(deadlineEnabled, { deadlineEnabled = it }) }
        if (deadlineEnabled) DateField("计划完成日期", deadline, future = true) { deadline = it }
        Text("选择一种心愿颜色", style = MaterialTheme.typography.titleSmall); ColorPicker(color) { color = it }
        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("给未来的自己留句话（可选）") }, minLines = 2, maxLines = 4, shape = RoundedCornerShape(14.dp)); ErrorText(error)
    }
    if (delete && initial != null) ConfirmDialog("删除这个存钱目标？", "目标及其全部存取记录会删除，账户余额和收支流水不受影响。此操作不可撤销。", busy = busy, onDismiss = { delete = false }) { onDelete(initial) }
}

@Composable
fun GoalEventEditor(goal: Goal, initial: GoalEvent?, deposit: Boolean, available: Long, busy: Boolean, onClose: () -> Unit, onSave: (GoalEvent) -> Unit, onDelete: (GoalEvent) -> Unit) {
    var isDeposit by rememberSaveable { mutableStateOf(initial?.let { it.amountCents > 0 } ?: deposit) }; var amount by rememberSaveable { mutableStateOf(initial?.let { plainMoney(abs(it.amountCents)) } ?: "") }
    var date by rememberSaveable { mutableLongStateOf(initial?.date ?: LocalDate.now().toEpochDay()) }; var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }; var error by remember { mutableStateOf<String?>(null) }; var delete by remember { mutableStateOf(false) }
    FormShell(if (initial == null) "为心愿${if (isDeposit) "存一笔" else "取出"}" else "编辑存取记录", busy, onClose, {
        runCatching { val cents = MoneyMath.cents(amount) * if (isDeposit) 1 else -1; require(available - (initial?.amountCents ?: 0) + cents >= 0) { "取出金额不能超过已存金额" }; onSave(GoalEvent(initial?.id ?: newId(), goal.id, cents, date, note.trim(), initial?.createdAt ?: System.currentTimeMillis())) }.onFailure { error = it.message }
    }, "保存存取记录", actions = { if (initial != null) IconButton({ delete = true }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "删除存取记录") } }) {
        Text(goal.name, style = MaterialTheme.typography.titleLarge)
        ChoiceChips(listOf("in" to "存入", "out" to "取出"), if (isDeposit) "in" else "out") { isDeposit = it == "in" }
        AmountField(amount, { amount = it }); ErrorText(error)
        DateField("存取日期", date) { date = it }
        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("备注（可选）") }, maxLines = 3)
        Muted("只记录这个目标的进度，不改变账户余额或收支。")
    }
    if (delete && initial != null) ConfirmDialog("删除这笔存取记录？", "目标进度会重新计算。如果删除后余额为负，将无法删除。", busy = busy, onDismiss = { delete = false }) { onDelete(initial) }
}

@Composable
fun BudgetEditor(name: String, initial: Long, busy: Boolean, onClose: () -> Unit, onSave: (Long) -> Unit) {
    var value by rememberSaveable { mutableStateOf(if (initial > 0) plainMoney(initial) else "") }; var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text("设置${name}预算") }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { OutlinedTextField(value, { value = it.take(100) }, label = { Text("预算金额（元）") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true); Muted("填写 0 或留空可取消这项预算。"); ErrorText(error) } }, confirmButton = { TextButton({ runCatching { val amount = MoneyMath.cents(value.ifBlank { "0" }, true); require(amount >= 0) { "预算不能为负数" }; onSave(amount) }.onFailure { error = it.message } }, enabled = !busy) { Text("保存预算") } }, dismissButton = { TextButton(onClose, enabled = !busy) { Text("取消") } })
}

@Composable
fun RuleEditor(d: LedgerData, initial: RecurringRule?, busy: Boolean, onClose: () -> Unit, onSave: (RecurringRule) -> Unit, onDelete: (RecurringRule) -> Unit) {
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }; var type by rememberSaveable { mutableStateOf(initial?.type ?: EntryType.EXPENSE) }; var amount by rememberSaveable { mutableStateOf(initial?.let { plainMoney(it.amountCents) } ?: "") }
    var account by rememberSaveable { mutableStateOf(initial?.accountId ?: d.accounts.firstOrNull { !it.archived }?.id.orEmpty()) }; var category by rememberSaveable { mutableStateOf(initial?.categoryId ?: d.categories.firstOrNull { it.type == type && !it.archived }?.id.orEmpty()) }
    var nextDate by rememberSaveable { mutableLongStateOf((initial?.nextDate ?: LocalDate.now().toEpochDay()).coerceAtLeast(LocalDate.now().toEpochDay())) }; var day by rememberSaveable { mutableIntStateOf(initial?.dayOfMonth ?: LocalDate.now().dayOfMonth) }
    var error by remember { mutableStateOf<String?>(null) }; var delete by remember { mutableStateOf(false) }
    FormShell(if (initial == null) "添加定期记账" else "编辑定期记账", busy, onClose, { runCatching { require(title.trim().isNotBlank()) { "请填写账单名称" }; require(nextDate >= LocalDate.now().toEpochDay()) { "首次执行日期不能早于今天" }; onSave(RecurringRule(initial?.id ?: newId(), title.trim(), type, MoneyMath.cents(amount), account, category, day, nextDate, initial?.enabled ?: true)) }.onFailure { error = it.message } }, "保存定期记账", actions = { if (initial != null) IconButton({ delete = true }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "删除定期记账") } }) {
        OutlinedTextField(title, { title = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("账单名称") }, placeholder = { Text("例如：每月房租") }, singleLine = true)
        ChoiceChips(listOf(EntryType.EXPENSE to "支出", EntryType.INCOME to "收入"), type) { type = it; category = d.categories.firstOrNull { c -> c.type == it && !c.archived }?.id.orEmpty() }
        AmountField(amount, { amount = it }); ErrorText(error)
        SelectField("分类", category, d.categories.filter { it.type == type && (!it.archived || it.id == category) }.map { it.id to it.name }) { category = it }
        SelectField("账户", account, d.accounts.filter { !it.archived || it.id == account }.map { it.id to it.name }) { account = it }
        DateField("${if (initial == null) "首次" else "下次"}执行日期", nextDate, future = true) { nextDate = it; day = LocalDate.ofEpochDay(it).dayOfMonth }
        Muted("之后每月 ${day} 日执行，短月在月末执行。账单到期后，下次打开应用时会自动入账。")
    }
    if (delete && initial != null) ConfirmDialog("删除定期记账？", "不会再自动记账，已经生成的历史流水会保留。", busy = busy, onDismiss = { delete = false }) { onDelete(initial) }
}

@Composable
fun ExportBackupDialog(busy: Boolean, onClose: () -> Unit, onExport: (String?) -> Unit) {
    var encrypted by remember { mutableStateOf(true) }; var password by remember { mutableStateOf("") }; var repeated by remember { mutableStateOf("") }; var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text("导出完整备份") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(encrypted, { encrypted = it }); Text("使用密码加密（建议）") }
        if (encrypted) { OutlinedTextField(password, { password = it.take(128) }, label = { Text("备份密码，至少 8 个字符") }, visualTransformation = PasswordVisualTransformation(), singleLine = true); OutlinedTextField(repeated, { repeated = it.take(128) }, label = { Text("再次输入密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true); Muted("请牢记密码，无法找回。此密码独立于手机锁屏密码。") } else Muted("未加密的备份能被任何拿到文件的人读取，请妥善保管。")
        ErrorText(error)
    } }, confirmButton = { TextButton({ if (encrypted && password.length < 8) error = "密码至少需要 8 个字符" else if (encrypted && password != repeated) error = "两次密码不一致" else onExport(if (encrypted) password else null) }, enabled = !busy) { Text(if (busy) "正在准备…" else "选择保存位置") } }, dismissButton = { TextButton(onClose, enabled = !busy) { Text("取消") } })
}

@Composable
fun ImportBackupDialog(encrypted: Boolean, decoded: LedgerData?, busy: Boolean, onClose: () -> Unit, onDecode: (String?) -> Unit, onRestore: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text(if (decoded == null) "读取备份" else "确认恢复账本") }, text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (decoded == null) { if (encrypted) OutlinedTextField(password, { password = it.take(128) }, label = { Text("请输入备份密码") }, visualTransformation = PasswordVisualTransformation(), singleLine = true) else Text("检测到未加密备份。先读取并校验内容，再确认是否恢复。") }
        else { Text("这份备份包含：\n${decoded.accounts.size} 个账户\n${decoded.entries.size} 笔流水\n${decoded.goals.size} 个目标、${decoded.goalEvents.size} 笔存取记录\n${decoded.budgets.size} 项预算、${decoded.rules.size} 项定期记账"); Text("恢复将替换当前账本。操作前会在本机保存一份可撤销快照。", color = MaterialTheme.colorScheme.error) }
    } }, confirmButton = { TextButton({ if (decoded == null) onDecode(if (encrypted) password else null) else onRestore() }, enabled = !busy) { Text(if (busy) "处理中…" else if (decoded == null) "读取并校验" else "确认替换并恢复") } }, dismissButton = { TextButton(onClose, enabled = !busy) { Text("取消") } })
}
