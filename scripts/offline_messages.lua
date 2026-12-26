-- Офлайн-почта (!tell <ник> <сообщение>) (DCBEELINEKZ)
-- Доставляет сообщение пользователю при следующем входе на хаб

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tInbox = {}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function deliverMail(tUser)
    local key = tUser.sNick:lower()
    local mails = tInbox[key]
    if mails and #mails > 0 then
        local lines = { "У вас " .. #mails .. " непрочитанных офлайн-сообщений:" }
        for i, m in ipairs(mails) do
            table.insert(lines, i .. ". [" .. m.time .. "] от " .. m.from .. ": " .. m.text)
        end
        Core.SendPmToUser(tUser, sBot, table.concat(lines, "\n"))
        tInbox[key] = nil
    end
end

function UserConnected(tUser) deliverMail(tUser) end
function RegConnected(tUser) deliverMail(tUser) end
function OpConnected(tUser) deliverMail(tUser) end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd or cmd:lower() ~= "!tell" then return false end

    local target, body = rest:match("^(%S+)%s+(.+)$")
    if not target or not body then
        Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !tell <ник> <сообщение>|")
        return true
    end

    if Core.GetUser(target) then
        Core.SendPmToNick(target, sBot, "Сообщение от " .. tUser.sNick .. ": " .. body)
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. target .. " онлайн — сообщение доставлено сразу!|")
    else
        local key = target:lower()
        tInbox[key] = tInbox[key] or {}
        if #tInbox[key] >= 20 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Почтовый ящик пользователя переполнен.|")
            return true
        end
        table.insert(tInbox[key], {
            from = tUser.sNick,
            text = body,
            time = os.date("%d.%m %H:%M")
        })
        Core.SendToUser(tUser, "<" .. sBot .. "> Сообщение для " .. target .. " сохранено и будет доставлено при входе.|")
    end
    return true
end
