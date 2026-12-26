-- Режим «Тихий час» / блокировка общего чата (DCBEELINEKZ)
-- Команды операторов: !chatlock on, !chatlock off, !chatlock

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local bLocked = false

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, arg = msg:match("^(%S+)%s*(.*)$")
    cmd = cmd and cmd:lower() or ""

    if cmd == "!chatlock" and (tUser.iProfile == 0 or tUser.iProfile == 1) then
        arg = arg:lower()
        if arg == "on" or arg == "1" then
            bLocked = true
            Core.SendToAll("<" .. sBot .. "> Общий чат временно закрыт оператором " .. tUser.sNick .. ". Писать могут только операторы.|")
        elseif arg == "off" or arg == "0" then
            bLocked = false
            Core.SendToAll("<" .. sBot .. "> Общий чат снова открыт для всех участников!|")
        else
            local st = bLocked and "ЗАКРЫТ" or "ОТКРЫТ"
            Core.SendToUser(tUser, "<" .. sBot .. "> Статус общего чата: " .. st .. ". Используйте !chatlock on|off|")
        end
        return true
    end

    if bLocked and tUser.iProfile ~= 0 and tUser.iProfile ~= 1 and msg:sub(1, 1) ~= "!" then
        Core.SendToUser(tUser, "<" .. sBot .. "> Сейчас включён режим «Тихий час». Писать в чат могут только операторы.|")
        return true
    end

    return false
end
