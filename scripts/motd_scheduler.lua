-- Авто-смена приветствия и топика по времени суток (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local nTimerId = nil
local lastSlot = -1

local function getTimeGreeting()
    local h = tonumber(os.date("%H")) or 12
    if h >= 5 and h < 12 then
        return 1, "Доброе утро! Приятного общения и высоких скоростей!"
    elseif h >= 12 and h < 18 then
        return 2, "Добрый день! Делитесь файлами и заглядывайте в чат (!help)."
    elseif h >= 18 and h < 23 then
        return 3, "Добрый вечер! Пик активности на хабе — подключайтесь к беседе!"
    else
        return 4, "Доброй ночи! Тихого серфинга и быстрых закачек."
    end
end

function UpdateTopic()
    local slot, text = getTimeGreeting()
    if slot ~= lastSlot then
        lastSlot = slot
        local hubName = SetMan.GetString(0) or "PtokaX Hub"
        SetMan.SetString(10, hubName .. " — " .. text)
        Core.SendToAll("$HubTopic " .. hubName .. " — " .. text .. "|")
    end
end

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    UpdateTopic()
    nTimerId = TmrMan.AddTimer(900000, "UpdateTopic") -- каждые 15 мин
end

function OnExit()
    if nTimerId then
        TmrMan.RemoveTimer(nTimerId)
    end
end
