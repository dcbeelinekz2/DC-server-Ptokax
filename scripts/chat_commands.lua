-- Набор полезных команд чата для PtokaX Android (DCBEELINEKZ)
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
