-- Статус AFK / «Отошёл» (!afk [причина], !back) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tAway = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function UserDisconnected(tUser)
    tAway[tUser.sNick:lower()] = nil
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()
    local key = tUser.sNick:lower()

    if cmd == "!afk" then
        local reason = (rest ~= "" and rest) or "Отошёл от компьютера"
        tAway[key] = { reason = reason, since = os.date("%H:%M") }
        Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " отошёл: " .. reason .. "|")
        return true
    elseif cmd == "!back" then
        if tAway[key] then
            tAway[key] = nil
            Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " вернулся!|")
        end
        return true
    end

    -- Авто-возврат при написании сообщения
    if tAway[key] then
        tAway[key] = nil
        Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " снова в сети!|")
    end

    -- Проверка упоминания AFK-пользователя
    local lowerMsg = msg:lower()
    for awayNick, info in pairs(tAway) do
        if awayNick ~= key and lowerMsg:find(awayNick, 1, true) then
            Core.SendToUser(tUser, "<" .. sBot .. "> Пользователь " .. awayNick .. " сейчас AFK (с " .. info.since .. "): " .. info.reason .. "|")
            break
        end
    end
    return false
end
