-- Антиреклама чужих хабов и ссылок (DCBEELINEKZ)
-- Блокирует dchub://, adc://, adcs:// и уведомляет операторов

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tWarns = {}
local MAX_WARNS = 3

local tPatterns = {
    "dchub://[%w%._%-:]+",
    "adcs?://[%w%._%-:]+",
    "nmdcs://[%w%._%-:]+",
    "magnet:%?xt=urn:btih:",
    "t%.me/[%w_]+"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function isAdvertising(text)
    local lower = text:lower()
    for _, pat in ipairs(tPatterns) do
        if lower:match(pat) then
            return true
        end
    end
    return false
end

function ChatArrival(tUser, sData)
    if tUser.iProfile == 0 or tUser.iProfile == 1 then
        return false
    end
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end

    if isAdvertising(msg) then
        local key = tUser.sNick:lower()
        tWarns[key] = (tWarns[key] or 0) + 1
        Core.SendToOps("<" .. sBot .. "> [Антиреклама] " .. tUser.sNick .. " (" .. tUser.sIP .. ") попытался отправить ссылку: " .. msg .. "|")
        if tWarns[key] >= MAX_WARNS then
            BanMan.TempBan(tUser, 30, "Реклама сторонних ресурсов", sBot, false)
            tWarns[key] = nil
        else
            Core.SendToUser(tUser, "<" .. sBot .. "> Реклама запрещена! Предупреждение " .. tWarns[key] .. "/" .. MAX_WARNS .. "|")
        end
        return true
    end
    return false
end
