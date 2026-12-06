package cn.suicun.money.automation

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "auto_sources")
data class AutoSource(
    @PrimaryKey val packageName: String,
    val label: String,
    val accountId: String,
    val expenseCategoryId: String,
    val incomeCategoryId: String,
    val exactTitle: String = "",
    val autoPost: Boolean = false,
    val enabled: Boolean = true,
    val enabledAt: Long = System.currentTimeMillis()
)

object NoticeStatus { const val PENDING = "PENDING"; const val POSTED = "POSTED"; const val IGNORED = "IGNORED" }

@Entity(tableName = "auto_records", indices = [Index("eventKey"), Index("receivedAt")])
data class AutoRecord(
    @PrimaryKey val id: String,
    val eventKey: String,
    val sourcePackage: String,
    val sourceLabel: String,
    val amountCents: Long?,
    val type: String?,
    val accountId: String,
    val categoryId: String,
    val postedAt: Long,
    val receivedAt: Long,
    val reason: String,
    val status: String = NoticeStatus.PENDING,
    val entryId: String? = null
)
