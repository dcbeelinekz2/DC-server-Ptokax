-- Трекер последнего визита пользователей (!seen <ник>) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tSeen = {}
local tJoinedAt = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function UserConnected(tUser)
    tJoinedAt[tUser.sNick:lower()] = os.time()
end
function RegConnected(tUser) UserConnected(tUser) end
function OpConnected(tUser) UserConnected(tUser) end

function UserDisconnected(tUser)
    local key = tUser.sNick:lower()
    local duration = os.time() - (tJoinedAt[key] or os.time())
    tJoinedAt[key] = nil
    tSeen[key] = {
        nick = tUser.sNick,
        time = os.date("%d.%m.%Y %H:%M:%S"),
        duration = duration
    }
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, target = msg:match("^(%S+)%s*(.*)$")
    if not cmd or cmd:lower() ~= "!seen" then return false end

    if target == "" then
        Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !seen <ник>|")
        return true
    end
    if Core.GetUser(target) then
        Core.SendToUser(tUser, "<" .. sBot .. "> Пользователь " .. target .. " сейчас онлайн!|")
        return true
    end
    local rec = tSeen[target:lower()]
    if rec then
        local mins = math.floor(rec.duration / 60)
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. rec.nick .. " был(а) в сети последний раз: " .. rec.time .. " (сессия: " .. mins .. " мин.)|")
    else
        Core.SendToUser(tUser, "<" .. sBot .. "> Запись о пользователе " .. target .. " не найдена.|")
    end
    return true
end
