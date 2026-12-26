-- Расширенный щит от флуда в чате и поиске (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tChatTimes = {}
local tSearchTimes = {}

local CHAT_MAX = 4
local CHAT_WINDOW = 6 -- секунд
local SEARCH_MAX = 3
local SEARCH_WINDOW = 10 -- секунд

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function checkRate(bucket, key, maxCount, windowSec)
    local now = os.time()
    local list = bucket[key]
    if not list then
        list = {}
        bucket[key] = list
    end
    local fresh = {}
    for _, ts in ipairs(list) do
        if now - ts <= windowSec then
            table.insert(fresh, ts)
        end
    end
    if #fresh >= maxCount then
        bucket[key] = fresh
        return false
    end
    table.insert(fresh, now)
    bucket[key] = fresh
    return true
end

function ChatArrival(tUser, sData)
    if tUser.iProfile == 0 or tUser.iProfile == 1 then return false end
    local ok = checkRate(tChatTimes, tUser.sNick:lower(), CHAT_MAX, CHAT_WINDOW)
    if not ok then
        Core.SendToUser(tUser, "<" .. sBot .. "> Слишком быстро! Подождите немного перед следующей отправкой.|")
        return true
    end
    return false
end

function SearchArrival(tUser, sData)
    if tUser.iProfile == 0 or tUser.iProfile == 1 then return false end
    local ok = checkRate(tSearchTimes, tUser.sNick:lower(), SEARCH_MAX, SEARCH_WINDOW)
    if not ok then
        Core.SendToUser(tUser, "<" .. sBot .. "> Антифлуд поиска: не более " .. SEARCH_MAX .. " запросов за " .. SEARCH_WINDOW .. " сек.|")
        return true
    end
    return false
end
