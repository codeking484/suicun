package cn.suicun.money

import android.app.Application
import android.net.Uri
import android.util.AtomicFile
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.suicun.money.data.*
import cn.suicun.money.automation.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth

data class Preferences(val theme: String = "SYSTEM", val hidden: Boolean = false, val appLock: Boolean = false, val lastBackup: Long = 0)
class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    val repository = (application as SuicunApplication).repository
    val autoSettings = (application as SuicunApplication).autoSettings
    private val bookkeeper = (application as SuicunApplication).bookkeeper
    val autoSources = repository.dao.autoSources().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val autoRecords = repository.dao.autoRecords().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pendingNotices = repository.dao.pendingNoticeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val data = repository.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LedgerData())
    private val prefs = application.getSharedPreferences("preferences", 0)
    val preferences = MutableStateFlow(Preferences(prefs.getString("theme", "SYSTEM") ?: "SYSTEM", prefs.getBoolean("hidden", false), prefs.getBoolean("appLock", false), prefs.getLong("lastBackup", 0)))
    val busy = MutableStateFlow(false)
    val initializationError = MutableStateFlow<String?>(null)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    var pendingExport: ByteArray? = null
    var pendingImport: ByteArray? = null
    var pendingRestore: LedgerData? = null
    private val undoFile get() = getApplication<Application>().filesDir.resolve("before_restore.suicun")
    init { initialize() }
    fun initialize() { viewModelScope.launch {
        initializationError.value = null
        try { withContext(Dispatchers.IO) { repository.initialize(); repository.processRecurring() } }
        catch (e: Exception) { if (e is CancellationException) throw e; initializationError.value = "账本暂时无法打开，请重试。${e.message.orEmpty()}" }
    } }
    fun perform(success: String? = null, done: () -> Unit = {}, task: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { task() }; if (success != null) messages.emit(success); done() }
            catch (e: Exception) { if (e is CancellationException) throw e; messages.emit(e.message?.take(150) ?: "操作未完成，请重试") }
            finally { busy.value = false }
        }
    }
    fun saveEntry(entry: Entry, done: () -> Unit) = perform("已保存这笔账", done) { repository.saveEntry(entry) }
    fun saveAutoSource(source: AutoSource, done: () -> Unit) = perform("自动记账来源已保存", done) { bookkeeper.saveSource(source) }
    fun deleteAutoSource(source: AutoSource, done: () -> Unit) = perform("来源已移除，已有账目保留", done) { repository.dao.deleteAutoSource(source) }
    fun confirmNotice(id: String, entry: Entry, done: () -> Unit) = perform("已确认入账", done) { bookkeeper.confirm(id, entry) }
    fun ignoreNotice(id: String) = perform("已忽略这条通知") { bookkeeper.ignore(id) }
    fun undoNotice(id: String, done: () -> Unit) = perform("已撤销这笔入账", done) { bookkeeper.undo(id) }
    fun deleteEntry(entry: Entry, done: () -> Unit) = perform("已删除记录", done) { repository.dao.deleteEntry(entry) }
    fun saveAccount(account: Account, done: () -> Unit) = perform("账户已更新", done) { repository.saveAccount(account) }
    fun saveCategory(category: Category, done: () -> Unit) = perform("分类已更新", done) { repository.saveCategory(category) }
    fun saveGoal(goal: Goal, done: () -> Unit) = perform("目标已保存", done) { repository.saveGoal(goal) }
    fun addGoalEvent(event: GoalEvent, done: () -> Unit) = perform("存钱进度已更新", done) { repository.addGoalEvent(event) }
    fun deleteGoalEvent(event: GoalEvent, done: () -> Unit) = perform("存取记录已删除", done) { repository.deleteGoalEvent(event) }
    fun onForeground() {
        if (!data.value.ready) return
        viewModelScope.launch { try { withContext(Dispatchers.IO) { repository.processRecurring() } } catch (e: Exception) { if (e is CancellationException) throw e; messages.emit("定期记账未完成，请稍后重试") } }
    }
    fun deleteGoal(goal: Goal, done: () -> Unit) = perform("已删除目标及其存取记录", done) { repository.dao.deleteGoal(goal) }
    fun saveBudget(month: YearMonth, category: String, amount: Long, done: () -> Unit) = perform("预算已更新", done) { repository.saveBudget(month, category, amount) }
    fun copyBudgets(month: YearMonth) = perform("已复制上月预算") { repository.copyBudgets(month) }
    fun saveRule(rule: RecurringRule, done: () -> Unit) = perform("定期记账已保存", done) { repository.saveRule(rule); repository.processRecurring() }
    fun toggleRule(rule: RecurringRule) = perform("定期记账已更新") {
        repository.toggleRule(rule)
        repository.processRecurring()
    }
    fun deleteRule(rule: RecurringRule) = perform("已删除定期记账，历史流水保留") { repository.dao.deleteRule(rule) }
    fun updatePreferences(value: Preferences) {
        prefs.edit { putString("theme", value.theme); putBoolean("hidden", value.hidden); putBoolean("appLock", value.appLock); putLong("lastBackup", value.lastBackup) }
        preferences.value = value
    }
    fun prepareBackup(password: String?, ready: () -> Unit) = perform(done = ready) { pendingExport = BackupCodec.encode(repository.snapshot(), password) }
    fun prepareCsv(ready: () -> Unit) = perform(done = ready) { pendingExport = BackupCodec.csv(repository.snapshot()) }
    fun writeExport(uri: Uri?, isBackup: Boolean) {
        if (uri == null) { pendingExport = null; return }
        perform("已导出，请妥善保存", done = { if (isBackup) updatePreferences(preferences.value.copy(lastBackup = System.currentTimeMillis())) }) {
            val bytes = pendingExport ?: error("导出已过期，请重新导出")
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes); it.flush() } ?: error("无法写入所选文件")
            pendingExport = null
        }
    }
    fun readImport(uri: Uri, ready: (Boolean) -> Unit) {
        var encrypted = false
        perform(done = { ready(encrypted) }) {
            val output = ByteArrayOutputStream()
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(8192); var total = 0
                while (true) { val n = input.read(buffer); if (n < 0) break; total += n; require(total <= BackupCodec.MAX_BYTES) { "备份文件不能超过 20 MB" }; output.write(buffer, 0, n) }
            } ?: error("无法读取所选文件")
            val bytes = output.toByteArray(); encrypted = BackupCodec.encrypted(bytes); pendingImport = bytes; pendingRestore = null
        }
    }
    fun decodeImport(password: String?, ready: () -> Unit) = perform(done = ready) { pendingRestore = BackupCodec.decode(pendingImport ?: error("请重新选择备份文件"), password) }
    fun restoreImport(done: () -> Unit) = perform("备份已恢复", done) {
        val incoming = pendingRestore ?: error("请先读取备份")
        autoSettings.setEnabled(false)
        val previous = BackupCodec.encode(repository.snapshot())
        val atomic = AtomicFile(undoFile); val stream = atomic.startWrite()
        try { stream.write(previous); atomic.finishWrite(stream) } catch (e: Exception) { atomic.failWrite(stream); throw e }
        repository.restore(incoming); pendingRestore = null; pendingImport = null
    }
    fun undoRestore(done: () -> Unit) = perform("已恢复到上次导入之前的账本", done) {
        require(undoFile.exists()) { "还没有可撤销的恢复操作" }
        autoSettings.setEnabled(false)
        repository.restore(BackupCodec.decode(undoFile.readBytes())); undoFile.delete()
    }
}
