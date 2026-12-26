-- Русская рулетка в чате (!roulette, !rstats) (DCBEELINEKZ)
-- При «выстреле» игрок получает кик (или бан на 1 минуту если НЕ оператор)

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local iChamber = 1
local tStats = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    math.randomseed(os.time())
    iChamber = math.random(1, 6)
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd = msg:lower()

    if cmd == "!roulette" then
        local key = tUser.sNick
        tStats[key] = tStats[key] or { survived = 0, shot = 0 }
        if iChamber == 1 then
            tStats[key].shot = tStats[key].shot + 1
            iChamber = math.random(1, 6)
            if tUser.iProfile == 0 or tUser.iProfile == 1 then
                Core.SendToAll("<" .. sBot .. "> БАХ! " .. tUser.sNick .. " поймал(а) пулю, но статус оператора спас от кика!|")
            else
                Core.SendToAll("<" .. sBot .. "> БАХ! " .. tUser.sNick .. " не повезло — временный отдых на 1 минуту!|")
                BanMan.TempBan(tUser, 1, "Русская рулетка", sBot, false)
            end
        else
            iChamber = iChamber - 1
            tStats[key].survived = tStats[key].survived + 1
            Core.SendToAll("<" .. sBot .. "> *Щёлк!* " .. tUser.sNick .. " выжил(а)! (осталось патронников: " .. iChamber .. ")|")
        end
        return true
    elseif cmd == "!rstats" then
        local st = tStats[tUser.sNick] or { survived = 0, shot = 0 }
        Core.SendToUser(tUser, "<" .. sBot .. "> Рулетка (" .. tUser.sNick .. "): выжил " .. st.survived .. " раз, выбыл " .. st.shot .. " раз.|")
        return true
    end
    return false
end
