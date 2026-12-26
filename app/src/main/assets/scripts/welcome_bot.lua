-- Welcome Bot для PtokaX Android (DCBEELINEKZ)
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
