-- Голосования и опросы прямо в чате (DCBEELINEKZ)
-- Команды: !poll create Вопрос | Вариант1 | Вариант2, !vote <номер>, !poll, !poll end

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tPoll = nil

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function formatResults()
    if not tPoll then return "Активных голосований нет." end
    local total = 0
    for _, count in ipairs(tPoll.counts) do total = total + count end
    local lines = { "Опрос: " .. tPoll.question .. " (голосов: " .. total .. ")" }
    for i, opt in ipairs(tPoll.options) do
        local c = tPoll.counts[i] or 0
        local pct = (total > 0) and math.floor((c / total) * 100) or 0
        table.insert(lines, i .. ". " .. opt .. " — " .. c .. " (" .. pct .. "%)")
    end
    return table.concat(lines, "\n")
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!poll" then
        if rest == "" then
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. formatResults() .. "|")
            return true
        end
        local sub, body = rest:match("^(%S+)%s*(.*)$")
        sub = sub and sub:lower() or ""
        if sub == "create" then
            if tUser.iProfile ~= 0 and tUser.iProfile ~= 1 then
                Core.SendToUser(tUser, "<" .. sBot .. "> Создавать опросы могут только операторы.|")
                return true
            end
            local parts = {}
            for part in body:gmatch("[^|]+") do
                local trimmed = part:match("^%s*(.-)%s*$")
                if trimmed ~= "" then table.insert(parts, trimmed) end
            end
            if #parts < 3 then
                Core.SendToUser(tUser, "<" .. sBot .. "> Формат: !poll create Вопрос | Вариант1 | Вариант2|")
                return true
            end
            local q = table.remove(parts, 1)
            local counts = {}
            for i = 1, #parts do counts[i] = 0 end
            tPoll = { question = q, options = parts, counts = counts, voters = {} }
            Core.SendToAll("<" .. sBot .. "> Новый опрос! Голосуйте командой !vote <номер>:\n" .. formatResults() .. "|")
            return true
        elseif sub == "end" then
            if tUser.iProfile ~= 0 and tUser.iProfile ~= 1 then return true end
            Core.SendToAll("<" .. sBot .. "> Опрос завершён! Итоги:\n" .. formatResults() .. "|")
            tPoll = nil
            return true
        end
    elseif cmd == "!vote" then
        if not tPoll then
            Core.SendToUser(tUser, "<" .. sBot .. "> Сейчас нет активного опроса.|")
            return true
        end
        local idx = tonumber(rest)
        if not idx or idx < 1 or idx > #tPoll.options then
            Core.SendToUser(tUser, "<" .. sBot .. "> Выберите номер от 1 до " .. #tPoll.options .. ".|")
            return true
        end
        local key = tUser.sNick:lower()
        if tPoll.voters[key] then
            Core.SendToUser(tUser, "<" .. sBot .. "> Вы уже проголосовали!|")
            return true
        end
        tPoll.voters[key] = idx
        tPoll.counts[idx] = (tPoll.counts[idx] or 0) + 1
        Core.SendToUser(tUser, "<" .. sBot .. "> Ваш голос за «" .. tPoll.options[idx] .. "» учтён!|")
        return true
    end
    return false
end
