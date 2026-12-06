package cn.suicun.money.data

import android.util.Base64
import cn.suicun.money.domain.MAX_CENTS
import cn.suicun.money.domain.plainMoney
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.LocalDate
import java.time.YearMonth
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCodec {
    const val MAX_BYTES = 20 * 1024 * 1024
    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().apply { pairs.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
    private fun <T> array(list: List<T>, encode: (T) -> JSONObject) = JSONArray().apply { list.forEach { put(encode(it)) } }
    fun encode(data: LedgerData, password: String? = null): ByteArray {
        validate(data)
        val payload = obj(
            "accounts" to array(data.accounts) { obj("id" to it.id, "name" to it.name, "kind" to it.kind, "openingCents" to it.openingCents, "archived" to it.archived) },
            "categories" to array(data.categories) { obj("id" to it.id, "name" to it.name, "type" to it.type, "icon" to it.icon, "colorIndex" to it.colorIndex, "archived" to it.archived) },
            "entries" to array(data.entries) { obj("id" to it.id, "type" to it.type, "amountCents" to it.amountCents, "accountId" to it.accountId, "toAccountId" to it.toAccountId, "categoryId" to it.categoryId, "date" to it.date, "note" to it.note, "createdAt" to it.createdAt) },
            "goals" to array(data.goals) { obj("id" to it.id, "name" to it.name, "targetCents" to it.targetCents, "deadline" to it.deadline, "colorIndex" to it.colorIndex, "note" to it.note) },
            "goalEvents" to array(data.goalEvents) { obj("id" to it.id, "goalId" to it.goalId, "amountCents" to it.amountCents, "date" to it.date, "note" to it.note, "createdAt" to it.createdAt) },
            "budgets" to array(data.budgets) { obj("id" to it.id, "month" to it.month, "categoryId" to it.categoryId, "amountCents" to it.amountCents) },
            "rules" to array(data.rules) { obj("id" to it.id, "title" to it.title, "type" to it.type, "amountCents" to it.amountCents, "accountId" to it.accountId, "categoryId" to it.categoryId, "dayOfMonth" to it.dayOfMonth, "nextDate" to it.nextDate, "enabled" to it.enabled) }
        )
        val envelope = obj("format" to "suicun", "version" to 1, "exportedAt" to System.currentTimeMillis(), "encrypted" to (password != null))
        if (password != null) {
            require(password.length in 8..128) { "备份密码需为 8–128 个字符" }
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, nonce))
            cipher.updateAAD("suicun-backup-v1".toByteArray())
            envelope.put("salt", b64(salt)).put("nonce", b64(nonce)).put("ciphertext", b64(cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))))
        } else envelope.put("data", payload)
        return envelope.toString().toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) { "备份文件超过 20 MB，请先导出 CSV 分别保存" } }
    }
    fun encrypted(bytes: ByteArray): Boolean = envelope(bytes).getBoolean("encrypted")
    private fun envelope(bytes: ByteArray): JSONObject {
        require(bytes.size <= MAX_BYTES) { "备份文件不能超过 20 MB" }
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        require(json.getString("format") == "suicun" && json.getInt("version") == 1) { "不支持这个备份格式或版本" }
        return json
    }
    fun decode(bytes: ByteArray, password: String? = null): LedgerData {
        val root = envelope(bytes)
        val payload = if (root.getBoolean("encrypted")) {
            require(!password.isNullOrEmpty() && password.length <= 128) { "请输入备份密码" }
            val salt = unb64(root.getString("salt")); val nonce = unb64(root.getString("nonce"))
            require(salt.size == 16 && nonce.size == 12) { "备份文件已损坏" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, nonce))
            cipher.updateAAD("suicun-backup-v1".toByteArray())
            try { JSONObject(cipher.doFinal(unb64(root.getString("ciphertext"))).toString(Charsets.UTF_8)) }
            catch (_: AEADBadTagException) { throw IllegalArgumentException("密码不正确，或备份文件已损坏") }
        } else root.getJSONObject("data")
        val data = LedgerData(
            accounts = rows(payload, "accounts") { Account(it.s("id"), it.s("name"), it.s("kind"), it.l("openingCents"), it.getBoolean("archived")) },
            categories = rows(payload, "categories") { Category(it.s("id"), it.s("name"), it.s("type"), it.s("icon"), it.i("colorIndex"), it.getBoolean("archived")) },
            entries = rows(payload, "entries") { Entry(it.s("id"), it.s("type"), it.l("amountCents"), it.s("accountId"), it.ns("toAccountId"), it.ns("categoryId"), it.l("date"), it.s("note"), it.l("createdAt")) },
            goals = rows(payload, "goals") { Goal(it.s("id"), it.s("name"), it.l("targetCents"), if (it.isNull("deadline")) null else it.l("deadline"), it.i("colorIndex"), it.s("note")) },
            goalEvents = rows(payload, "goalEvents") { GoalEvent(it.s("id"), it.s("goalId"), it.l("amountCents"), it.l("date"), it.s("note"), it.l("createdAt")) },
            budgets = rows(payload, "budgets") { Budget(it.s("id"), it.s("month"), it.s("categoryId"), it.l("amountCents")) },
            rules = rows(payload, "rules") { RecurringRule(it.s("id"), it.s("title"), it.s("type"), it.l("amountCents"), it.s("accountId"), it.s("categoryId"), it.i("dayOfMonth"), it.l("nextDate"), it.getBoolean("enabled")) }, ready = true
        )
        validate(data)
        return data
    }
    fun validate(d: LedgerData) {
        fun ids(values: List<String>) { require(values.size <= 100_000 && values.distinct().size == values.size && values.all { it.isNotBlank() && it.length <= 160 }) { "备份中存在无效或重复编号" } }
        ids(d.accounts.map { it.id }); ids(d.categories.map { it.id }); ids(d.entries.map { it.id }); ids(d.goals.map { it.id }); ids(d.goalEvents.map { it.id }); ids(d.budgets.map { it.id }); ids(d.rules.map { it.id })
        require(d.accounts.isNotEmpty() && d.accounts.any { !it.archived }) { "备份没有有效账户" }
        require(listOf(EntryType.INCOME, EntryType.EXPENSE).all { t -> d.categories.any { it.type == t && !it.archived } }) { "备份缺少收支分类" }
        val accountIds = d.accounts.map { it.id }.toSet(); val categories = d.categories.associateBy { it.id }; val goalIds = d.goals.map { it.id }.toSet()
        fun date(value: Long) { require(value in LocalDate.of(1900, 1, 1).toEpochDay()..LocalDate.of(2200, 12, 31).toEpochDay()) { "备份中的日期无效" } }
        d.accounts.forEach { require(it.name.isNotBlank() && it.name.length <= 20 && it.openingCents in -MAX_CENTS..MAX_CENTS && it.kind in listOf("BANK", "CASH", "WALLET", "CREDIT", "OTHER")) { "账户数据无效" } }
        d.categories.forEach { require(it.name.isNotBlank() && it.name.length <= 12 && it.type in listOf(EntryType.INCOME, EntryType.EXPENSE) && it.icon.length <= 40 && it.colorIndex in 0..5) { "分类数据无效" } }
        d.entries.forEach { e ->
            require(e.accountId in accountIds && e.amountCents in 1..MAX_CENTS && e.note.length <= 500) { "流水数据无效" }; date(e.date)
            when (e.type) {
                EntryType.TRANSFER -> require(e.toAccountId in accountIds && e.accountId != e.toAccountId && e.categoryId == null) { "转账数据无效" }
                EntryType.INCOME, EntryType.EXPENSE -> require(categories[e.categoryId]?.type == e.type && e.toAccountId == null) { "流水分类不匹配" }
                else -> error("流水类型无效")
            }
        }
        d.goals.forEach { require(it.name.isNotBlank() && it.name.length <= 24 && it.targetCents in 1..MAX_CENTS && it.note.length <= 500 && it.colorIndex in 0..5) { "存钱目标无效" }; it.deadline?.let(::date) }
        d.goalEvents.forEach { require(it.goalId in goalIds && it.amountCents != 0L && it.amountCents in -MAX_CENTS..MAX_CENTS && it.note.length <= 500) { "存钱记录无效" }; date(it.date) }
        require(d.goalEvents.groupBy { it.goalId }.values.all { events -> events.sumOf { it.amountCents } >= 0 }) { "存钱余额不能小于 0" }
        d.budgets.forEach { require(it.amountCents in 1..MAX_CENTS && it.id == "${it.month}|${it.categoryId}" && (it.categoryId == "*" || categories[it.categoryId]?.type == EntryType.EXPENSE)) { "预算数据无效" }; require(YearMonth.parse(it.month).year in 1900..2200) }
        d.rules.forEach { require(it.title.isNotBlank() && it.title.length <= 40 && it.type in listOf(EntryType.EXPENSE, EntryType.INCOME) && it.amountCents in 1..MAX_CENTS && it.accountId in accountIds && categories[it.categoryId]?.type == it.type && it.dayOfMonth in 1..31) { "定期账单无效" }; date(it.nextDate) }
    }
    fun csv(d: LedgerData): ByteArray {
        fun cell(s: String): String { val safe = if (s.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$s" else s; return "\"${safe.replace("\"", "\"\"")}\"" }
        val lines = mutableListOf("日期,类型,金额（元）,分类,账户,转入账户,备注")
        d.entries.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.createdAt }).forEach { e ->
            lines += listOf(LocalDate.ofEpochDay(e.date).toString(), when(e.type) { EntryType.INCOME -> "收入"; EntryType.EXPENSE -> "支出"; else -> "转账" }, plainMoney(e.amountCents), d.category(e.categoryId)?.name ?: "转账", d.accountName(e.accountId), e.toAccountId?.let { d.accountName(it) } ?: "", e.note).joinToString(",") { cell(it) }
        }
        return ("\uFEFF" + lines.joinToString("\r\n")).toByteArray(Charsets.UTF_8)
    }
    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 210_000, 256)
        return try { SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") } finally { spec.clearPassword() }
    }
    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(value: String) = Base64.decode(value, Base64.NO_WRAP)
    private fun JSONObject.s(key: String) = getString(key)
    private fun JSONObject.ns(key: String) = if (isNull(key)) null else getString(key)
    private fun JSONObject.l(key: String): Long = get(key).toString().toLongOrNull() ?: error("数字格式无效")
    private fun JSONObject.i(key: String): Int = l(key).also { require(it in Int.MIN_VALUE..Int.MAX_VALUE) }.toInt()
    private fun <T> rows(json: JSONObject, name: String, decode: (JSONObject) -> T): List<T> { val a = json.getJSONArray(name); require(a.length() <= 100_000) { "备份记录过多" }; return (0 until a.length()).map { decode(a.getJSONObject(it)) } }
}
