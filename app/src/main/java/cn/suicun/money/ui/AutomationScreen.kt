package cn.suicun.money.ui

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.suicun.money.LedgerViewModel
import cn.suicun.money.automation.*
import cn.suicun.money.data.*
import cn.suicun.money.domain.money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AutomationScreen(vm: LedgerViewModel, d: LedgerData, hidden: Boolean, busy: Boolean, onModalChange: (Boolean) -> Unit) {
    val settings by vm.autoSettings.preferences.collectAsStateWithLifecycle()
    val sources by vm.autoSources.collectAsStateWithLifecycle()
    val records by vm.autoRecords.collectAsStateWithLifecycle()
    val pending by vm.pendingNotices.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var access by remember { mutableStateOf(AutoSettings.hasAccess(context)) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var sourceEditor by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewId by rememberSaveable { mutableStateOf<String?>(null) }
    var undoId by rememberSaveable { mutableStateOf<String?>(null) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(NoticeStatus.PENDING) }
    LaunchedEffect(consent, sourceEditor, reviewId, undoId, preview) { onModalChange(consent || sourceEditor != null || reviewId != null || undoId != null || preview) }
    DisposableEffect(Unit) { onDispose { onModalChange(false) } }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) access = AutoSettings.hasAccess(context) }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    fun openAccess() {
        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            .onFailure { android.widget.Toast.makeText(context, "请在系统设置中搜索通知使用权，并允许穗存", android.widget.Toast.LENGTH_LONG).show() }
    }
    LazyColumn(Modifier.testTag("automation_list"), contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("让账本跟上生活", style = MaterialTheme.typography.titleLarge); Muted("从收支通知开始，少填几笔账") }
                Switch(settings.enabled, { if (it) consent = true else vm.autoSettings.setEnabled(false) }, Modifier.testTag("automation_switch"))
            }
            Text(when { !settings.enabled -> "自动记账未开启"; !access -> "等待授予通知使用权"; sources.none { it.enabled } -> "请添加至少一个记账来源"; !settings.connected -> "等待系统连接通知服务"; else -> "正在本机识别新收到的收支通知" }, style = MaterialTheme.typography.bodyMedium)
            Muted("只处理你选择的应用；不联网、不读取历史账单，不进行真实付款。")
            settings.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        } }
        item { AppCard {
            Text("① 允许读取通知", style = MaterialTheme.typography.titleMedium)
            Muted(if (access) "通知使用权已授权。关闭上方开关可立即停止识别；也可以在系统设置中撤销授权。" else "需你亲自在系统设置里授予穗存通知使用权。安装本地 APK 时，部分系统会要求先在应用详情中允许受限设置。")
            OutlinedButton(::openAccess, Modifier.fillMaxWidth()) { Text(if (access) "管理通知使用权" else "打开系统授权设置") }
            if (settings.enabled && access && !settings.connected) TextButton({ runCatching { NotificationListenerService.requestRebind(ComponentName(context, PaymentNotificationService::class.java)) } }) { Text("尝试重新连接") }
        } }
        item { SectionHeading("② 设置记账来源", "添加来源") { sourceEditor = "new" } }
        if (sources.isEmpty()) item { AppCard { Muted("选择微信、支付宝或银行应用，指定实际付款账户和默认分类。未选择的应用通知不会被解析。") } }
        items(sources, key = { it.packageName }) { source ->
            AppCard(Modifier.clickable { sourceEditor = source.packageName }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Icons.Outlined.NotificationsActive)
                    Column(Modifier.weight(1f)) { Text(source.label, style = MaterialTheme.typography.titleMedium); Muted(d.accountName(source.accountId) + " · " + if (!source.enabled) "已暂停" else if (source.autoPost) "明确匹配自动入账" else "先确认后入账") }
                    Icon(Icons.Outlined.Edit, "编辑来源")
                }
                if (d.accounts.none { it.id == source.accountId && !it.archived }) Text("账户已归档，请重新配置", color = MaterialTheme.colorScheme.error)
            }
        }
        item { AppCard {
            Text("③ 核对识别结果", style = MaterialTheme.typography.titleMedium)
            Text("待确认 " + pending + " 条", style = MaterialTheme.typography.titleLarge)
            ChoiceChips(listOf(NoticeStatus.PENDING to "待确认", NoticeStatus.POSTED to "已入账", NoticeStatus.IGNORED to "已忽略"), filter) { filter = it }
            Muted("近期同金额、退款、转账或多金额通知会保留待确认，避免重复或错误入账。最多展示 200 条，优先显示待确认。")
        } }
        val filtered = records.filter { it.status == filter }
        if (filtered.isEmpty()) item { Muted(if (filter == NoticeStatus.PENDING) "暂时没有待确认通知。开启并配置后，等待一条新的收支通知。" else "这里还没有记录。") }
        items(filtered, key = { it.id }) { record ->
            AppCard(Modifier.testTag("notice_" + record.id)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(record.sourceLabel, style = MaterialTheme.typography.titleMedium); Muted(Instant.ofEpochMilli(record.postedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))) }
                    Text((when (record.type) { EntryType.INCOME -> "+"; EntryType.EXPENSE -> "−"; EntryType.TRANSFER -> "转账 "; else -> "" }) + (record.amountCents?.let { "¥ " + money(it, hidden) } ?: "金额待核对"), style = MaterialTheme.typography.titleMedium)
                }
                Muted(record.reason)
                if (record.status == NoticeStatus.PENDING) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ reviewId = record.id }, enabled = !busy) { Text("核对入账") }
                    TextButton({ vm.ignoreNotice(record.id) }, enabled = !busy) { Text("忽略") }
                }
                if (record.status == NoticeStatus.POSTED) {
                    Muted(if (d.entries.any { it.id == record.entryId }) "余额、预算与统计已更新，可在明细中编辑。" else "关联的流水已删除，不会自动重新入账。")
                    TextButton({ undoId = record.id }, enabled = !busy) { Text("撤销入账") }
                }
            }
        }
        item { AppCard {
            Text("识别范围与隐私", style = MaterialTheme.typography.titleMedium)
            Muted("微信仅匹配支付服务通知标题，普通聊天不记账。支付宝和其他应用也可能不发送完整收支通知；银行卡来源可配置精确标题。现金、无通知、外币和被隐藏的金额不能自动识别。")
            Muted("仅保存金额、方向、来源、时间与处理状态，不保存通知原文；账户余额来自记账计算，不是银行实时余额。多卡付款建议使用先确认模式。")
            Muted("系统省电、强制停止、工作资料或敏感通知限制可能造成漏记。无法保证捕获每一笔，也不会读取开启前的历史通知。")
            TextButton({ preview = true }) { Text("测试一条通知文本（不入账）") }
        } }
    }
    if (consent) AlertDialog(onDismissRequest = { consent = false }, title = { Text("开启本地通知记账？") }, text = { Text("Android 通知使用权可让应用访问通知内容。穗存只解析你主动配置的来源，所有处理在手机本地完成，不保存通知原文、不上传。\n\n默认先确认再入账；每个来源可选择明确匹配时自动入账。通知可能不完整或不准确，请定期核对。你可随时关闭此开关或撤销系统授权。") }, confirmButton = { TextButton({ vm.autoSettings.setEnabled(true); consent = false }) { Text("同意并开启") } }, dismissButton = { TextButton({ consent = false }) { Text("取消") } })
    sourceEditor?.let { key -> AutoSourceEditor(d, sources.find { it.packageName == key }, busy, { sourceEditor = null }, { vm.saveAutoSource(it) { sourceEditor = null } }, { vm.deleteAutoSource(it) { sourceEditor = null } }) }
    reviewId?.let { id -> records.find { it.id == id && it.status == NoticeStatus.PENDING }?.let { record ->
        key(id) {
            val account = d.accounts.firstOrNull { it.id == record.accountId && !it.archived } ?: d.accounts.first { !it.archived }
            val type = record.type ?: EntryType.EXPENSE
            val category = d.categories.firstOrNull { it.id == record.categoryId && !it.archived && it.type == type } ?: d.categories.first { !it.archived && it.type == type }
            val draft = Entry("notice_" + id, type, record.amountCents ?: 0, account.id, categoryId = category.id, date = AutomaticBookkeeper.day(record.postedAt), note = "通知记账 · " + record.sourceLabel, createdAt = record.receivedAt)
            EntryEditor(d, draft, busy, { reviewId = null }, { vm.confirmNotice(id, it) { reviewId = null } }, {}, draft = true)
        }
    } }
    undoId?.let { id -> ConfirmDialog("撤销这笔入账？", "将删除当前关联流水，包括你对这笔流水的修改。余额、预算和统计会重新计算，通知保留为已忽略。", "确认撤销", busy, { undoId = null }) { vm.undoNotice(id) { undoId = null } } }
    if (preview) NoticePreviewDialog { preview = false }
}

