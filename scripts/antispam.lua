-- Простая защита от спама и капса (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tLastMsg = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    if tUser.iProfile == 0 or tUser.iProfile == 1 then
        return false
    end

    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg or msg:sub(1, 1) == "!" then return false end

    local key = tUser.sNick:lower()
    if tLastMsg[key] == msg and #msg > 3 then
        Core.SendToUser(tUser, "<" .. sBot .. "> Пожалуйста, не повторяйте одно и то же сообщение.|")
        return true
    end
    tLastMsg[key] = msg

    if #msg >= 12 then
        local upper, letters = 0, 0
        for ch in msg:gmatch("[A-Za-z]") do
            letters = letters + 1
            if ch:match("[A-Z]") then upper = upper + 1 end
        end
        if letters >= 10 and (upper / letters) > 0.75 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Пожалуйста, отключите Caps Lock.|")
            return true
        end
    end

    return false
end
