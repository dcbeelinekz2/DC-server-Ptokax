package com.example.data

data class StarterScriptSpec(
    val fileName: String,
    val displayName: String,
    val description: String,
    val enabledByDefault: Boolean,
    val code: String
)

data class LuaSnippet(
    val label: String,
    val code: String
)

object StarterScripts {
    val bundled: List<StarterScriptSpec> = listOf(
        StarterScriptSpec(
            fileName = "welcome_bot.lua",
            displayName = "Welcome Bot",
            description = "Приветствует новых пользователей, выводит онлайн и правила хаба",
            enabledByDefault = true,
            code = """
-- Welcome Bot для PtokaX Android
-- Автоматически приветствует подключившихся пользователей

local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    Core.SendToOps("<" .. sBot .. "> [Welcome Bot] Скрипт активирован.")
end

function UserConnected(tUser)
    local count = Core.GetUsersCount()
    local hubName = SetMan.GetString(0) or "PtokaX Hub"
    local msg = string.format(
        "Добро пожаловать на %s, %s! Сейчас онлайн: %d. Список команд: !help",
        hubName, tUser.sNick, count
    )
    Core.SendToUser(tUser, "<" .. sBot .. "> " .. msg .. "|")
end

function RegConnected(tUser)
    UserConnected(tUser)
end

function OpConnected(tUser)
    local count = Core.GetUsersCount()
    Core.SendToUser(tUser, "<" .. sBot .. "> Оператор " .. tUser.sNick .. ", добро пожаловать! Онлайн: " .. count .. "|")
end

function UserDisconnected(tUser)
    print("Пользователь отключился: " .. tUser.sNick .. " (" .. tUser.sIP .. ")")
end
""".trimIndent()
        ),
        StarterScriptSpec(
            fileName = "chat_commands.lua",
            displayName = "Chat Commands",
            description = "Добавляет команды чата: !time, !dice, !coin, !hubinfo, !topshare",
            enabledByDefault = true,
            code = """
-- Набор полезных команд чата для PtokaX Android
-- Доступны: !time, !dice, !coin, !hubinfo, !topshare

local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    math.randomseed(os.time())
end

local function formatBytes(bytes)
    if bytes < 1024 then return bytes .. " Б" end
    if bytes < 1024 * 1024 then return string.format("%.1f КБ", bytes / 1024) end
    if bytes < 1024 * 1024 * 1024 then return string.format("%.1f МБ", bytes / (1024 * 1024)) end
    if bytes < 1024 * 1024 * 1024 * 1024 then return string.format("%.2f ГБ", bytes / (1024 * 1024 * 1024)) end
    return string.format("%.2f ТБ", bytes / (1024 * 1024 * 1024 * 1024))
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd = msg:match("^(%S+)")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!time" then
        Core.SendToAll("<" .. sBot .. "> Время на сервере: " .. os.date("%d.%m.%Y %H:%M:%S") .. "|")
        return true
    elseif cmd == "!dice" then
        local roll = math.random(1, 6)
        Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " бросил(а) кубик: выпало " .. roll .. "!|")
        return true
    elseif cmd == "!coin" then
        local side = (math.random(1, 2) == 1) and "Орёл" or "Решка"
        Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " подбросил(а) монетку: " .. side .. "!|")
        return true
    elseif cmd == "!hubinfo" then
        local name = SetMan.GetString(0) or "PtokaX Hub"
        local count = Core.GetUsersCount()
        local uptime = Core.GetUpTime()
        local share = Core.GetCurrentSharedSize()
        local info = string.format(
            "Хаб: %s | Онлайн: %d | Шара: %s | Аптайм: %d сек",
            name, count, formatBytes(share), uptime
        )
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. info .. "|")
        return true
    elseif cmd == "!topshare" then
        local users = Core.GetOnlineUsers()
        table.sort(users, function(a, b) return (a.iShareSize or 0) > (b.iShareSize or 0) end)
        local lines = { "Топ по шаре:" }
        for i = 1, math.min(5, #users) do
            local u = users[i]
            table.insert(lines, i .. ". " .. u.sNick .. " — " .. formatBytes(u.iShareSize or 0))
        end
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. table.concat(lines, "\n") .. "|")
        return true
    end

    return false
end
""".trimIndent()
        ),
        StarterScriptSpec(
            fileName = "antispam.lua",
            displayName = "AntiSpam & Caps Guard",
            description = "Ограничивает капс и блокирует повторяющиеся сообщения в чате",
            enabledByDefault = false,
            code = """
-- Простая защита от спама и капса
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tLastMsg = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    -- Операторы не проверяются
    if tUser.iProfile == 0 or tUser.iProfile == 1 then
        return false
    end

    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg or msg:sub(1, 1) == "!" then return false end

    -- Проверка повтора
    local key = tUser.sNick:lower()
    if tLastMsg[key] == msg and #msg > 3 then
        Core.SendToUser(tUser, "<" .. sBot .. "> Пожалуйста, не повторяйте одно и то же сообщение.|")
        return true
    end
    tLastMsg[key] = msg

    -- Проверка капса (только для длинных сообщений)
    if #msg >= 12 then
        local upper = 0
        local letters = 0
        for ch in msg:gmatch("[A-Za-z]") do
            letters = letters + 1
            if ch:match("[A-Z]") then upper = upper + 1 end
        end
        if letters >= 10 and (upper / letters) > 0.75 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Пожалуйста, отключите Caps Lock.|")
            return true
        end
    end

    return false
end
""".trimIndent()
        ),
        StarterScriptSpec(
            fileName = "auto_announcer.lua",
            displayName = "Auto Announcer",
            description = "Рассылает объявления в общий чат по таймеру TmrMan",
            enabledByDefault = false,
            code = """
-- Периодические объявления по таймеру (каждые 5 минут)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local nTimerId = nil
local iIndex = 1

local tMessages = {
    "Напоминание: используйте !help для просмотра доступных команд.",
    "Проверяйте актуальные правила хаба командой !rules.",
    "Этот хаб работает на PtokaX для Android с поддержкой Lua 5.2!"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    nTimerId = TmrMan.AddTimer(300000, "AnnounceTick")
end

function AnnounceTick()
    if Core.GetUsersCount() > 0 then
        Core.SendToAll("<" .. sBot .. "> " .. tMessages[iIndex] .. "|")
        iIndex = (iIndex % #tMessages) + 1
    end
end

function OnExit()
    if nTimerId then
        TmrMan.RemoveTimer(nTimerId)
    end
end
""".trimIndent()
        )
    )

