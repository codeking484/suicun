package cn.suicun.money.automation

import cn.suicun.money.data.EntryType
import cn.suicun.money.domain.MAX_CENTS
import java.math.BigDecimal
import java.security.MessageDigest

data class NoticeInput(val packageName: String, val key: String, val postedAt: Long, val title: String, val text: String, val grouped: Boolean = false)
data class ParsedNotice(val amountCents: Long?, val type: String?, val automatic: Boolean, val reason: String)

/** Conservative local rules: a notification is a hint, never a bank transaction API. */
object NoticeParser {
    const val WECHAT = "com.tencent.mm"
    const val ALIPAY = "com.eg.android.AlipayGphone"
    private val money = Regex("(?:人民币|RMB|CNY|[¥￥])\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)|([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*元", RegexOption.IGNORE_CASE)
    private val expense = Regex("支付成功|付款成功|扣款成功|扣费成功|消费|支出|已支付|已付款|成功支付|成功付款|扣款|扣费")
    private val income = Regex("收款|收钱|到账|入账|收入|收到.*(?:元|人民币|￥|¥)")
    private val financial = Regex("支付|付款|消费|支出|扣款|扣费|收款|收钱|到账|入账|收入|退款|退还|转账|提现|充值|还款")
    private val ignore = Regex("验证码|校验码|动态口令|一次性密码|verification code|one.time password|\\bOTP\\b", RegexOption.IGNORE_CASE)
    private val unsettled = Regex("失败|取消|关闭|未支付|未付款|待支付|待付款|待收款|付款码|收款码|请付款|请支付|申请|预计|将于|提醒还款|还款提醒|账单日|到期|优惠券|红包待|可领取|满减|广告|营销")
    private val ambiguous = Regex("退款|退还|退回|转账|转入|转出|提现|充值|还款|借款|贷款|冻结|解冻|冲正|撤销|原价|优惠|合计|累计|总计|账单|月结|本月|今日共|多笔|余额宝|收益")
    private val foreignCurrency = Regex("美元|港币|港元|欧元|日元|英镑|USD|HKD|EUR|JPY|GBP|\\$", RegexOption.IGNORE_CASE)

    fun parse(input: NoticeInput, exactTitle: String = ""): ParsedNotice? {
        val title = input.title.trim().take(120)
        val body = input.text.take(4000)
        val text = title + "\n" + body
        if (ignore.containsMatchIn(text) || !financial.containsMatchIn(text)) return null
        // Ordinary chat messages are never treated as WeChat payment receipts.
        val trustedTitle = when (input.packageName) {
            WECHAT -> title in setOf("微信支付", "微信收款助手", "微信收款商业版", "微信支付商家助手")
            ALIPAY -> title in setOf("支付宝", "支付成功", "付款成功", "收款到账", "收钱到账", "收款成功", "交易提醒")
            else -> exactTitle.isNotBlank() && title == exactTitle.trim()
        }
        if (input.packageName == WECHAT && !trustedTitle) return null
        if (exactTitle.isNotBlank() && title != exactTitle.trim()) return null
        if (unsettled.containsMatchIn(text) || foreignCurrency.containsMatchIn(text)) return null
        val amounts = money.findAll(text).mapNotNull { match ->
            val prefix = text.substring((match.range.first - 18).coerceAtLeast(0), match.range.first)
            if (Regex("(?:余额|可用额度|剩余额度)[^，。;；\\n]{0,12}$").containsMatchIn(prefix)) return@mapNotNull null
            val raw = match.groupValues[1].ifBlank { match.groupValues[2] }
            if (!Regex("(?:[0-9]+|[1-9][0-9]{0,2}(?:,[0-9]{3})+)(?:\\.[0-9]{1,2})?").matches(raw)) return@mapNotNull null
            runCatching { BigDecimal(raw.replace(",", "")).movePointRight(2).longValueExact() }.getOrNull()?.takeIf { it in 1..MAX_CENTS }
        }.toList()
        if (amounts.isEmpty()) return null
        val hasExpense = expense.containsMatchIn(text)
        val hasIncome = income.containsMatchIn(text)
        val type = when { hasExpense && !hasIncome -> EntryType.EXPENSE; hasIncome && !hasExpense -> EntryType.INCOME; else -> null }
        val unique = amounts.distinct()
        val signed = Regex("[-−]\\s*(?:[¥￥]|人民币)\\s*[0-9]|[¥￥]\\s*[-−]\\s*[0-9]|(?<![0-9])[-−]\\s*[0-9]+(?:\\.[0-9]+)?元").containsMatchIn(text)
        val amount = if (signed) null else unique.singleOrNull()
        val reason = when {
            input.grouped -> "合并通知，需要确认具体交易"
            ambiguous.containsMatchIn(text) -> "退款、转账或其他特殊交易，需要确认记账方式"
            signed -> "通知包含带符号金额，请确认金额与方向"
            amount == null -> "通知包含多个金额，请确认实际发生额"
            type == null -> "收支方向不明确，请确认"
            !trustedTitle -> "通知标题未匹配可信模板，请确认来源"
            else -> "明确的人民币收支通知"
        }
        return ParsedNotice(amount, type, !input.grouped && !ambiguous.containsMatchIn(text) && amount != null && type != null && trustedTitle, reason)
    }

    fun hash(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
}
