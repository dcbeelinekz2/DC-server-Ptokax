package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        HubConfigEntity::class,
        RegisteredUserEntity::class,
        BanEntity::class,
        ProfileEntity::class,
        LuaScriptEntity::class,
        HubLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class PtokaXDatabase : RoomDatabase() {
    abstract fun hubConfigDao(): HubConfigDao
    abstract fun registeredUserDao(): RegisteredUserDao
    abstract fun banDao(): BanDao
    abstract fun profileDao(): ProfileDao
    abstract fun luaScriptDao(): LuaScriptDao
    abstract fun hubLogDao(): HubLogDao

    companion object {
        @Volatile
        private var INSTANCE: PtokaXDatabase? = null

        fun getInstance(context: Context): PtokaXDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PtokaXDatabase::class.java,
                    "ptokax_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
