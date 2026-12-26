-- Система кармы / репутации (ник++ / ник-- / !karma / !topkarma) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tKarma = {}
local tCooldown = {}
local COOLDOWN_SEC = 60

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end

    -- Проверка nick++ / nick--
    local target, op = msg:match("^([%w_%-]+)(%+%+)$")
    if not target then target, op = msg:match("^([%w_%-]+)(%-%-)$") end
    if target and op then
        if target:lower() == tUser.sNick:lower() then
            Core.SendToUser(tUser, "<" .. sBot .. "> Нельзя менять карму самому себе!|")
            return true
        end
        local cdKey = tUser.sNick:lower() .. ":" .. target:lower()
        local now = os.time()
        if tCooldown[cdKey] and (now - tCooldown[cdKey]) < COOLDOWN_SEC then
            local left = COOLDOWN_SEC - (now - tCooldown[cdKey])
            Core.SendToUser(tUser, "<" .. sBot .. "> Подождите " .. left .. " сек. перед повторной оценкой.|")
            return true
        end
        tCooldown[cdKey] = now
        local key = target:lower()
        local delta = (op == "++") and 1 or -1
        tKarma[key] = (tKarma[key] or 0) + delta
        local verb = (delta > 0) and "повысил(а)" or "понизил(а)"
        Core.SendToAll("<" .. sBot .. "> " .. tUser.sNick .. " " .. verb .. " карму " .. target .. " → " .. tKarma[key] .. "|")
        return true
    end

    local cmd, arg = msg:match("^(%S+)%s*(.*)$")
    cmd = cmd and cmd:lower() or ""
    if cmd == "!karma" then
        local who = (arg ~= "" and arg) or tUser.sNick
        local score = tKarma[who:lower()] or 0
        Core.SendToUser(tUser, "<" .. sBot .. "> Карма " .. who .. ": " .. score .. "|")
        return true
    elseif cmd == "!topkarma" then
        local list = {}
        for k, v in pairs(tKarma) do
            table.insert(list, { nick = k, score = v })
        end
        table.sort(list, function(a, b) return a.score > b.score end)
        if #list == 0 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Таблица кармы пока пуста.|")
        else
            local lines = { "Топ кармы:" }
            for i = 1, math.min(10, #list) do
                table.insert(lines, i .. ". " .. list[i].nick .. " — " .. list[i].score)
            end
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. table.concat(lines, "\n") .. "|")
        end
        return true
    end
    return false
end
