package com.example.data

data class StarterScriptSpec(
    val fileName: String,
    val displayName: String,
    val description: String,
    val enabledByDefault: Boolean = false
)

data class LuaSnippet(
    val label: String,
    val code: String
)

object StarterScripts {
    /**
     * All 24 bundled scripts mirrored from GitHub `/scripts/` into `assets/scripts/`.
     * Only `welcome_bot.lua` and `chat_commands.lua` are enabled by default;
     * every other script is installed disabled so the hub owner chooses what to activate.
     */
    val bundled: List<StarterScriptSpec> = listOf(
        // Инфо и автоматизация
        StarterScriptSpec("welcome_bot.lua", "Welcome Bot", "[Инфо] Приветствует новых пользователей, показывает онлайн и приветствие операторам", true),
        StarterScriptSpec("chat_commands.lua", "Chat Commands", "[Инфо] Команды чата: !time, !dice, !coin, !hubinfo, !topshare", true),
        StarterScriptSpec("auto_announcer.lua", "Auto Announcer", "[Инфо] Периодические объявления в общий чат по таймеру TmrMan"),
        StarterScriptSpec("motd_scheduler.lua", "MOTD Scheduler", "[Инфо] Автоматическая смена топика хаба по времени суток (утро/день/вечер/ночь)"),
        StarterScriptSpec("seen_tracker.lua", "Seen Tracker", "[Инфо] История последнего визита и длительность сессии (!seen <ник>)"),
        StarterScriptSpec("afk_away.lua", "AFK / Away Status", "[Инфо] Статус «Отошёл» и автоответ при упоминании в чате (!afk, !back)"),
        StarterScriptSpec("stats_records.lua", "Hub Records", "[Инфо] Рекорды онлайна, максимальной шары и счётчики (!records)"),
        StarterScriptSpec("hub_rules_menu.lua", "FAQ & Commands Menu", "[Инфо] Справка и меню: !faq, !contacts, !links, !cmdlist"),
        StarterScriptSpec("offline_messages.lua", "Offline Mail", "[Инфо] Офлайн-почта (!tell <ник> <сообщение>) — доставка при входе"),

        // Модерация и администрирование
        StarterScriptSpec("antispam.lua", "AntiSpam & Caps Guard", "[Модерация] Блокирует капс и повторяющиеся сообщения в чате"),
        StarterScriptSpec("anti_advertise.lua", "Anti-Advertise", "[Модерация] Антиреклама чужих хабов (dchub://, adc://, magnet:, t.me/) с авто-баном"),
        StarterScriptSpec("bad_words_filter.lua", "Bad Words Filter", "[Модерация] Фильтр запрещённых слов (3 предупреждения → TempBan 15 мин.)"),
        StarterScriptSpec("flood_shield.lua", "Flood Shield", "[Модерация] Расширенный антифлуд для чата и поисковых запросов \$Search"),
        StarterScriptSpec("nick_guard.lua", "Nick Guard", "[Модерация] Блокирует фейковые служебные ники (admin, root, только цифры)"),
        StarterScriptSpec("warn_system.lua", "Warn System", "[Модерация] Система предупреждений (!warn, !warns, !clearwarns) с авто-баном"),
        StarterScriptSpec("chat_lock.lua", "Chat Lock (Тихий час)", "[Админ] Блокировка общего чата (!chatlock on/off) — пишут только операторы"),
        StarterScriptSpec("op_tools.lua", "Operator Tools", "[Админ] Команды операторов: !ops, !whois, !say, !announce, !masspm"),

        // Игры, фан и утилиты
        StarterScriptSpec("trivia_quiz.lua", "Trivia Quiz", "[Игры] Викторина в чате с подсказками и таблицей лидеров (!quiz, !hint, !skip, !topquiz)"),
        StarterScriptSpec("russian_roulette.lua", "Russian Roulette", "[Игры] Русская рулетка с киком на 1 минуту (!roulette, !rstats)"),
        StarterScriptSpec("magic_8ball.lua", "Magic 8-Ball & Jokes", "[Игры] Магический шар предсказаний, шутки и цитаты (!8ball, !joke, !quote)"),
        StarterScriptSpec("guess_number.lua", "Guess the Number", "[Игры] Игра «Угадай число» от 1 до 100 (!guess, !g <число>)"),
        StarterScriptSpec("poll_voting.lua", "Chat Polls & Voting", "[Игры] Опросы и голосования в чате (!poll create, !vote, !poll end)"),
        StarterScriptSpec("karma_rep.lua", "Karma / Reputation", "[Игры] Система репутации (ник++ / ник--, !karma, !topkarma)"),
        StarterScriptSpec("calculator.lua", "Safe Calculator", "[Инфо] Безопасный калькулятор и конвертер размеров (!calc, !bytes)")
    )

    val newScriptTemplate: String = """
-- Новый скрипт для PtokaX Android (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
    print("Скрипт загружен!")
end

function OnExit()
    print("Скрипт остановлен.")
end

function UserConnected(tUser)
    Core.SendToUser(tUser, "<" .. sBot .. "> Привет, " .. tUser.sNick .. "!|")
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if msg == "!ping" then
        Core.SendToUser(tUser, "<" .. sBot .. "> pong!|")
        return true
    end
    return false
end
""".trimIndent()

    val apiSnippets: List<LuaSnippet> = listOf(
        LuaSnippet("SendToAll", "Core.SendToAll(\"<\" .. sBot .. \"> Текст|\")"),
        LuaSnippet("SendToUser", "Core.SendToUser(tUser, \"<\" .. sBot .. \"> Текст|\")"),
        LuaSnippet("SendPm", "Core.SendPmToNick(tUser.sNick, sBot, \"Личное сообщение\")"),
        LuaSnippet("GetUsers", "local users = Core.GetOnlineUsers()"),
        LuaSnippet("ChatArrival", "function ChatArrival(tUser, sData)\n    \n    return false\nend"),
        LuaSnippet("UserConnected", "function UserConnected(tUser)\n    \nend"),
        LuaSnippet("SetMan.Get", "SetMan.GetString(0)"),
        LuaSnippet("BanMan.Ban", "BanMan.Ban(tUser.sNick, \"Причина\", sBot, false)"),
        LuaSnippet("RegMan.Add", "RegMan.AddReg(\"nick\", \"pass\", 3)"),
        LuaSnippet("TmrMan", "TmrMan.AddTimer(60000, \"OnTick\")")
    )
}
