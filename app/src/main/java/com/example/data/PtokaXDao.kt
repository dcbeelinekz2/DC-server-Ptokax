package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HubConfigDao {
    @Query("SELECT * FROM hub_config WHERE id = 1")
    fun observeConfig(): Flow<HubConfigEntity?>

    @Query("SELECT * FROM hub_config WHERE id = 1")
    suspend fun getConfig(): HubConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConfig(config: HubConfigEntity)
}

@Dao
interface RegisteredUserDao {
    @Query("SELECT * FROM registered_users ORDER BY profileIndex ASC, nick COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<RegisteredUserEntity>>

    @Query("SELECT * FROM registered_users ORDER BY profileIndex ASC, nick COLLATE NOCASE ASC")
    suspend fun getAll(): List<RegisteredUserEntity>

    @Query("SELECT * FROM registered_users WHERE LOWER(nick) = LOWER(:nick) LIMIT 1")
    suspend fun findByNick(nick: String): RegisteredUserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: RegisteredUserEntity)

    @Query("DELETE FROM registered_users WHERE LOWER(nick) = LOWER(:nick)")
    suspend fun deleteByNick(nick: String)
}

@Dao
interface BanDao {
    @Query("SELECT * FROM bans ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BanEntity>>

    @Query("SELECT * FROM bans ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<BanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ban: BanEntity): Long

    @Delete
    suspend fun delete(ban: BanEntity)

    @Query("DELETE FROM bans WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bans WHERE (ip != '' AND ip = :target) OR (nick != '' AND LOWER(nick) = LOWER(:target))")
    suspend fun deleteByTarget(target: String): Int

    @Query("DELETE FROM bans WHERE expiresAtMillis IS NOT NULL AND expiresAtMillis <= :now")
    suspend fun pruneExpired(now: Long = System.currentTimeMillis())

    @Query("DELETE FROM bans")
    suspend fun clearAll()
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY `index` ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY `index` ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE `index` = :index LIMIT 1")
    suspend fun findByIndex(index: Int): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE `index` = :index AND `index` > 3")
    suspend fun deleteCustom(index: Int)
}

@Dao
interface LuaScriptDao {
    @Query("SELECT * FROM lua_scripts ORDER BY orderIndex ASC, fileName COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<LuaScriptEntity>>

    @Query("SELECT * FROM lua_scripts ORDER BY orderIndex ASC, fileName COLLATE NOCASE ASC")
    suspend fun getAll(): List<LuaScriptEntity>

    @Query("SELECT * FROM lua_scripts WHERE fileName = :fileName LIMIT 1")
    suspend fun findByFileName(fileName: String): LuaScriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(script: LuaScriptEntity)

    @Update
    suspend fun update(script: LuaScriptEntity)

    @Query("UPDATE lua_scripts SET lastError = :error WHERE fileName = :fileName")
    suspend fun setError(fileName: String, error: String?)

    @Query("DELETE FROM lua_scripts WHERE fileName = :fileName")
    suspend fun deleteByFileName(fileName: String)
}

@Dao
interface HubLogDao {
    @Query("SELECT * FROM hub_logs ORDER BY id DESC LIMIT 400")
    fun observeRecent(): Flow<List<HubLogEntity>>

    @Insert
    suspend fun insert(log: HubLogEntity)

    @Query("DELETE FROM hub_logs")
    suspend fun clearAll()

    @Query("DELETE FROM hub_logs WHERE id NOT IN (SELECT id FROM hub_logs ORDER BY id DESC LIMIT :keepCount)")
    suspend fun trim(keepCount: Int = 600)
}
