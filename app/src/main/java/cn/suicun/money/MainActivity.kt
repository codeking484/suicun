package cn.suicun.money

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.suicun.money.ui.*

class MainActivity : FragmentActivity() {
    private val model: LedgerViewModel by viewModels()
    private var locked by mutableStateOf(false)
    private var authenticating = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked = model.preferences.value.appLock
        setContent {
            val preferences by model.preferences.collectAsStateWithLifecycle()
            val dark = preferences.theme == "DARK" || (preferences.theme == "SYSTEM" && isSystemInDarkTheme())
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            LaunchedEffect(preferences.appLock) {
                if (preferences.appLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            SuicunTheme(preferences.theme) {
                if (locked) LockScreen { authenticate { locked = false } }
                else SuicunApp(model) { enable ->
                    if (!enable) authenticate { model.updatePreferences(model.preferences.value.copy(appLock = false)) }
                    else authenticate { model.updatePreferences(model.preferences.value.copy(appLock = true)) }
                }
            }
        }
    }
    override fun onStart() { super.onStart(); model.onForeground() }
    override fun onStop() { super.onStop(); if (model.preferences.value.appLock) locked = true }
    private fun authenticate(success: () -> Unit) {
        if (authenticating) return
        val allowed = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            android.widget.Toast.makeText(this, "请先在系统设置中设置锁屏密码或录入指纹，再使用应用锁", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        authenticating = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authenticating = false; success() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authenticating = false }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("解锁穗存").setSubtitle("使用指纹、面容或系统锁屏密码验证").setAllowedAuthenticators(allowed).build())
    }
}
