package cn.suicun.money

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import cn.suicun.money.automation.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationServiceTest {
    @Test fun realListenerCallbackPostsOneEntryAndIgnoresRepeatedDelivery() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as SuicunApplication
        app.repository.initialize(); app.autoSettings.setEnabled(true)
        app.bookkeeper.saveSource(AutoSource(NoticeParser.WECHAT, "微信", "wechat", "expense_11", "income_5", autoPost = true))
        val controller = Robolectric.buildService(PaymentNotificationService::class.java).create()
        val service = controller.get()
        try {
            service.onListenerConnected(); assertTrue(app.autoSettings.preferences.value.connected)
            val n = Notification.Builder(context, "payment").setContentTitle("微信支付").setContentText("支付成功18.80元").setSmallIcon(android.R.drawable.ic_dialog_info).build()
            val sbn = StatusBarNotification(NoticeParser.WECHAT, NoticeParser.WECHAT, 1, null, android.os.Process.myUid(), 0, 0, n, android.os.Process.myUserHandle(), System.currentTimeMillis())
            service.onNotificationPosted(sbn); service.onNotificationPosted(sbn)
            val deadline = System.currentTimeMillis() + 10_000
            while (app.repository.snapshot().entries.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(25)
            assertEquals(1, app.repository.snapshot().entries.size)
            assertEquals(-1880L, app.repository.snapshot().balance("wechat"))
        } finally { controller.destroy(); app.database.close() }
    }
}
