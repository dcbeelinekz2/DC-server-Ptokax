-- Система предупреждений (варнов) для операторов (DCBEELINEKZ)
-- Команды: !warn <ник> <причина>, !warns [ник], !clearwarns <ник>

local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local tWarns = {}
local BAN_AT = 3

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!warns" then
        local target = (rest ~= "" and rest) or tUser.sNick
        local list = tWarns[target:lower()]
        if not list or #list == 0 then
            Core.SendToUser(tUser, "<" .. sBot .. "> У " .. target .. " нет предупреждений.|")
        else
            local lines = { "Предупреждения " .. target .. " (" .. #list .. "/" .. BAN_AT .. "):" }
            for i, w in ipairs(list) do
                table.insert(lines, i .. ". " .. w.reason .. " (выдал: " .. w.by .. ", " .. w.time .. ")")
            end
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. table.concat(lines, "\n") .. "|")
        end
        return true
    end

    if tUser.iProfile ~= 0 and tUser.iProfile ~= 1 then
        return false
    end

    if cmd == "!warn" then
        local nick, reason = rest:match("^(%S+)%s*(.*)$")
        if not nick then
            Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !warn <ник> <причина>|")
            return true
        end
        if reason == "" then reason = "Нарушение правил" end
        local key = nick:lower()
        tWarns[key] = tWarns[key] or {}
        table.insert(tWarns[key], {
            reason = reason,
            by = tUser.sNick,
            time = os.date("%d.%m %H:%M")
        })
        local count = #tWarns[key]
        Core.SendToAll("<" .. sBot .. "> " .. nick .. " получил(а) предупреждение " .. count .. "/" .. BAN_AT .. " от " .. tUser.sNick .. ": " .. reason .. "|")
        if count >= BAN_AT then
            BanMan.TempBan(nick, 60, "Достигнут лимит предупреждений: " .. reason, tUser.sNick, false)
            tWarns[key] = nil
        end
        return true
    elseif cmd == "!clearwarns" then
        if rest == "" then
            Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !clearwarns <ник>|")
            return true
        end
        tWarns[rest:lower()] = nil
        Core.SendToUser(tUser, "<" .. sBot .. "> Предупреждения пользователя " .. rest .. " очищены.|")
        return true
    end

    return false
end
