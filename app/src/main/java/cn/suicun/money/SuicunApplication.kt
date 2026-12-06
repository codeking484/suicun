package cn.suicun.money

import android.app.Application
import androidx.room.Room
import cn.suicun.money.data.LedgerDatabase
import cn.suicun.money.data.LedgerRepository

class SuicunApplication : Application() {
    val database by lazy { Room.databaseBuilder(this, LedgerDatabase::class.java, "suicun.db").build() }
    val repository by lazy { LedgerRepository(database) }
}
