@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package cn.suicun.money.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.suicun.money.LedgerViewModel
import cn.suicun.money.data.*
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun SuicunApp(vm: LedgerViewModel, onLock: (Boolean) -> Unit) {
    val d by vm.data.collectAsStateWithLifecycle(); val preferences by vm.preferences.collectAsStateWithLifecycle(); val busy by vm.busy.collectAsStateWithLifecycle(); val initError by vm.initializationError.collectAsStateWithLifecycle()
    val pendingNotices by vm.pendingNotices.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf("home") }; var parent by rememberSaveable { mutableStateOf("home") }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }; val month = YearMonth.parse(monthText)
    var editor by rememberSaveable { mutableStateOf<String?>(null) }; var editId by rememberSaveable { mutableStateOf<String?>(null) }; var editContext by rememberSaveable { mutableStateOf<String?>(null) }; var deposit by rememberSaveable { mutableStateOf(true) }
    var budgetCategory by rememberSaveable { mutableStateOf<String?>(null) }; var copyBudget by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }; var importDialog by remember { mutableStateOf(false) }; var importEncrypted by remember { mutableStateOf(false) }; var restorePreview by remember { mutableStateOf<LedgerData?>(null) }; var undoDialog by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    var automationModal by remember { mutableStateOf(false) }
    val modalOpen by rememberUpdatedState(editor != null || exportDialog || importDialog || undoDialog || budgetCategory != null || copyBudget || automationModal)
    val mainPages = listOf("home", "records", "savings", "stats", "mine")
    fun navigate(destination: String) { if (destination !in mainPages) parent = page; page = destination }
    fun edit(kind: String, id: String? = null, extra: String? = null) { if (!busy) { editId = id; editContext = extra; editor = kind } }
    fun closeEditor() { editor = null; editId = null; editContext = null }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { vm.writeExport(it, true) }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { vm.writeExport(it, false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.readImport(uri) { encrypted -> importEncrypted = encrypted; restorePreview = null; importDialog = true } }
    LaunchedEffect(vm) { vm.messages.collect { message -> if (modalOpen) Toast.makeText(context, message, Toast.LENGTH_LONG).show() else snackbar.showSnackbar(message) } }
    BackHandler(page !in mainPages) { page = parent.takeIf { it in mainPages } ?: "home" }
    val hidden = preferences.hidden
    if (!d.ready || initError != null) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { IconTile(Icons.Outlined.Spa, size = 72.dp); Spacer(Modifier.height(20.dp)); Text("穗存", style = MaterialTheme.typography.headlineLarge); Spacer(Modifier.height(20.dp)); if (initError == null) CircularProgressIndicator() else { Text(initError.orEmpty()); Button(vm::initialize) { Text("重试") } } } }; return
    }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) { message -> Snackbar(dismissAction = { IconButton({ message.dismiss() }) { Icon(Icons.Outlined.Close, "关闭提示") } }) { Text(message.visuals.message) } } }, topBar = {
        TopAppBar(title = { Text(when(page) { "home" -> "穗存"; "records" -> "账目明细"; "savings" -> "慢慢存钱"; "stats" -> "收支统计"; "mine" -> "我的账本"; "accounts" -> "账户管理"; "categories" -> "分类管理"; "budgets" -> "预算管理"; "recurring" -> "定期记账"; "automation" -> "自动记账"; "backup" -> "备份与导出"; else -> "存钱目标" }, style = MaterialTheme.typography.titleLarge) }, navigationIcon = { if (page !in mainPages) IconButton({ page = parent.takeIf { it in mainPages } ?: "home" }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } }, actions = {
            if (page in listOf("home", "records")) FilledTonalButton({ edit("entry") }, modifier = Modifier.testTag("add_entry"), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("记一笔") }
            if (page != "mine" && page != "backup") IconButton({ vm.updatePreferences(preferences.copy(hidden = !hidden)) }) { Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (hidden) "显示金额" else "隐藏金额") }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }, bottomBar = {
        if (page in mainPages) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            val labels = listOf("首页", "明细", "存钱", "统计", "我的")
            val icons = listOf(Icons.Outlined.Home, Icons.AutoMirrored.Outlined.ReceiptLong, Icons.Outlined.Savings, Icons.Outlined.DonutLarge, Icons.Outlined.PersonOutline)
            mainPages.forEachIndexed { index, route -> NavigationBarItem(page == route, { page = route }, icon = { Icon(icons[index], null) }, label = { Text(labels[index]) }, modifier = Modifier.testTag("nav_$route")) }
        }
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when(page) {
                "home" -> HomeScreen(d, hidden, month, { monthText = it.toString() }, ::navigate, { edit("entry", it.id) }, { edit("entry") })
                "records" -> RecordsScreen(d, hidden, month, { monthText = it.toString() }, { edit("entry", it.id) }, { edit("entry") })
                "savings" -> SavingsScreen(d, hidden, { navigate("goal:${it.id}") }, { edit("goal") })
                "stats" -> StatsScreen(d, hidden, month) { monthText = it.toString() }
                "mine" -> MineScreen(d, preferences, ::navigate, vm::updatePreferences, onLock, pendingNotices)
                "automation" -> AutomationScreen(vm, d, hidden, busy) { automationModal = it }
                "accounts" -> AccountsScreen(d, hidden, { edit("account") }, { edit("account", it.id) })
                "categories" -> CategoriesScreen(d, { edit("category", extra = it) }, { edit("category", it.id, it.type) })
                "budgets" -> BudgetScreen(d, hidden, month, { monthText = it.toString() }, { budgetCategory = it }, { copyBudget = true })
                "recurring" -> RecurringScreen(d, hidden, { edit("rule") }, { edit("rule", it.id) }, vm::toggleRule)
                "backup" -> BackupScreen(preferences, busy, { exportDialog = true }, { importLauncher.launch(arrayOf("*/*")) }, { vm.prepareCsv { csvLauncher.launch("穗存流水-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.csv") } }, { undoDialog = true })
                else -> { val goal = d.goals.find { it.id == page.removePrefix("goal:") }; if (goal != null) GoalDetailScreen(goal, d, hidden, { edit("goal", goal.id) }, { isDeposit -> deposit = isDeposit; edit("event", extra = goal.id) }, { edit("event", it.id, goal.id) }) else EmptyState("这个目标已不存在", "返回存钱页面查看其他目标。", Icons.Outlined.Savings) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
    if (editor != null) key(editor, editId) {
        when (editor) {
            "entry" -> EntryEditor(d, d.entries.find { it.id == editId }, busy, ::closeEditor, { vm.saveEntry(it, ::closeEditor) }, { vm.deleteEntry(it, ::closeEditor) })
            "account" -> AccountEditor(d.accounts.find { it.id == editId }, busy, ::closeEditor) { vm.saveAccount(it, ::closeEditor) }
            "category" -> CategoryEditor(d.categories.find { it.id == editId }, editContext ?: EntryType.EXPENSE, busy, ::closeEditor) { vm.saveCategory(it, ::closeEditor) }
            "goal" -> GoalEditor(d.goals.find { it.id == editId }, busy, ::closeEditor, { vm.saveGoal(it, ::closeEditor) }, { vm.deleteGoal(it) { closeEditor(); page = "savings" } })
            "event" -> d.goals.find { it.id == editContext }?.let { goal -> GoalEventEditor(goal, d.goalEvents.find { it.id == editId }, deposit, d.saved(goal.id), busy, ::closeEditor, { vm.addGoalEvent(it, ::closeEditor) }, { vm.deleteGoalEvent(it, ::closeEditor) }) }
            "rule" -> RuleEditor(d, d.rules.find { it.id == editId }, busy, ::closeEditor, { vm.saveRule(it, ::closeEditor) }, { rule -> vm.perform("定期记账已删除", ::closeEditor) { vm.repository.dao.deleteRule(rule) } })
        }
    }
    budgetCategory?.let { category -> BudgetEditor(if (category == "*") "总" else d.category(category)?.name.orEmpty(), d.budget(month, category), busy, { budgetCategory = null }) { vm.saveBudget(month, category, it) { budgetCategory = null } } }
    if (copyBudget) ConfirmDialog("沿用上月预算？", "将复制上个月的总预算和分类预算，覆盖本月相同项目的额度。", "确认复制", busy, { copyBudget = false }) { copyBudget = false; vm.copyBudgets(month) }
    if (exportDialog) ExportBackupDialog(busy, { exportDialog = false }) { password -> vm.prepareBackup(password) { exportDialog = false; backupLauncher.launch("穗存备份-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))}.suicun") } }
    if (importDialog) ImportBackupDialog(importEncrypted, restorePreview, busy, { importDialog = false; vm.pendingImport = null; vm.pendingRestore = null }, { password -> vm.decodeImport(password) { restorePreview = vm.pendingRestore } }) { vm.restoreImport { importDialog = false; page = "home" } }
    if (undoDialog) ConfirmDialog("撤销上次恢复？", "账本将回到最近一次导入前的状态。那次导入之后的新修改会丢失，请先备份。", "确认撤销", busy, { undoDialog = false }) { vm.undoRestore { undoDialog = false } }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(36.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            IconTile(Icons.Outlined.Spa, size = 80.dp); Spacer(Modifier.height(28.dp)); Text("你好，欢迎回来", style = MaterialTheme.typography.headlineSmall); Spacer(Modifier.height(12.dp)); Muted("你的账本已锁定，请验证身份后查看。"); Spacer(Modifier.height(32.dp)); Button(onUnlock, Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Outlined.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("解锁穗存") }
        }
    }
}
