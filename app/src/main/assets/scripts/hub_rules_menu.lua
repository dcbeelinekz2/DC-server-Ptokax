-- Информационное меню хаба: !faq, !contacts, !links, !cmdlist (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd = msg:match("^(%S+)")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!faq" then
        local text = "Частые вопросы (FAQ):\n" ..
            "1. Как качать? Нажмите правой кнопкой по нику → «Скачать список файлов».\n" ..
            "2. Как искать? Откройте поиск и введите название файла (минимум 3 символа).\n" ..
            "3. Не работает скачка? Переключитесь в пассивный или активный режим в клиенте."
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. text .. "|")
        return true
    elseif cmd == "!contacts" then
        local hub = SetMan.GetString(0) or "PtokaX Hub"
        local email = SetMan.GetString(4) or "не указан"
        Core.SendToUser(tUser, "<" .. sBot .. "> Хаб: " .. hub .. " | E-mail админа: " .. email .. " | Поддержка: DCBEELINEKZ|")
        return true
    elseif cmd == "!links" then
        Core.SendToUser(tUser, "<" .. sBot .. "> Популярные клиенты: ApexDC++, FlylinkDC++, AirDC++, EiskaltDC++|")
        return true
    elseif cmd == "!cmdlist" then
        local text = "Команды скриптов:\n" ..
            "Инфо: !faq, !contacts, !links, !seen, !records, !afk, !back, !tell\n" ..
            "Фан: !time, !dice, !coin, !8ball, !joke, !quote, !calc, !karma\n" ..
            "Игры: !quiz, !guess, !roulette, !poll\n" ..
            "Операторам: !warn, !warns, !chatlock, !whois, !say, !announce"
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. text .. "|")
        return true
    end
    return false
end
