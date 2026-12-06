package cn.suicun.money

import cn.suicun.money.automation.*
import cn.suicun.money.data.EntryType
import org.junit.Assert.*
import org.junit.Test

class NoticeParserTest {
    private fun parse(body: String, title: String = "微信支付", pkg: String = NoticeParser.WECHAT, exact: String = "", grouped: Boolean = false) = NoticeParser.parse(NoticeInput(pkg, "test", 0, title, body, grouped), exact)
    @Test fun recognizesExpenseAndIgnoresAccountBalance() {
        val result = requireNotNull(parse("支付成功，付款￥12.50，余额人民币999.00元"))
        assertEquals(1250L, result.amountCents); assertEquals(EntryType.EXPENSE, result.type); assertTrue(result.automatic)
    }
    @Test fun recognizesIncomeWithThousandsSeparator() {
        val result = requireNotNull(parse("收款到账人民币1,234.56元"))
        assertEquals(123456L, result.amountCents); assertEquals(EntryType.INCOME, result.type); assertTrue(result.automatic)
    }
    @Test fun ignoresOrdinaryChatEvenWhenItMentionsPayment() { assertNull(parse("支付成功，付款12.50元", title = "朋友小明")) }
    @Test fun ignoresVerificationMessages() { assertNull(parse("验证码123456，消费人民币100.00元")); assertNull(parse("OTP 987654 支付12元")) }
    @Test fun ignoresUnsettledAndPromotionalMessages() {
        listOf("支付失败12元", "待支付12元", "预计收入100元", "领取优惠券支付10元", "已取消付款10元").forEach { assertNull(it, parse(it)) }
    }
    @Test fun doesNotTreatForeignCurrencyAsRenminbi() { assertNull(parse("支付成功，美元12.00，折合人民币85元")); assertNull(parse("支付成功 USD 12.00")) }
    @Test fun refundsTransfersAndWithdrawalsRequireReview() {
        listOf("退款到账12元", "转账到账12元", "提现到账12元", "还款成功12元", "收益到账12元").forEach { assertFalse(it, requireNotNull(parse(it)).automatic) }
    }
    @Test fun multipleAmountsRequireAmountConfirmation() {
        val result = requireNotNull(parse("支付成功20元，另付5元")); assertNull(result.amountCents); assertFalse(result.automatic)
    }
    @Test fun invalidAmountsAreNeverRoundedOrGuessed() {
        listOf("支付成功￥1.234", "支付成功￥1,23.00", "支付成功0元", "支付成功1000000000元", "支付成功，金额已隐藏").forEach { assertNull(it, parse(it)) }
    }
    @Test fun customSourcesNeedExactTitleForAutomaticPosting() {
        assertFalse(requireNotNull(parse("消费人民币10元", "银行动账", "example.bank")).automatic)
        assertTrue(requireNotNull(parse("消费人民币10元", "银行动账", "example.bank", "银行动账")).automatic)
        assertNull(parse("消费人民币10元", "银行营销", "example.bank", "银行动账"))
    }
    @Test fun groupedNotificationsAlwaysRequireReview() { assertFalse(requireNotNull(parse("支付成功12元", grouped = true)).automatic) }
    @Test fun statementsCannotBeMistakenForNewSpending() { assertFalse(requireNotNull(parse("本期账单消费人民币2000元")).automatic) }
    @Test fun mixedIncomeAndExpenseNeedsDirectionConfirmation() { val result = requireNotNull(parse("收入支出变动12元")); assertNull(result.type); assertFalse(result.automatic) }
    @Test fun signedAmountsRequireConfirmationRatherThanLosingTheirSign() { val result = requireNotNull(parse("支付成功，金额-12元")); assertNull(result.amountCents); assertFalse(result.automatic) }
    @Test fun alipayRequiresSupportedTitleToAutoPost() {
        assertTrue(requireNotNull(parse("成功付款88.80元", "支付宝", NoticeParser.ALIPAY)).automatic)
        assertFalse(requireNotNull(parse("成功付款88.80元", "好友消息", NoticeParser.ALIPAY)).automatic)
    }
}
