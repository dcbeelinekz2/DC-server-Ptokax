package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LogLevel {
    INFO, WARN, ERROR, CHAT, LUA, NET, CMD
}

enum class AppThemeMode(val label: String) {
    DARK("Тёмная"),
    LIGHT("Светлая"),
    SYSTEM("Системная")
}

@Entity(tableName = "hub_config")
data class HubConfigEntity(
    @PrimaryKey val id: Int = 1,
    // General
    val hubName: String = "PtokaX Android Hub",
    val hubDescription: String = "Локальный DC++ хаб на Android",
    val hubTopic: String = "Добро пожаловать! Команды: !help | Lua-скрипты активны",
    val hubAddress: String = "",
    val ownerEmail: String = "",
    val registeredOnly: Boolean = false,
    val autoStartOnLaunch: Boolean = false,

    // Network & Ports
    val primaryPort: Int = 4111,
    val extraPorts: String = "",
    val maxUsers: Int = 200,
    val socketTimeoutSec: Int = 60,
    val checkKey: Boolean = true,
    val enableKeepAlive: Boolean = true,

    // Rules & Limits
    val minNickLength: Int = 2,
    val maxNickLength: Int = 32,
    val minShareMb: Long = 0L,
    val maxShareGb: Long = 0L,
    val maxSlots: Int = 0,
    val minSlots: Int = 0,
    val maxHubs: Int = 0,
    val maxChatMessageLength: Int = 512,
    val allowPassiveMode: Boolean = true,
    val allowActiveMode: Boolean = true,
    val allowSearch: Boolean = true,
    val minSearchLength: Int = 3,
    val redirectAddress: String = "",
    val redirectOnFull: Boolean = false,

    // Security & Anti-flood
    val antiFloodEnabled: Boolean = true,
    val maxChatMsgsPerWindow: Int = 5,
    val chatWindowSec: Int = 5,
    val blockDuplicateMessages: Boolean = true,
    val maxConnsPerIp: Int = 5,
    val defaultTempBanMinutes: Int = 15,
    val banRedirectMessage: String = "Вы заблокированы на этом хабе.",
    val showBansReasonToUser: Boolean = true,
    val disableMainChatForUnreg: Boolean = false,
    val disablePrivateMessagesForUnreg: Boolean = false,

    // Bot & OpChat
    val botEnabled: Boolean = true,
    val botNick: String = "PtokaX-Bot",
    val botDescription: String = "Бот управления хабом",
    val botEmail: String = "bot@ptokax.local",
    val opChatEnabled: Boolean = true,
    val opChatNick: String = "OpChat",
    val opChatDescription: String = "Чат операторов",

    // Welcome & MOTD
    val sendMotd: Boolean = true,
    val motdText: String = "════════════════════════════════════\n  Добро пожаловать на PtokaX Android Hub!\n  • Уважайте других участников.\n  • Используйте !help для списка команд.\n  • По вопросам пишите операторам.\n════════════════════════════════════",
    val rulesText: String = "1. Запрещён спам, флуд и капс в общем чате.\n2. Запрещены оскорбления участников.\n3. Не расшаривайте системные и временные файлы.",
    val fullHubMessage: String = "Хаб заполнен. Попробуйте подключиться позже.",
    val wrongPassMessage: String = "Неверный пароль! Обратитесь к администратору.",
    val nickTakenMessage: String = "Этот ник уже используется на хабе.",
    val regOnlyMessage: String = "Хаб работает только для зарегистрированных пользователей.",

    // Lua Scripting
    val luaScriptingEnabled: Boolean = true,
    val commandPrefixes: String = "!+/"
)

@Entity(tableName = "registered_users")
data class RegisteredUserEntity(
    @PrimaryKey val nick: String,
    val passwordHash: String,
    val passwordSalt: String,
    val profileIndex: Int = 3,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "bans")
data class BanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ip: String = "",
    val nick: String = "",
    val reason: String = "Нарушение правил хаба",
    val bannedBy: String = "Admin",
    val isFullBan: Boolean = false,
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val isPermanent: Boolean get() = expiresAtMillis == null
    fun isExpired(now: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis != null && now >= expiresAtMillis
}

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val index: Int,
    val name: String,
    val isOperator: Boolean = false,
    val canKick: Boolean = false,
    val canBan: Boolean = false,
    val canTempBan: Boolean = false,
    val canUnban: Boolean = false,
    val canRedirect: Boolean = false,
    val canManageRegs: Boolean = false,
    val canManageScripts: Boolean = false,
    val canChangeTopic: Boolean = false,
    val canSeeUserIp: Boolean = false,
    val bypassLimits: Boolean = false,
    val bypassAntiFlood: Boolean = false,
    val bypassHubFull: Boolean = false,
    val canSendOpChat: Boolean = false
)

@Entity(tableName = "lua_scripts")
data class LuaScriptEntity(
    @PrimaryKey val fileName: String,
    val displayName: String,
    val description: String = "",
    val enabled: Boolean = true,
    val orderIndex: Int = 0,
    val lastError: String? = null,
    val lastModifiedMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "hub_logs")
data class HubLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val level: String = LogLevel.INFO.name,
    val tag: String = "HUB",
    val message: String
)
