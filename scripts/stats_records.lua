-- Рекорды и статистика хаба (!records) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local iPeakUsers = 0
local sPeakUsersDate = "-"
local iPeakShare = 0
local sPeakShareDate = "-"
local iTotalJoins = 0
local iTotalMessages = 0

local function fmtShare(b)
    if b < 1024 * 1024 then return string.format("%.1f КБ", b / 1024) end
    if b < 1024 * 1024 * 1024 then return string.format("%.1f МБ", b / (1024 * 1024)) end
    return string.format("%.2f ГБ", b / (1024 * 1024 * 1024))
end

local function updateRecords()
    local c = Core.GetUsersCount()
    if c > iPeakUsers then
        iPeakUsers = c
        sPeakUsersDate = os.date("%d.%m.%Y %H:%M")
    end
    local s = Core.GetCurrentSharedSize()
    if s > iPeakShare then
        iPeakShare = s
        sPeakShareDate = os.date("%d.%m.%Y %H:%M")
    end
end

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    updateRecords()
end

function UserConnected(tUser)
    iTotalJoins = iTotalJoins + 1
    updateRecords()
end
function RegConnected(tUser) UserConnected(tUser) end
function OpConnected(tUser) UserConnected(tUser) end

function ChatArrival(tUser, sData)
    iTotalMessages = iTotalMessages + 1
    updateRecords()
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if msg and msg:lower() == "!records" then
        local text = string.format(
            "═══ Рекорды хаба ═══\n• Пик онлайна: %d (%s)\n• Макс. шара: %s (%s)\n• Всего подключений: %d\n• Сообщений в сессии: %d",
            iPeakUsers, sPeakUsersDate, fmtShare(iPeakShare), sPeakShareDate, iTotalJoins, iTotalMessages
        )
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. text .. "|")
        return true
    end
    return false
end
