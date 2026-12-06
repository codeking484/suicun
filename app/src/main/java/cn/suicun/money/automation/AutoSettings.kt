package cn.suicun.money.automation

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AutoPreferences(val enabled: Boolean = false, val enabledSince: Long = 0, val connected: Boolean = false, val error: String? = null)

class AutoSettings(context: Context) {
    private val prefs = context.getSharedPreferences("auto_bookkeeping", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(AutoPreferences(prefs.getBoolean("enabled", false), prefs.getLong("since", 0)))
    val preferences = state.asStateFlow()
    fun setEnabled(enabled: Boolean) {
        val since = if (enabled && !state.value.enabled) System.currentTimeMillis() else state.value.enabledSince
        prefs.edit(commit = true) { putBoolean("enabled", enabled); putLong("since", since) }
        state.value = state.value.copy(enabled = enabled, enabledSince = since, error = null)
    }
    fun connection(connected: Boolean) { state.value = state.value.copy(connected = connected) }
    fun failure() { state.value = state.value.copy(error = "有通知未能处理，请检查存储空间并重新打开自动记账。") }
    companion object {
        fun hasAccess(context: Context): Boolean {
            val expected = ComponentName(context, PaymentNotificationService::class.java)
            return Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
