-- Фильтр запрещённых слов с системой предупреждений (DCBEELINEKZ)
-- При 3 нарушениях автоматически выдаётся TempBan на 15 минут

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tOffenses = {}
local LIMIT = 3

local tBadWords = {
    "дурак", "идиот", "спам", "флудераст", "взлом", "читер"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    if tUser.iProfile == 0 or tUser.iProfile == 1 then
        return false
    end
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg or msg:sub(1, 1) == "!" then return false end

    local lower = msg:lower()
    for _, word in ipairs(tBadWords) do
        if lower:find(word, 1, true) then
            local key = tUser.sNick:lower()
            tOffenses[key] = (tOffenses[key] or 0) + 1
            Core.SendToOps("<" .. sBot .. "> [Фильтр] " .. tUser.sNick .. ": сработало слово «" .. word .. "» (" .. tOffenses[key] .. "/" .. LIMIT .. ")|")
            if tOffenses[key] >= LIMIT then
                BanMan.TempBan(tUser, 15, "Систематическое нарушение лексики", sBot, false)
                tOffenses[key] = nil
            else
                Core.SendToUser(tUser, "<" .. sBot .. "> Сообщение заблокировано фильтром. Предупреждение " .. tOffenses[key] .. "/" .. LIMIT .. "|")
            end
            return true
        end
    end
    return false
end
