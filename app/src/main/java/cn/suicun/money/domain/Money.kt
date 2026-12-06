package cn.suicun.money.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

const val MAX_CENTS = 99_999_999_999L
fun money(cents: Long, hidden: Boolean = false): String = if (hidden) "••••" else DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.CHINA)).format(BigDecimal.valueOf(cents, 2))
fun plainMoney(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()

/** Decimal-only arithmetic. Floating-point values never enter stored ledger amounts. */
object MoneyMath {
    fun cents(expression: String, allowNegative: Boolean = false): Long {
        val normalized = expression.trim().replace('×', '*').replace('÷', '/').replace('−', '-').replace("，", "").replace(",", "").replace("￥", "").replace("¥", "")
        require(normalized.isNotBlank()) { "请输入金额" }
        require(normalized.length <= 100) { "算式太长了" }
        val result = Parser(normalized).parse().setScale(2, RoundingMode.HALF_UP)
        require(result.abs() <= BigDecimal.valueOf(MAX_CENTS, 2)) { "金额超出可记录范围" }
        val value = result.movePointRight(2).longValueExact()
        require(allowNegative || value > 0) { "金额需要大于 0" }
        return value
    }
    private class Parser(val text: String) {
        var pos = 0
        fun skip() { while (pos < text.length && text[pos].isWhitespace()) pos++ }
        fun eat(c: Char): Boolean { skip(); return if (pos < text.length && text[pos] == c) { pos++; true } else false }
        fun parse(): BigDecimal { val value = expression(); skip(); require(pos == text.length) { "请检查金额或算式" }; return value }
        fun expression(): BigDecimal { var value = term(); while (true) { value = when { eat('+') -> value + term(); eat('-') -> value - term(); else -> return value }; checkSize(value) } }
        fun term(): BigDecimal { var value = factor(); while (true) { value = when { eat('*') -> value * factor(); eat('/') -> { val divisor = factor(); require(divisor.compareTo(BigDecimal.ZERO) != 0) { "不能除以 0" }; value.divide(divisor, 12, RoundingMode.HALF_UP) }; else -> return value }; checkSize(value) } }
        fun factor(): BigDecimal {
            if (eat('+')) return factor()
            if (eat('-')) return factor().negate()
            if (eat('(')) { val value = expression(); require(eat(')')) { "括号不完整" }; return value }
            skip(); val start = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
            require(pos > start) { "请检查金额或算式" }
            return text.substring(start, pos).toBigDecimalOrNull()?.also { checkSize(it) } ?: error("金额格式不正确")
        }
        fun checkSize(value: BigDecimal) { require(value.abs() < BigDecimal("100000000000000000")) { "算式结果过大" } }
    }
}
