package cn.suicun.money

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.suicun.money.automation.*
import cn.suicun.money.data.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutomaticBookkeeperTest {
    private lateinit var db: LedgerDatabase
    private lateinit var repo: LedgerRepository
    private lateinit var settings: AutoSettings
    private lateinit var bookkeeper: AutomaticBookkeeper
    private var now = 0L
    @Before fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("auto_bookkeeping", 0).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).allowMainThreadQueries().build()
        repo = LedgerRepository(db); repo.initialize(); settings = AutoSettings(context); bookkeeper = AutomaticBookkeeper(repo, settings)
        settings.setEnabled(true)
        bookkeeper.saveSource(AutoSource(NoticeParser.WECHAT, "微信", "wechat", "expense_11", "income_5", autoPost = true))
        now = System.currentTimeMillis() + 1000
    }
    @After fun close() { db.close() }
    private fun notice(text: String = "支付成功12.50元", key: String = "one", time: Long = now, pkg: String = NoticeParser.WECHAT, title: String = "微信支付") = NoticeInput(pkg, key, time, title, text)
    @Test fun automaticPostingUpdatesBalanceAndExactDeliveryIsIdempotent() = runBlocking {
        val input = notice(); val record = requireNotNull(bookkeeper.process(input, now))
        assertEquals(NoticeStatus.POSTED, record.status); assertEquals(-1250L, repo.snapshot().balance("wechat")); assertNull(bookkeeper.process(input, now + 1)); assertEquals(1, repo.snapshot().entries.size)
    }
    @Test fun deduplicationSurvivesBookkeeperRecreationAndDeletion() = runBlocking {
        val input = notice(); bookkeeper.process(input, now); repo.dao.deleteEntry(repo.snapshot().entries.single())
        val second = AutomaticBookkeeper(repo, settings)
        assertNull(second.process(input, now + 10)); assertTrue(repo.snapshot().entries.isEmpty())
    }
    @Test fun featureOffUnknownSourceAndOldNotificationsDoNothing() = runBlocking {
        assertNull(bookkeeper.process(notice(time = settings.preferences.value.enabledSince - 1), now))
        assertNull(bookkeeper.process(notice(pkg = "example.unknown"), now))
        settings.setEnabled(false); assertNull(bookkeeper.process(notice(), now)); assertTrue(repo.snapshot().entries.isEmpty())
    }
    @Test fun reviewModeDoesNotChangeBalanceUntilConfirmed() = runBlocking {
        val source = requireNotNull(repo.dao.autoSource(NoticeParser.WECHAT)); repo.dao.putAutoSource(source.copy(autoPost = false))
        val record = requireNotNull(bookkeeper.process(notice(), now)); assertEquals(NoticeStatus.PENDING, record.status); assertEquals(0L, repo.snapshot().netAssets)
        val entry = Entry("notice_" + record.id, EntryType.EXPENSE, 1250, "wechat", categoryId = "expense_0")
        bookkeeper.confirm(record.id, entry); assertEquals(-1250L, repo.snapshot().netAssets)
        assertTrue(runCatching { bookkeeper.confirm(record.id, entry) }.isFailure); assertEquals(1, repo.snapshot().entries.size)
    }
    @Test fun anotherEqualAmountIsReviewableRatherThanSilentlyDropped() = runBlocking {
        bookkeeper.process(notice(), now)
        val next = requireNotNull(bookkeeper.process(notice(key = "two", time = now + 100), now + 100))
        assertEquals(NoticeStatus.PENDING, next.status); assertEquals(1, repo.snapshot().entries.size)
    }
    @Test fun crossAppAndManualDuplicatesRequireReview() = runBlocking {
        repo.dao.putAutoSource(AutoSource(NoticeParser.ALIPAY, "支付宝", "alipay", "expense_11", "income_5", autoPost = true, enabledAt = 0))
        repo.saveEntry(Entry(type = EntryType.EXPENSE, amountCents = 1250, accountId = "cash", categoryId = "expense_0", createdAt = now))
        val record = requireNotNull(bookkeeper.process(notice(pkg = NoticeParser.ALIPAY, title = "支付宝"), now))
        assertEquals(NoticeStatus.PENDING, record.status); assertEquals(1, repo.snapshot().entries.size)
    }
    @Test fun changedNotificationCannotSilentlyRewritePostedMoney() = runBlocking {
        bookkeeper.process(notice(), now)
        val changed = requireNotNull(bookkeeper.process(notice("支付成功50元"), now + 10))
        assertEquals(NoticeStatus.PENDING, changed.status); assertEquals(-1250L, repo.snapshot().netAssets)
    }
    @Test fun ambiguousTransferCanBeConfirmedAsTransferWithoutIncome() = runBlocking {
        val record = requireNotNull(bookkeeper.process(notice("转账到账100元"), now))
        assertEquals(NoticeStatus.PENDING, record.status)
        bookkeeper.confirm(record.id, Entry("notice_" + record.id, EntryType.TRANSFER, 10000, "bank", toAccountId = "wechat"))
        val data = repo.snapshot(); assertEquals(0L, data.netAssets); assertEquals(10000L, data.balance("wechat")); assertEquals(-10000L, data.balance("bank"))
    }
    @Test fun archivedMappingFallsBackToReview() = runBlocking {
        val account = repo.snapshot().accounts.first { it.id == "wechat" }; repo.saveAccount(account.copy(archived = true))
        val record = requireNotNull(bookkeeper.process(notice(), now)); assertEquals(NoticeStatus.PENDING, record.status); assertTrue(repo.snapshot().entries.isEmpty())
    }
    @Test fun undoRevertsBalancesAndDoesNotReinsertOnRepeatedNotification() = runBlocking {
        val input = notice(); val record = requireNotNull(bookkeeper.process(input, now)); bookkeeper.undo(record.id)
        assertEquals(0L, repo.snapshot().netAssets); assertEquals(NoticeStatus.IGNORED, repo.dao.autoRecord(record.id)?.status); assertNull(bookkeeper.process(input, now + 10))
    }
    @Test fun rawNotificationTextIsNotStoredOrExported() = runBlocking {
        val privateText = "支付成功12.50元，商户私密名称，卡号6222000011112222"
        val record = requireNotNull(bookkeeper.process(notice(privateText), now))
        assertFalse(record.toString().contains("6222000011112222"))
        val backup = BackupCodec.encode(repo.snapshot()).toString(Charsets.UTF_8)
        assertFalse(backup.contains("私密名称")); assertFalse(backup.contains("6222000011112222")); assertTrue(BackupCodec.decode(backup.toByteArray()).entries.isNotEmpty())
    }
    @Test fun restorePreservesPostedLedgerButClearsDeviceSpecificAutomation() = runBlocking {
        bookkeeper.process(notice(), now); val snapshot = repo.snapshot(); repo.restore(snapshot)
        assertEquals(1, repo.snapshot().entries.size); assertNull(repo.dao.autoSource(NoticeParser.WECHAT)); assertTrue(repo.dao.recentAutoRecords(0).isEmpty())
    }
    @Test fun unrelatedIncomeAutomaticallyUpdatesConfiguredAccount() = runBlocking {
        val record = requireNotNull(bookkeeper.process(notice("收款到账1000元"), now)); assertEquals(NoticeStatus.POSTED, record.status); assertEquals(100000L, repo.snapshot().balance("wechat"))
    }
    @Test fun ignoreKeepsLedgerUnchangedAndPersistsDeduplication() = runBlocking {
        val input = notice("退款到账12.50元"); val record = requireNotNull(bookkeeper.process(input, now)); bookkeeper.ignore(record.id)
        assertEquals(NoticeStatus.IGNORED, repo.dao.autoRecord(record.id)?.status); assertTrue(repo.snapshot().entries.isEmpty()); assertNull(bookkeeper.process(input, now + 1))
    }
}
