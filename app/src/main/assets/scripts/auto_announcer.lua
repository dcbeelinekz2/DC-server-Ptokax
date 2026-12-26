-- Периодические объявления по таймеру (каждые 5 минут) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local nTimerId = nil
local iIndex = 1

local tMessages = {
    "Напоминание: используйте !help для просмотра доступных команд.",
    "Проверяйте актуальные правила хаба командой !rules.",
    "Этот хаб работает на PtokaX для Android от DCBEELINEKZ!"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    nTimerId = TmrMan.AddTimer(300000, "AnnounceTick")
end

function AnnounceTick()
    if Core.GetUsersCount() > 0 then
        Core.SendToAll("<" .. sBot .. "> " .. tMessages[iIndex] .. "|")
        iIndex = (iIndex % #tMessages) + 1
    end
end

function OnExit()
    if nTimerId then
        TmrMan.RemoveTimer(nTimerId)
    end
end
