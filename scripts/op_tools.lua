-- Набор инструментов для операторов хаба (DCBEELINEKZ)
-- Команды: !ops, !whois <ник>, !say <текст>, !announce <текст>, !masspm <текст>

local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function fmtSize(bytes)
    if bytes < 1024 * 1024 then return string.format("%.1f КБ", bytes / 1024) end
    if bytes < 1024 * 1024 * 1024 then return string.format("%.1f МБ", bytes / (1024 * 1024)) end
    return string.format("%.2f ГБ", bytes / (1024 * 1024 * 1024))
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!ops" then
        local ops = Core.GetOnlineOps()
        local names = {}
        for _, op in ipairs(ops) do
            table.insert(names, op.sNick)
        end
        local text = (#names > 0) and table.concat(names, ", ") or "нет операторов онлайн"
        Core.SendToUser(tUser, "<" .. sBot .. "> Операторы онлайн (" .. #names .. "): " .. text .. "|")
        return true
    end

    if tUser.iProfile ~= 0 and tUser.iProfile ~= 1 then
        return false
    end

    if cmd == "!whois" then
        if rest == "" then
            Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !whois <ник>|")
            return true
        end
        local target = Core.GetUser(rest)
        if not target then
            Core.SendToUser(tUser, "<" .. sBot .. "> Пользователь не найден онлайн: " .. rest .. "|")
            return true
        end
        local mode = target.bActive and "Активный" or "Пассивный"
        local info = string.format(
            "Досье %s | IP: %s | Профиль: %s | Шара: %s | Слоты: %d | Режим: %s | Тег: %s",
            target.sNick, target.sIP, target.sProfile, fmtSize(target.iShareSize or 0),
            target.iSlots or 0, mode, target.sTag or "-"
        )
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. info .. "|")
        return true
    elseif cmd == "!say" and rest ~= "" then
        Core.SendToAll("<" .. sBot .. "> " .. rest .. "|")
        return true
    elseif cmd == "!announce" and rest ~= "" then
        Core.SendToAll("<" .. sBot .. "> ═══ ОБЪЯВЛЕНИЕ ═══\n" .. rest .. "\n══════════════════|")
        return true
    elseif cmd == "!masspm" and rest ~= "" then
        Core.SendPmToAll(sBot, "[Объявление] " .. rest)
        Core.SendToUser(tUser, "<" .. sBot .. "> Массовое ЛС отправлено всем онлайн.|")
        return true
    end

    return false
end
