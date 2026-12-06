package cn.suicun.money

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import cn.suicun.money.data.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @Test fun versionOneLedgerUpgradesWithoutDataLossAndCanReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-1-2.db"
        context.deleteDatabase(name)
        val schema = JSONObject(File(requireNotNull(System.getProperty("suicun.schemaDir")), "cn.suicun.money.data.LedgerDatabase/1.json").readText()).getJSONObject("database")
        val helper = FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                val entities = schema.getJSONArray("entities")
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i); val table = entity.getString("tableName")
                    db.execSQL(entity.getString("createSql").replace("$" + "{TABLE_NAME}", table))
                    val indices = entity.optJSONArray("indices") ?: org.json.JSONArray()
                    for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("$" + "{TABLE_NAME}", table))
                }
                db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                db.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES(42,?)", arrayOf(schema.getString("identityHash")))
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }).build())
        val old = helper.writableDatabase
        old.execSQL("INSERT INTO accounts VALUES('cash','旧账户','CASH',10000,0)")
        old.execSQL("INSERT INTO categories VALUES('food','餐饮','EXPENSE','food',0,0)")
        old.execSQL("INSERT INTO categories VALUES('salary','工资','INCOME','work',0,0)")
        old.execSQL("INSERT INTO entries VALUES('old-entry','EXPENSE',1200,'cash',NULL,'food',20000,'旧流水',1)")
        old.execSQL("INSERT INTO goals VALUES('goal','旧目标',50000,NULL,0,'')")
        old.execSQL("INSERT INTO goal_events VALUES('event','goal',1000,20000,'',1)")
        old.execSQL("INSERT INTO budgets VALUES('2026-12|*','2026-12','*',100000)")
        old.execSQL("INSERT INTO recurring_rules VALUES('rule','旧账单','EXPENSE',500,'cash','food',1,21000,0)")
        helper.close()
        var database = Room.databaseBuilder(context, LedgerDatabase::class.java, name).addMigrations(LedgerDatabase.MIGRATION_1_2).allowMainThreadQueries().build()
        try {
            val data = LedgerRepository(database).snapshot()
            assertEquals(8800L, data.balance("cash")); assertEquals("旧流水", data.entries.single().note)
            assertEquals(1000L, data.saved("goal")); assertEquals(1, data.budgets.size); assertEquals(1, data.rules.size)
            assertNull(database.dao().autoSource("example.app"))
            database.close()
            database = Room.databaseBuilder(context, LedgerDatabase::class.java, name).addMigrations(LedgerDatabase.MIGRATION_1_2).allowMainThreadQueries().build()
            assertEquals("old-entry", LedgerRepository(database).snapshot().entries.single().id)
        } finally { database.close(); context.deleteDatabase(name) }
    }
}
