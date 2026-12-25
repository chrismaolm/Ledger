package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ExpenseEntity::class, ScanLogEntity::class, CategoryRuleEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(LedgerTypeConverters::class)
abstract class SnapLedgerDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
    abstract fun scanLogDao(): ScanLogDao
    abstract fun categoryRuleDao(): CategoryRuleDao

    companion object {
        @Volatile
        private var INSTANCE: SnapLedgerDatabase? = null

        fun getInstance(context: Context): SnapLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SnapLedgerDatabase::class.java,
                    "snap_ledger.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
