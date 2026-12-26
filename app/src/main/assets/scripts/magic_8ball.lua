-- Магический шар, шутки и цитаты (!8ball, !joke, !quote) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

local tAnswers = {
    "Бесспорно!", "Определённо да.", "Без сомнений.", "Можешь быть уверен в этом.",
    "Вероятнее всего.", "Хорошие перспективы.", "Знаки говорят — да.",
    "Пока не ясно, попробуй снова.", "Спроси позже.", "Лучше не рассказывать.",
    "Даже не думай.", "Мой ответ — нет.", "Весьма сомнительно."
}

local tJokes = {
    "Программист ставит на тумбочку два стакана: один с водой — если захочет пить, второй пустой — если не захочет.",
    "В мире есть 10 типов людей: те, кто понимает двоичную систему, и те, кто нет.",
    "— Почему админ любит DC++? — Потому что там все свои файлы честно расшарили!",
    "Хороший код — это как хорошая шутка: если его приходится долго объяснять, он плохой."
}

local tQuotes = {
    "«Простота — залог надёжности.» — Э. Дейкстра",
    "«Сначала решите проблему, потом пишите код.» — Д. Джонсон",
    "«Код читается гораздо чаще, чем пишется.» — Г. ван Россум",
    "«Работает? Не трогай!» — Народная мудрость системных администраторов"
}

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    math.randomseed(os.time())
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!8ball" then
        local ans = tAnswers[math.random(1, #tAnswers)]
        local prefix = (rest ~= "") and ("Вопрос: «" .. rest .. "» → ") or ""
        Core.SendToAll("<" .. sBot .. "> [Шар судьбы] " .. tUser.sNick .. ", " .. prefix .. ans .. "|")
        return true
    elseif cmd == "!joke" then
        Core.SendToAll("<" .. sBot .. "> [Шутка] " .. tJokes[math.random(1, #tJokes)] .. "|")
        return true
    elseif cmd == "!quote" then
        Core.SendToAll("<" .. sBot .. "> [Цитата] " .. tQuotes[math.random(1, #tQuotes)] .. "|")
        return true
    end
    return false
end
