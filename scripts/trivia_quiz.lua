-- Викторина в общем чате (!quiz, !hint, !skip, !topquiz) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"
local bActive = false
local iCurrent = nil
local tScores = {}

local tQuestions = {
    { q = "Столица Казахстана?", a = "астана" },
    { q = "Какой порт используется по умолчанию в протоколе NMDC (DC++)?", a = "411" },
    { q = "Самая большая планета Солнечной системы?", a = "юпитер" },
    { q = "Какой язык программирования используется для скриптов PtokaX?", a = "lua" },
    { q = "Сколько бит в одном байте?", a = "8" },
    { q = "Химический символ золота?", a = "au" },
    { q = "Кто создал ядро Linux?", a = "линус" },
    { q = "Какая река самая длинная в мире (классический ответ)?", a = "нил" },
    { q = "В каком году вышел первый Android?", a = "2008" },
    { q = "Сколько мегабайт в одном гигабайте (двоичном)?", a = "1024" },
    { q = "Самый быстрый сухопутный зверь?", a = "гепард" },
    { q = "Столица Японии?", a = "токио" }
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    math.randomseed(os.time())
end

local function askNext()
    iCurrent = math.random(1, #tQuestions)
    local item = tQuestions[iCurrent]
    bActive = true
    Core.SendToAll("<" .. sBot .. "> [Викторина] Вопрос: " .. item.q .. " (подсказка: !hint)|")
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local lower = msg:lower()

    if lower == "!quiz" then
        if bActive and iCurrent then
            Core.SendToUser(tUser, "<" .. sBot .. "> Текущий вопрос: " .. tQuestions[iCurrent].q .. "|")
        else
            askNext()
        end
        return true
    elseif lower == "!hint" and bActive and iCurrent then
        local ans = tQuestions[iCurrent].a
        local hint = ans:sub(1, 2) .. string.rep("*", math.max(1, #ans - 2))
        Core.SendToAll("<" .. sBot .. "> [Викторина] Подсказка: " .. hint .. "|")
        return true
    elseif lower == "!skip" and bActive then
        Core.SendToAll("<" .. sBot .. "> [Викторина] Вопрос пропущен. Ответ: " .. tQuestions[iCurrent].a .. "|")
        askNext()
        return true
    elseif lower == "!topquiz" then
        local list = {}
        for k, v in pairs(tScores) do table.insert(list, { nick = k, pts = v }) end
        table.sort(list, function(a, b) return a.pts > b.pts end)
        if #list == 0 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Пока нет победителей викторины.|")
        else
            local lines = { "Топ викторины:" }
            for i = 1, math.min(10, #list) do
                table.insert(lines, i .. ". " .. list[i].nick .. " — " .. list[i].pts .. " очк.")
            end
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. table.concat(lines, "\n") .. "|")
        end
        return true
    end

    if bActive and iCurrent then
        local expected = tQuestions[iCurrent].a:lower()
        if lower == expected or lower:find(expected, 1, true) then
            local key = tUser.sNick
            tScores[key] = (tScores[key] or 0) + 1
            Core.SendToAll("<" .. sBot .. "> [Викторина] Правильно! " .. tUser.sNick .. " получает очко (всего: " .. tScores[key] .. "). Ответ: " .. expected .. "|")
            bActive = false
            iCurrent = nil
        end
    end
    return false
end
