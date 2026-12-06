package cn.suicun.money.automation

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import cn.suicun.money.SuicunApplication
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

class PaymentNotificationService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<StatusBarNotification>(capacity = 128)
    private val app get() = application as SuicunApplication

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (sbn in queue) {
                try {
                    // Check opt-in and the explicit allowlist before reading any notification text.
                    if (!app.autoSettings.preferences.value.enabled) continue
                    val source = app.repository.dao.autoSource(sbn.packageName)
                    if (source == null || !source.enabled) continue
                    val n = sbn.notification
                    if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
                    val extras = n.extras ?: continue
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(120)
                    val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()).take(4000)
                    val grouped = (extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.size ?: 0) > 1
                    app.bookkeeper.process(NoticeInput(sbn.packageName, sbn.key, sbn.postTime, title, text, grouped))
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    // Never write notification text, account numbers or credentials to logs.
                    app.autoSettings.failure()
                }
            }
        }
    }
    override fun onListenerConnected() { super.onListenerConnected(); app.autoSettings.connection(true) }
    override fun onListenerDisconnected() { app.autoSettings.connection(false); super.onListenerDisconnected() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null && app.autoSettings.preferences.value.enabled && !queue.trySend(sbn).isSuccess) app.autoSettings.failure()
    }
    override fun onDestroy() { app.autoSettings.connection(false); queue.close(); scope.cancel(); super.onDestroy() }
}
