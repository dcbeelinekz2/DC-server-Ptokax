-- Защита от подделки служебных ников (DCBEELINEKZ)
-- Не позволяет гостям заходить под никами admin, operator, bot и т.п.

local sBot = SetMan.GetString(21) or "PtokaX-Bot"

local tReserved = {
    "admin", "administrator", "root", "sysop", "moderator",
    "operator", "opchat", "security", "ptokax", "server", "hubbot"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function UserConnected(tUser)
    -- Только для незарегистрированных пользователей
    if tUser.iProfile >= 0 then return end
    local lower = tUser.sNick:lower()

    for _, word in ipairs(tReserved) do
        if lower == word or lower:find(word, 1, true) then
            Core.SendToUser(tUser, "<" .. sBot .. "> Ник «" .. tUser.sNick .. "» зарезервирован администрацией. Выберите другой ник.|")
            Core.SendToOps("<" .. sBot .. "> [NickGuard] Отклонён фейковый ник: " .. tUser.sNick .. " (" .. tUser.sIP .. ")|")
            Core.Disconnect(tUser)
            return
        end
    end

    -- Проверка на ник только из цифр
    if tUser.sNick:match("^%d+$") then
        Core.SendToUser(tUser, "<" .. sBot .. "> Ник не может состоять только из цифр.|")
        Core.Disconnect(tUser)
    end
end
