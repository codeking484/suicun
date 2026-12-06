package cn.suicun.money

import android.app.Application
import androidx.room.Room
import cn.suicun.money.data.LedgerDatabase
import cn.suicun.money.data.LedgerRepository
import cn.suicun.money.automation.AutoSettings
import cn.suicun.money.automation.AutomaticBookkeeper

class SuicunApplication : Application() {
    val database by lazy { Room.databaseBuilder(this, LedgerDatabase::class.java, "suicun.db").addMigrations(LedgerDatabase.MIGRATION_1_2).build() }
    val repository by lazy { LedgerRepository(database) }
    val autoSettings by lazy { AutoSettings(this) }
    val bookkeeper by lazy { AutomaticBookkeeper(repository, autoSettings) }
}
