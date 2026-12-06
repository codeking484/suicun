package cn.suicun.money

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.suicun.money.data.*
import cn.suicun.money.automation.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import java.io.File
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AppUiTest {
    private val mainThread = object : TestWatcher() {
        override fun starting(description: Description) { Dispatchers.setMain(Handler(Looper.getMainLooper()).asCoroutineDispatcher()) }
        override fun finished(description: Description) { Dispatchers.resetMain() }
    }
    val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(mainThread).around(compose)
    private val repo get() = (compose.activity.application as SuicunApplication).repository
    @Before fun waitForApp() {
        try { compose.waitUntil(30_000) { compose.onAllNodesWithTag("nav_home").fetchSemanticsNodes().isNotEmpty() } }
        catch (error: Throwable) {
            println("Activity lifecycle: ${compose.activity.lifecycle.currentState}")
            val model = androidx.lifecycle.ViewModelProvider(compose.activity)[LedgerViewModel::class.java]
            println("Initialization error: ${model.initializationError.value}")
            println("Data readiness: ${model.data.value.ready}")
            println(compose.onRoot().printToString())
            throw error
        }
    }
    @After fun closeDatabaseAndScopes() {
        val database = (compose.activity.application as SuicunApplication).database
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        database.close()
    }
    @Test fun completeLedgerSavingsScreensAndRecreation() {
        notificationConsentReviewPostingAndUndoThroughRealScreens()
        recordsExpenseAndTransferThroughRealForms()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("amount_input").fetchSemanticsNodes().isEmpty() }
        runBlocking { repo.restore(repo.snapshot().copy(entries = emptyList())) }
        createsGoalAndDepositWithoutChangingLedgerAssets()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("amount_input").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("nav_home").performClick()
        capturesActualAppScreens()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("nav_home").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(TestLedger.sample().entries.size, runBlocking { repo.snapshot().entries.size })
    }
    private fun notificationConsentReviewPostingAndUndoThroughRealScreens() {
        val app = compose.activity.application as SuicunApplication
        assertFalse(app.autoSettings.preferences.value.enabled)
        compose.onNodeWithTag("nav_mine").performClick()
        compose.onNodeWithText("自动记账").performScrollTo().performClick()
        compose.onNodeWithTag("automation_switch").performClick()
        assertFalse(app.autoSettings.preferences.value.enabled)
        compose.onNodeWithText("同意并开启").performClick()
        compose.waitUntil(10_000) { app.autoSettings.preferences.value.enabled }
        compose.onNodeWithText("添加来源").performScrollTo().performClick()
        compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(10_000) { runBlocking { repo.dao.autoSource(NoticeParser.WECHAT) != null } }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("save_button").fetchSemanticsNodes().isEmpty() }
        dismissMessages()
        val record = runBlocking { requireNotNull(app.bookkeeper.process(NoticeInput(NoticeParser.WECHAT, "ui-review", System.currentTimeMillis(), "微信支付", "支付成功12.50元"))) }
        assertEquals(NoticeStatus.PENDING, record.status)
        assertTrue(runBlocking { repo.snapshot().entries.isEmpty() })
        compose.waitUntil(10_000) { compose.onAllNodesWithText("待确认 1 条").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("automation_list").performScrollToIndex(5)
        compose.onNodeWithText("核对入账").performClick()
        try { compose.waitUntil(10_000) { compose.onNodeWithTag("save_button").isDisplayed() } }
        catch (error: Throwable) { compose.onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { println(compose.onAllNodes(isRoot())[it].printToString()) }; throw error }
        compose.onNodeWithText("确认通知记账").assertExists()
        compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(10_000) { runBlocking { repo.snapshot().entries.size == 1 } }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("save_button").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("已入账").performScrollTo().performClick()
        compose.onNodeWithText("撤销入账").performScrollTo().performClick()
        compose.onNodeWithText("确认撤销").performClick()
        compose.waitUntil(10_000) { runBlocking { repo.snapshot().entries.isEmpty() } }
        assertEquals(NoticeStatus.IGNORED, runBlocking { repo.dao.autoRecord(record.id)?.status })
        runBlocking {
            val source = requireNotNull(repo.dao.autoSource(NoticeParser.WECHAT))
            app.bookkeeper.saveSource(source.copy(autoPost = true))
            app.bookkeeper.process(NoticeInput(NoticeParser.WECHAT, "ui-auto-income", System.currentTimeMillis(), "微信支付", "收款到账128.80元"))
        }
        compose.waitUntil(10_000) { runBlocking { repo.snapshot().entries.size == 1 } }
        assertEquals(12880L, runBlocking { repo.snapshot().balance("wechat") })
        dismissMessages()
        compose.onNodeWithTag("automation_list").performScrollToIndex(0)
        compose.waitForIdle(); shot("07-auto-bookkeeping")
        compose.onNodeWithTag("automation_list").performScrollToIndex(4)
        compose.waitForIdle(); shot("08-auto-results")
        compose.onNodeWithTag("automation_list").performScrollToNode(hasText("测试一条通知文本（不入账）"))
        compose.onNodeWithText("测试一条通知文本（不入账）").performClick()
        compose.onNodeWithText("通知内容").performTextInput("支付成功，付款12.50元")
        compose.onNodeWithText("¥ 12.50 · 支出").assertIsDisplayed()
        assertEquals(1, runBlocking { repo.snapshot().entries.size })
        compose.onNodeWithTag("save_button").performClick()
        app.autoSettings.setEnabled(false)
        runBlocking { repo.restore(repo.snapshot().copy(entries = emptyList())) }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("nav_home").performClick()
    }
    private fun dismissMessages() {
        repeat(5) {
            compose.waitForIdle()
            if (compose.onAllNodesWithContentDescription("关闭提示").fetchSemanticsNodes().isNotEmpty()) compose.onNodeWithContentDescription("关闭提示").performClick()
        }
    }
    private fun recordsExpenseAndTransferThroughRealForms() {
        val originalAssets = runBlocking { repo.snapshot().netAssets }
        compose.onNodeWithTag("add_entry").performClick()
        compose.onNodeWithTag("amount_input").performTextInput("0.1+0.2")
        compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(15_000) { runBlocking { repo.snapshot().entries.size == 1 } }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("amount_input").fetchSemanticsNodes().isEmpty() }
        assertEquals(30L, runBlocking { repo.snapshot().entries.single().amountCents })
        compose.onNodeWithTag("add_entry").performClick(); compose.onNodeWithText("转账", useUnmergedTree = false).performClick()
        compose.onNodeWithTag("amount_input").performTextInput("100"); compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(15_000) { runBlocking { repo.snapshot().entries.size == 2 } }
        val d = runBlocking { repo.snapshot() }; assertEquals(originalAssets - 30, d.netAssets); assertEquals(1, d.entries.count { it.type == EntryType.TRANSFER })
    }
    private fun createsGoalAndDepositWithoutChangingLedgerAssets() {
        compose.onNodeWithTag("nav_savings").performClick(); compose.onNodeWithText("新目标").performClick()
        compose.onNodeWithText("心愿名称").performTextInput("测试心愿"); compose.onNodeWithTag("amount_input").performTextInput("1000"); compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(15_000) { runBlocking { repo.snapshot().goals.size == 1 } }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("amount_input").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("测试心愿").performClick(); compose.onNodeWithText("存一笔").performClick(); compose.onNodeWithTag("amount_input").performTextInput("200"); compose.onNodeWithTag("save_button").performClick()
        compose.waitUntil(15_000) { runBlocking { repo.snapshot().goalEvents.size == 1 } }
        val d = runBlocking { repo.snapshot() }; assertEquals(20000L, d.saved(d.goals.single().id)); assertEquals(0L, d.netAssets)
    }
    private fun capturesActualAppScreens() {
        runBlocking { repo.restore(TestLedger.sample()) }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("每一笔，都算数").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle(); shot("01-home")
        compose.onNodeWithTag("nav_records").performClick(); compose.waitForIdle(); shot("02-records")
        compose.onNodeWithTag("nav_savings").performClick(); compose.waitForIdle(); shot("03-savings")
        compose.onNodeWithTag("nav_stats").performClick(); compose.waitForIdle(); shot("04-statistics")
        compose.onNodeWithTag("nav_mine").performClick(); compose.waitForIdle(); shot("05-settings")
        compose.onNodeWithText("深色").performScrollTo().performClick(); compose.waitForIdle(); compose.onNodeWithTag("nav_home").performClick(); compose.waitForIdle(); shot("06-dark-home")
    }
    private fun shot(name: String) {
        val dir = File(requireNotNull(System.getProperty("suicun.screenshotDir"))); dir.mkdirs()
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
}
