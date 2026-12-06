package cn.suicun.money.automation

import androidx.room.withTransaction
import cn.suicun.money.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AutomaticBookkeeper(private val repository: LedgerRepository, private val settings: AutoSettings) {
    private val dao get() = repository.dao
    suspend fun saveSource(source: AutoSource) = repository.database.withTransaction {
        require(Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+").matches(source.packageName) && source.packageName.length <= 200) { "应用包名无效" }
        require(source.label.isNotBlank() && source.label.length <= 50 && source.exactTitle.length <= 120) { "请检查来源名称和通知标题" }
        require(dao.allAccounts().any { it.id == source.accountId && !it.archived }) { "请选择使用中的账户" }
        val categories = dao.allCategories()
        require(categories.any { it.id == source.expenseCategoryId && it.type == EntryType.EXPENSE && !it.archived } && categories.any { it.id == source.incomeCategoryId && it.type == EntryType.INCOME && !it.archived }) { "请选择有效的默认收支分类" }
        require(!source.autoPost || source.packageName in listOf(NoticeParser.WECHAT, NoticeParser.ALIPAY) || source.exactTitle.isNotBlank()) { "其他应用自动入账前，需要填写完全匹配的通知标题" }
        dao.putAutoSource(source.copy(enabledAt = System.currentTimeMillis()))
    }

    suspend fun process(input: NoticeInput, now: Long = System.currentTimeMillis()): AutoRecord? = repository.database.withTransaction {
        val preferences = settings.preferences.value
        if (!preferences.enabled || input.postedAt < preferences.enabledSince || input.postedAt > now + 60_000 || input.postedAt < now - 24 * 60 * 60_000L) return@withTransaction null
        val source = dao.autoSource(input.packageName)?.takeIf { it.enabled && input.postedAt >= it.enabledAt } ?: return@withTransaction null
        val parsed = NoticeParser.parse(input, source.exactTitle) ?: return@withTransaction null
        val eventKey = NoticeParser.hash(input.packageName + "|" + input.key + "|" + input.postedAt)
        val id = NoticeParser.hash(eventKey + "|" + input.title.trim() + "|" + input.text.trim())
        // Persisted exact-delivery deduplication also survives process restarts.
        if (dao.autoRecord(id) != null) return@withTransaction null
        val type = parsed.type
        val categoryId = if (type == EntryType.INCOME) source.incomeCategoryId else source.expenseCategoryId
        val validAccount = dao.allAccounts().any { it.id == source.accountId && !it.archived }
        val validCategory = dao.allCategories().any { it.id == categoryId && it.type == (type ?: EntryType.EXPENSE) && !it.archived }
        val recent = dao.recentAutoRecords(now - 10 * 60_000)
        val similar = parsed.amountCents != null && (recent.any { it.amountCents == parsed.amountCents && it.type == type } || (type != null && dao.similarEntry(parsed.amountCents, type, now - 10 * 60_000, now + 60_000) != null))
        val changed = dao.autoEvent(eventKey) != null
        val reason = when {
            changed -> "同一通知已处理但内容发生变化，请核对原记录"
            similar -> "近期有同金额记录，可能是重复通知或已手动记账"
            !validAccount || !validCategory -> "映射的账户或分类已归档或不存在，请重新选择"
            !parsed.automatic -> parsed.reason
            !source.autoPost -> "来源设置为先确认后入账"
            else -> "已按通知自动入账，请定期核对"
        }
        val automatic = source.autoPost && parsed.automatic && validAccount && validCategory && !similar && !changed
        var record = AutoRecord(id, eventKey, source.packageName, source.label, parsed.amountCents, type, source.accountId, categoryId, input.postedAt, now, reason)
        if (automatic) {
            val entry = Entry(id = "notice_" + id, type = requireNotNull(type), amountCents = requireNotNull(parsed.amountCents), accountId = source.accountId, categoryId = categoryId, date = day(input.postedAt), note = "自动记账 · " + source.label, createdAt = now)
            LedgerRepository.validateEntry(entry, dao.allAccounts(), dao.allCategories())
            dao.putEntry(entry)
            record = record.copy(status = NoticeStatus.POSTED, entryId = entry.id)
        }
        dao.putAutoRecord(record)
        record
    }

    suspend fun confirm(id: String, entry: Entry) = repository.database.withTransaction {
        val record = requireNotNull(dao.autoRecord(id)) { "识别记录已不存在" }
        require(record.status == NoticeStatus.PENDING) { "这条通知已处理，请刷新后查看" }
        require(entry.id == "notice_" + id && dao.entry(entry.id) == null) { "请勿重复确认" }
        require(dao.allAccounts().any { it.id == entry.accountId && !it.archived }) { "请选择使用中的账户" }
        if (entry.toAccountId != null) require(dao.allAccounts().any { it.id == entry.toAccountId && !it.archived }) { "请选择使用中的转入账户" }
        if (entry.categoryId != null) require(dao.allCategories().any { it.id == entry.categoryId && !it.archived }) { "请选择使用中的分类" }
        repository.saveEntry(entry)
        dao.putAutoRecord(record.copy(status = NoticeStatus.POSTED, entryId = entry.id, amountCents = entry.amountCents, type = entry.type, accountId = entry.accountId, categoryId = entry.categoryId.orEmpty(), reason = "已人工确认入账"))
    }

    suspend fun ignore(id: String) = repository.database.withTransaction {
        val record = requireNotNull(dao.autoRecord(id))
        require(record.status == NoticeStatus.PENDING) { "只能忽略待确认通知" }
        dao.putAutoRecord(record.copy(status = NoticeStatus.IGNORED, reason = "已忽略，不影响账本"))
    }

    suspend fun undo(id: String) = repository.database.withTransaction {
        val record = requireNotNull(dao.autoRecord(id))
        require(record.status == NoticeStatus.POSTED) { "此记录尚未入账" }
        record.entryId?.let { dao.entry(it)?.let { entry -> dao.deleteEntry(entry) } }
        dao.putAutoRecord(record.copy(status = NoticeStatus.IGNORED, entryId = null, reason = "已撤销入账，保留防重复标记"))
    }

    companion object {
        fun day(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().coerceAtMost(LocalDate.now()).toEpochDay()
    }
}
