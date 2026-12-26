package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.ptokaxDataStore by preferencesDataStore(name = "ptokax_ui_prefs")

class HubRepository(
    private val context: Context,
    private val db: PtokaXDatabase
) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    val scriptsDir: File = File(context.filesDir, "scripts").apply { mkdirs() }

    val configFlow: Flow<HubConfigEntity> = db.hubConfigDao().observeConfig()
        .map { it ?: HubConfigEntity() }

    val registeredUsersFlow: Flow<List<RegisteredUserEntity>> = db.registeredUserDao().observeAll()
    val bansFlow: Flow<List<BanEntity>> = db.banDao().observeAll()
    val profilesFlow: Flow<List<ProfileEntity>> = db.profileDao().observeAll()
    val scriptsFlow: Flow<List<LuaScriptEntity>> = db.luaScriptDao().observeAll()
    val logsFlow: Flow<List<HubLogEntity>> = db.hubLogDao().observeRecent()

    val themeModeFlow: Flow<AppThemeMode> = context.ptokaxDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey] ?: AppThemeMode.DARK.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.DARK)
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.ptokaxDataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (db.hubConfigDao().getConfig() == null) {
            db.hubConfigDao().saveConfig(HubConfigEntity())
        }
        if (db.profileDao().getAll().isEmpty()) {
            defaultProfiles().forEach { db.profileDao().upsert(it) }
        }
        val existingByName = db.luaScriptDao().getAll().associateBy { it.fileName }
        var nextOrder = (existingByName.values.maxOfOrNull { it.orderIndex } ?: -1) + 1
        StarterScripts.bundled.forEach { spec ->
            val file = File(scriptsDir, spec.fileName)
            if (!file.exists()) {
                val assetCode = runCatching {
                    context.assets.open("scripts/${spec.fileName}").bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrDefault("")
                if (assetCode.isNotBlank()) {
                    file.writeText(assetCode, Charsets.UTF_8)
                }
            }
            if (!existingByName.containsKey(spec.fileName) && file.exists()) {
                db.luaScriptDao().upsert(
                    LuaScriptEntity(
                        fileName = spec.fileName,
                        displayName = spec.displayName,
                        description = spec.description,
                        enabled = spec.enabledByDefault,
                        orderIndex = nextOrder++
                    )
                )
            }
        }
        db.banDao().pruneExpired()
    }

    // Config
    suspend fun getConfig(): HubConfigEntity = db.hubConfigDao().getConfig() ?: HubConfigEntity()
    suspend fun saveConfig(config: HubConfigEntity) = db.hubConfigDao().saveConfig(config)

    // Registered users
    suspend fun getRegisteredUsers(): List<RegisteredUserEntity> = db.registeredUserDao().getAll()
    suspend fun findRegisteredUser(nick: String): RegisteredUserEntity? = db.registeredUserDao().findByNick(nick)

    suspend fun addOrUpdateReg(nick: String, rawPassword: String, profileIndex: Int): Boolean {
        val cleanNick = nick.trim()
        if (cleanNick.isEmpty()) return false
        val existing = db.registeredUserDao().findByNick(cleanNick)
        val salt: String
        val hash: String
        if (rawPassword.isNotEmpty()) {
            salt = PasswordHasher.generateSalt()
            hash = PasswordHasher.hashPassword(rawPassword, salt)
        } else if (existing != null) {
            salt = existing.passwordSalt
            hash = existing.passwordHash
        } else {
            return false
        }
        db.registeredUserDao().upsert(
            RegisteredUserEntity(
                nick = cleanNick,
                passwordHash = hash,
                passwordSalt = salt,
                profileIndex = profileIndex,
                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis()
            )
        )
        return true
    }

    suspend fun deleteReg(nick: String) = db.registeredUserDao().deleteByNick(nick)

    // Bans
    suspend fun getBans(): List<BanEntity> {
        db.banDao().pruneExpired()
        return db.banDao().getAll()
    }

    suspend fun findActiveBan(ip: String, nick: String): BanEntity? {
        val now = System.currentTimeMillis()
        db.banDao().pruneExpired(now)
        return db.banDao().getAll().firstOrNull { ban ->
            !ban.isExpired(now) && (
                (ban.ip.isNotBlank() && ip.isNotBlank() && ban.ip == ip) ||
                    (ban.nick.isNotBlank() && nick.isNotBlank() && ban.nick.equals(nick, ignoreCase = true))
                )
        }
    }

    suspend fun addBan(
        ip: String,
        nick: String,
        reason: String,
        bannedBy: String,
        durationMinutes: Long?,
        isFullBan: Boolean = false
    ): Long {
        val expires = durationMinutes?.takeIf { it > 0 }?.let {
            System.currentTimeMillis() + it * 60_000L
        }
        return db.banDao().insert(
            BanEntity(
                ip = ip.trim(),
                nick = nick.trim(),
                reason = reason.ifBlank { "Нарушение правил хаба" },
                bannedBy = bannedBy.ifBlank { "Admin" },
                isFullBan = isFullBan,
                expiresAtMillis = expires
            )
        )
    }

    suspend fun removeBanById(id: Long) = db.banDao().deleteById(id)
    suspend fun removeBanByTarget(target: String): Int = db.banDao().deleteByTarget(target.trim())
    suspend fun clearAllBans() = db.banDao().clearAll()

    // Profiles
    suspend fun getProfiles(): List<ProfileEntity> = db.profileDao().getAll()
    suspend fun getProfile(index: Int): ProfileEntity? = db.profileDao().findByIndex(index)
    suspend fun saveProfile(profile: ProfileEntity) = db.profileDao().upsert(profile)
    suspend fun deleteCustomProfile(index: Int) = db.profileDao().deleteCustom(index)

    // Lua Scripts
    suspend fun getScripts(): List<LuaScriptEntity> = db.luaScriptDao().getAll()

    suspend fun readScriptContent(fileName: String): String = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        val file = File(scriptsDir, safeName)
        if (file.exists()) file.readText(Charsets.UTF_8) else ""
    }

    suspend fun saveScript(
        fileName: String,
        content: String,
        displayName: String? = null,
        description: String? = null,
        enabled: Boolean? = null
    ): LuaScriptEntity = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        val file = File(scriptsDir, safeName)
        file.writeText(content, Charsets.UTF_8)

        val existing = db.luaScriptDao().findByFileName(safeName)
        val nextOrder = existing?.orderIndex ?: (db.luaScriptDao().getAll().maxOfOrNull { it.orderIndex }?.plus(1) ?: 0)
        val entity = LuaScriptEntity(
            fileName = safeName,
            displayName = displayName?.takeIf { it.isNotBlank() }
                ?: existing?.displayName
                ?: safeName.removeSuffix(".lua"),
            description = description ?: existing?.description ?: "Пользовательский Lua-скрипт",
            enabled = enabled ?: existing?.enabled ?: true,
            orderIndex = nextOrder,
            lastError = null,
            lastModifiedMillis = System.currentTimeMillis()
        )
        db.luaScriptDao().upsert(entity)
        entity
    }

    suspend fun setScriptEnabled(fileName: String, enabled: Boolean) {
        val existing = db.luaScriptDao().findByFileName(fileName) ?: return
        db.luaScriptDao().update(existing.copy(enabled = enabled, lastError = if (!enabled) null else existing.lastError))
    }

    suspend fun setScriptError(fileName: String, error: String?) {
        db.luaScriptDao().setError(fileName, error)
    }

    suspend fun deleteScript(fileName: String) = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        File(scriptsDir, safeName).delete()
        db.luaScriptDao().deleteByFileName(safeName)
    }

    suspend fun moveScript(fileName: String, up: Boolean) {
        val list = db.luaScriptDao().getAll().toMutableList()
        val idx = list.indexOfFirst { it.fileName == fileName }
        if (idx < 0) return
        val targetIdx = if (up) idx - 1 else idx + 1
        if (targetIdx !in list.indices) return
        val item = list.removeAt(idx)
        list.add(targetIdx, item)
        list.forEachIndexed { index, script ->
            db.luaScriptDao().update(script.copy(orderIndex = index))
        }
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "script_${System.currentTimeMillis()}" }
        return if (base.endsWith(".lua", ignoreCase = true)) base else "$base.lua"
    }

    // Logs
    suspend fun addLog(level: LogLevel, tag: String, message: String) {
        db.hubLogDao().insert(
            HubLogEntity(
                timestampMillis = System.currentTimeMillis(),
                level = level.name,
                tag = tag,
                message = message
            )
        )
        // Occasional trim to keep DB compact
        if (Math.random() < 0.05) {
            db.hubLogDao().trim(600)
        }
    }

    suspend fun clearLogs() = db.hubLogDao().clearAll()

    // JSON Backup & Restore
    suspend fun exportConfigJson(): String = withContext(Dispatchers.IO) {
        val cfg = getConfig()
        val root = JSONObject()
        root.put("version", 1)
        root.put("config", JSONObject().apply {
            put("hubName", cfg.hubName)
            put("hubDescription", cfg.hubDescription)
            put("hubTopic", cfg.hubTopic)
            put("hubAddress", cfg.hubAddress)
            put("ownerEmail", cfg.ownerEmail)
            put("registeredOnly", cfg.registeredOnly)
            put("autoStartOnLaunch", cfg.autoStartOnLaunch)
            put("primaryPort", cfg.primaryPort)
            put("extraPorts", cfg.extraPorts)
            put("maxUsers", cfg.maxUsers)
            put("socketTimeoutSec", cfg.socketTimeoutSec)
            put("checkKey", cfg.checkKey)
            put("minNickLength", cfg.minNickLength)
            put("maxNickLength", cfg.maxNickLength)
            put("minShareMb", cfg.minShareMb)
            put("maxShareGb", cfg.maxShareGb)
            put("minSlots", cfg.minSlots)
            put("maxSlots", cfg.maxSlots)
            put("maxHubs", cfg.maxHubs)
            put("maxChatMessageLength", cfg.maxChatMessageLength)
            put("allowPassiveMode", cfg.allowPassiveMode)
            put("allowActiveMode", cfg.allowActiveMode)
            put("allowSearch", cfg.allowSearch)
            put("minSearchLength", cfg.minSearchLength)
            put("redirectAddress", cfg.redirectAddress)
            put("redirectOnFull", cfg.redirectOnFull)
            put("antiFloodEnabled", cfg.antiFloodEnabled)
            put("maxChatMsgsPerWindow", cfg.maxChatMsgsPerWindow)
            put("chatWindowSec", cfg.chatWindowSec)
            put("blockDuplicateMessages", cfg.blockDuplicateMessages)
            put("maxConnsPerIp", cfg.maxConnsPerIp)
            put("defaultTempBanMinutes", cfg.defaultTempBanMinutes)
            put("banRedirectMessage", cfg.banRedirectMessage)
            put("showBansReasonToUser", cfg.showBansReasonToUser)
            put("disableMainChatForUnreg", cfg.disableMainChatForUnreg)
            put("disablePrivateMessagesForUnreg", cfg.disablePrivateMessagesForUnreg)
            put("botEnabled", cfg.botEnabled)
            put("botNick", cfg.botNick)
            put("botDescription", cfg.botDescription)
            put("botEmail", cfg.botEmail)
            put("opChatEnabled", cfg.opChatEnabled)
            put("opChatNick", cfg.opChatNick)
            put("opChatDescription", cfg.opChatDescription)
            put("sendMotd", cfg.sendMotd)
            put("motdText", cfg.motdText)
            put("rulesText", cfg.rulesText)
            put("fullHubMessage", cfg.fullHubMessage)
            put("wrongPassMessage", cfg.wrongPassMessage)
            put("nickTakenMessage", cfg.nickTakenMessage)
            put("regOnlyMessage", cfg.regOnlyMessage)
            put("luaScriptingEnabled", cfg.luaScriptingEnabled)
            put("commandPrefixes", cfg.commandPrefixes)
        })
        val profilesArr = JSONArray()
        getProfiles().forEach { p ->
            profilesArr.put(JSONObject().apply {
                put("index", p.index)
                put("name", p.name)
                put("isOperator", p.isOperator)
                put("canKick", p.canKick)
                put("canBan", p.canBan)
                put("canTempBan", p.canTempBan)
                put("canUnban", p.canUnban)
                put("canRedirect", p.canRedirect)
                put("canManageRegs", p.canManageRegs)
                put("canManageScripts", p.canManageScripts)
                put("canChangeTopic", p.canChangeTopic)
                put("canSeeUserIp", p.canSeeUserIp)
                put("bypassLimits", p.bypassLimits)
                put("bypassAntiFlood", p.bypassAntiFlood)
                put("bypassHubFull", p.bypassHubFull)
                put("canSendOpChat", p.canSendOpChat)
            })
        }
        root.put("profiles", profilesArr)
        root.toString(2)
    }

    suspend fun importConfigJson(jsonText: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonText)
            val c = root.optJSONObject("config") ?: return@runCatching false
            val current = getConfig()
            val updated = current.copy(
                hubName = c.optString("hubName", current.hubName),
                hubDescription = c.optString("hubDescription", current.hubDescription),
                hubTopic = c.optString("hubTopic", current.hubTopic),
                hubAddress = c.optString("hubAddress", current.hubAddress),
                ownerEmail = c.optString("ownerEmail", current.ownerEmail),
                registeredOnly = c.optBoolean("registeredOnly", current.registeredOnly),
                autoStartOnLaunch = c.optBoolean("autoStartOnLaunch", current.autoStartOnLaunch),
                primaryPort = c.optInt("primaryPort", current.primaryPort).coerceIn(1024, 65535),
                extraPorts = c.optString("extraPorts", current.extraPorts),
                maxUsers = c.optInt("maxUsers", current.maxUsers).coerceIn(1, 10000),
                socketTimeoutSec = c.optInt("socketTimeoutSec", current.socketTimeoutSec).coerceIn(10, 600),
                checkKey = c.optBoolean("checkKey", current.checkKey),
                minNickLength = c.optInt("minNickLength", current.minNickLength).coerceIn(1, 32),
                maxNickLength = c.optInt("maxNickLength", current.maxNickLength).coerceIn(4, 64),
                minShareMb = c.optLong("minShareMb", current.minShareMb).coerceAtLeast(0L),
                maxShareGb = c.optLong("maxShareGb", current.maxShareGb).coerceAtLeast(0L),
                minSlots = c.optInt("minSlots", current.minSlots).coerceAtLeast(0),
                maxSlots = c.optInt("maxSlots", current.maxSlots).coerceAtLeast(0),
                maxHubs = c.optInt("maxHubs", current.maxHubs).coerceAtLeast(0),
                maxChatMessageLength = c.optInt("maxChatMessageLength", current.maxChatMessageLength).coerceIn(32, 4096),
                allowPassiveMode = c.optBoolean("allowPassiveMode", current.allowPassiveMode),
                allowActiveMode = c.optBoolean("allowActiveMode", current.allowActiveMode),
                allowSearch = c.optBoolean("allowSearch", current.allowSearch),
                minSearchLength = c.optInt("minSearchLength", current.minSearchLength).coerceIn(1, 64),
                redirectAddress = c.optString("redirectAddress", current.redirectAddress),
                redirectOnFull = c.optBoolean("redirectOnFull", current.redirectOnFull),
                antiFloodEnabled = c.optBoolean("antiFloodEnabled", current.antiFloodEnabled),
                maxChatMsgsPerWindow = c.optInt("maxChatMsgsPerWindow", current.maxChatMsgsPerWindow).coerceIn(1, 50),
                chatWindowSec = c.optInt("chatWindowSec", current.chatWindowSec).coerceIn(1, 60),
                blockDuplicateMessages = c.optBoolean("blockDuplicateMessages", current.blockDuplicateMessages),
                maxConnsPerIp = c.optInt("maxConnsPerIp", current.maxConnsPerIp).coerceIn(1, 50),
                defaultTempBanMinutes = c.optInt("defaultTempBanMinutes", current.defaultTempBanMinutes).coerceIn(1, 43200),
                banRedirectMessage = c.optString("banRedirectMessage", current.banRedirectMessage),
                showBansReasonToUser = c.optBoolean("showBansReasonToUser", current.showBansReasonToUser),
                disableMainChatForUnreg = c.optBoolean("disableMainChatForUnreg", current.disableMainChatForUnreg),
                disablePrivateMessagesForUnreg = c.optBoolean("disablePrivateMessagesForUnreg", current.disablePrivateMessagesForUnreg),
                botEnabled = c.optBoolean("botEnabled", current.botEnabled),
                botNick = c.optString("botNick", current.botNick),
                botDescription = c.optString("botDescription", current.botDescription),
                botEmail = c.optString("botEmail", current.botEmail),
                opChatEnabled = c.optBoolean("opChatEnabled", current.opChatEnabled),
                opChatNick = c.optString("opChatNick", current.opChatNick),
                opChatDescription = c.optString("opChatDescription", current.opChatDescription),
                sendMotd = c.optBoolean("sendMotd", current.sendMotd),
                motdText = c.optString("motdText", current.motdText),
                rulesText = c.optString("rulesText", current.rulesText),
                fullHubMessage = c.optString("fullHubMessage", current.fullHubMessage),
                wrongPassMessage = c.optString("wrongPassMessage", current.wrongPassMessage),
                nickTakenMessage = c.optString("nickTakenMessage", current.nickTakenMessage),
                regOnlyMessage = c.optString("regOnlyMessage", current.regOnlyMessage),
                luaScriptingEnabled = c.optBoolean("luaScriptingEnabled", current.luaScriptingEnabled),
                commandPrefixes = c.optString("commandPrefixes", current.commandPrefixes)
            )
            saveConfig(updated)
            val profilesArr = root.optJSONArray("profiles")
            if (profilesArr != null) {
                for (i in 0 until profilesArr.length()) {
                    val p = profilesArr.getJSONObject(i)
                    saveProfile(
                        ProfileEntity(
                            index = p.getInt("index"),
                            name = p.getString("name"),
                            isOperator = p.optBoolean("isOperator"),
                            canKick = p.optBoolean("canKick"),
                            canBan = p.optBoolean("canBan"),
                            canTempBan = p.optBoolean("canTempBan"),
                            canUnban = p.optBoolean("canUnban"),
                            canRedirect = p.optBoolean("canRedirect"),
                            canManageRegs = p.optBoolean("canManageRegs"),
                            canManageScripts = p.optBoolean("canManageScripts"),
                            canChangeTopic = p.optBoolean("canChangeTopic"),
                            canSeeUserIp = p.optBoolean("canSeeUserIp"),
                            bypassLimits = p.optBoolean("bypassLimits"),
                            bypassAntiFlood = p.optBoolean("bypassAntiFlood"),
                            bypassHubFull = p.optBoolean("bypassHubFull"),
                            canSendOpChat = p.optBoolean("canSendOpChat")
                        )
                    )
                }
            }
            true
        }.getOrDefault(false)
    }

    companion object {
        fun defaultProfiles(): List<ProfileEntity> = listOf(
            ProfileEntity(
                index = 0, name = "Master", isOperator = true,
                canKick = true, canBan = true, canTempBan = true, canUnban = true,
                canRedirect = true, canManageRegs = true, canManageScripts = true,
                canChangeTopic = true, canSeeUserIp = true, bypassLimits = true,
                bypassAntiFlood = true, bypassHubFull = true, canSendOpChat = true
            ),
            ProfileEntity(
                index = 1, name = "Operator", isOperator = true,
                canKick = true, canBan = true, canTempBan = true, canUnban = true,
                canRedirect = true, canManageRegs = false, canManageScripts = false,
                canChangeTopic = true, canSeeUserIp = true, bypassLimits = true,
                bypassAntiFlood = true, bypassHubFull = true, canSendOpChat = true
            ),
            ProfileEntity(
                index = 2, name = "VIP", isOperator = false,
                bypassLimits = true, bypassAntiFlood = true, bypassHubFull = true
            ),
            ProfileEntity(
                index = 3, name = "Reg", isOperator = false,
                bypassHubFull = false
            )
        )
    }
}
