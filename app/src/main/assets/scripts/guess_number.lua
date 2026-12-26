-- Игра «Угадай число» от 1 до 100 (!guess, !g <число>) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local nSecret = nil
local nAttempts = 0

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    math.randomseed(os.time())
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, arg = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!guess" then
        nSecret = math.random(1, 100)
        nAttempts = 0
        Core.SendToAll("<" .. sBot .. "> [Угадай число] Я загадал число от 1 до 100! Пишите: !g <число>|")
        return true
    elseif cmd == "!g" then
        if not nSecret then
            Core.SendToUser(tUser, "<" .. sBot .. "> Игра не запущена. Введите !guess для старта.|")
            return true
        end
        local num = tonumber(arg)
        if not num or num < 1 or num > 100 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Введите целое число от 1 до 100.|")
            return true
        end
        nAttempts = nAttempts + 1
        if num == nSecret then
            Core.SendToAll("<" .. sBot .. "> [Угадай число] Победа! " .. tUser.sNick .. " угадал(а) число " .. nSecret .. " за " .. nAttempts .. " попыток!|")
            nSecret = nil
        elseif num < nSecret then
            Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " (" .. num .. ") → Больше!|")
        else
            Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " (" .. num .. ") → Меньше!|")
        end
        return true
    end
    return false
end