    val newScriptTemplate: String = """
-- Новый скрипт для PtokaX Android
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    print("Скрипт загружен!")
end

function OnExit()
    print("Скрипт остановлен.")
end

function UserConnected(tUser)
    Core.SendToUser(tUser, "<" .. sBot .. "> Привет, " .. tUser.sNick .. "!|")
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if msg == "!ping" then
        Core.SendToUser(tUser, "<" .. sBot .. "> pong!|")
        return true
    end
    return false
end
""".trimIndent()

    val apiSnippets: List<LuaSnippet> = listOf(
        LuaSnippet("SendToAll", "Core.SendToAll(\"<\" .. sBot .. \"> Текст|\")"),
        LuaSnippet("SendToUser", "Core.SendToUser(tUser, \"<\" .. sBot .. \"> Текст|\")"),
        LuaSnippet("SendPm", "Core.SendPmToNick(tUser.sNick, sBot, \"Личное сообщение\")"),
        LuaSnippet("GetUsers", "local users = Core.GetOnlineUsers()"),
        LuaSnippet("ChatArrival", "function ChatArrival(tUser, sData)\n    \n    return false\nend"),
        LuaSnippet("UserConnected", "function UserConnected(tUser)\n    \nend"),
        LuaSnippet("SetMan.Get", "SetMan.GetString(0)"),
        LuaSnippet("BanMan.Ban", "BanMan.Ban(tUser.sNick, \"Причина\", sBot, false)"),
        LuaSnippet("RegMan.Add", "RegMan.AddReg(\"nick\", \"pass\", 3)"),
        LuaSnippet("TmrMan", "TmrMan.AddTimer(60000, \"OnTick\")")
    )
}
