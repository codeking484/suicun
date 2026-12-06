package cn.suicun.money

import cn.suicun.money.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCodecTest {
    @Test fun plainBackupRoundTripsEveryTable() { val data = TestLedger.sample(); assertEquals(data, BackupCodec.decode(BackupCodec.encode(data))) }
    @Test fun encryptedBackupRoundTripsAndContainsNoPlaintextNames() { val data = TestLedger.sample(); val bytes = BackupCodec.encode(data, "test-password-2026"); assertTrue(BackupCodec.encrypted(bytes)); assertFalse(bytes.toString(Charsets.UTF_8).contains("招商")); assertEquals(data, BackupCodec.decode(bytes, "test-password-2026")) }
    @Test fun wrongPasswordAndTamperedCiphertextAreRejected() {
        val bytes = BackupCodec.encode(TestLedger.sample(), "correct-password"); assertTrue(runCatching { BackupCodec.decode(bytes, "wrong-password") }.isFailure)
        val json = JSONObject(bytes.toString(Charsets.UTF_8)); val ciphertext = json.getString("ciphertext"); json.put("ciphertext", (if (ciphertext[0] == 'A') "B" else "A") + ciphertext.drop(1)); assertTrue(runCatching { BackupCodec.decode(json.toString().toByteArray(), "correct-password") }.isFailure)
    }
    @Test fun duplicateIdsMissingReferencesAndInvalidDatesAreRejected() { val d = TestLedger.sample(); assertTrue(runCatching { BackupCodec.validate(d.copy(accounts = d.accounts + d.accounts.first())) }.isFailure); assertTrue(runCatching { BackupCodec.validate(d.copy(entries = d.entries.map { it.copy(accountId = "missing") })) }.isFailure); assertTrue(runCatching { BackupCodec.validate(d.copy(goalEvents = d.goalEvents.map { it.copy(date = Long.MAX_VALUE) })) }.isFailure) }
    @Test fun unknownVersionAndOversizedInputAreRejected() { val json = JSONObject(BackupCodec.encode(TestLedger.sample()).toString(Charsets.UTF_8)).put("version", 99); assertTrue(runCatching { BackupCodec.decode(json.toString().toByteArray()) }.isFailure); assertTrue(runCatching { BackupCodec.decode(ByteArray(BackupCodec.MAX_BYTES + 1)) }.isFailure) }
    @Test fun csvEscapesQuotesNewlinesAndSpreadsheetFormulas() { val d = TestLedger.sample().copy(entries = listOf(Entry(type = EntryType.EXPENSE, amountCents = 1234, accountId = "cash", categoryId = "expense_0", note = "=HYPERLINK(\"x\")\n第二行"))); val text = BackupCodec.csv(d).toString(Charsets.UTF_8); assertTrue(text.startsWith("\uFEFF")); assertTrue(text.contains("'" + "=HYPERLINK(\"\"x\"\")")); assertTrue(text.contains("12.34")) }
}