@Composable
private fun AutoSourceEditor(d: LedgerData, initial: AutoSource?, busy: Boolean, onClose: () -> Unit, onSave: (AutoSource) -> Unit, onDelete: (AutoSource) -> Unit) {
    val context = LocalContext.current
    val apps = remember {
        val installed = runCatching { context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(context.packageManager).toString().take(50) } }.getOrDefault(emptyList())
        (listOf(NoticeParser.WECHAT to "微信", NoticeParser.ALIPAY to "支付宝") + installed.filter { it.first != context.packageName }.sortedBy { it.second }).distinctBy { it.first }
    }
    var source by rememberSaveable { mutableStateOf(initial?.packageName ?: NoticeParser.WECHAT) }
    var account by rememberSaveable { mutableStateOf(initial?.accountId ?: d.accounts.firstOrNull { it.id == "wechat" && !it.archived }?.id ?: d.accounts.first { !it.archived }.id) }
    var expense by rememberSaveable { mutableStateOf(initial?.expenseCategoryId ?: d.categories.firstOrNull { it.id == "expense_11" && !it.archived }?.id ?: d.categories.first { it.type == EntryType.EXPENSE && !it.archived }.id) }
    var income by rememberSaveable { mutableStateOf(initial?.incomeCategoryId ?: d.categories.firstOrNull { it.id == "income_5" && !it.archived }?.id ?: d.categories.first { it.type == EntryType.INCOME && !it.archived }.id) }
    var title by rememberSaveable { mutableStateOf(initial?.exactTitle.orEmpty()) }
    var auto by rememberSaveable { mutableStateOf(initial?.autoPost ?: false) }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }
    var delete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FormShell(if (initial == null) "添加记账来源" else "编辑记账来源", busy, onClose, onSave = {
        if (auto && source !in listOf(NoticeParser.WECHAT, NoticeParser.ALIPAY) && title.isBlank()) error = "其他应用自动入账时请填写精确通知标题"
        else onSave(AutoSource(source, initial?.label ?: apps.find { it.first == source }?.second ?: source, account, expense, income, title.trim(), auto, enabled))
    }, saveLabel = "保存来源", actions = { if (initial != null) IconButton({ delete = true }, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "移除来源") } }) {
        if (initial == null) SelectField("通知来源应用", source, apps) { source = it; title = ""; auto = false; account = d.accounts.firstOrNull { a -> a.id == (if (it == NoticeParser.WECHAT) "wechat" else if (it == NoticeParser.ALIPAY) "alipay" else "bank") && !a.archived }?.id ?: account }
        else Text(initial.label, style = MaterialTheme.typography.titleLarge)
        Muted(source)
        SelectField("实际收支账户", account, d.accounts.filter { !it.archived }.map { it.id to it.name }) { account = it }
        Muted("微信或支付宝也可能扣银行卡，请按实际资金来源选择。一个应用混用多个账户时，建议保留先确认模式。")
        SelectField("默认支出分类", expense, d.categories.filter { !it.archived && it.type == EntryType.EXPENSE }.map { it.id to it.name }) { expense = it }
        SelectField("默认收入分类", income, d.categories.filter { !it.archived && it.type == EntryType.INCOME }.map { it.id to it.name }) { income = it }
        OutlinedTextField(title, { title = it.take(120); error = null }, Modifier.fillMaxWidth(), label = { Text("精确通知标题（可选）") }, supportingText = { Text("填写后仅处理标题完全相同的通知；其他应用自动入账时必填。") })
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(auto, { auto = it }); Spacer(Modifier.width(10.dp)); Text("明确匹配时自动入账") }
        Muted(if (auto) "仅明确人民币收支自动入账，其他情况仍需确认。通知不是银行接口，请定期核对账本。" else "先确认后入账：识别结果不会直接改变余额。")
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(enabled, { enabled = it }); Spacer(Modifier.width(10.dp)); Text("启用此来源") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
    if (delete && initial != null) ConfirmDialog("移除记账来源？", "不再处理这个应用的新通知。已入账流水和历史识别记录会保留。", "移除", busy, { delete = false }) { onDelete(initial) }
}

@Composable
private fun NoticePreviewDialog(onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("微信支付") }
    var text by rememberSaveable { mutableStateOf("") }
    val result = remember(title, text) { NoticeParser.parse(NoticeInput(NoticeParser.WECHAT, "preview", System.currentTimeMillis(), title, text)) }
    FormShell("本地识别预览", false, onClose, onClose, saveLabel = "完成预览") {
        Muted("使用微信支付模板测试，仅预览，不保存文本，也不会创建账目。")
        OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("通知标题") }, singleLine = true)
        OutlinedTextField(text, { text = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text("通知内容") }, placeholder = { Text("例如：支付成功，付款12.50元") }, minLines = 3, maxLines = 6)
        Text(if (text.isBlank()) "输入后即可预览" else if (result == null) "未匹配可处理的收支通知" else (result.amountCents?.let { "¥ " + money(it) } ?: "金额待确认") + " · " + when (result.type) { EntryType.EXPENSE -> "支出"; EntryType.INCOME -> "收入"; else -> "方向待确认" })
        result?.let { Muted(it.reason + if (it.automatic) "（允许自动模式时可入账）" else "（需要人工确认）") }
    }
}
