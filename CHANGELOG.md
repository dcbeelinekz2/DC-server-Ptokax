# Changelog

## v1.0.0 (2026-12-26)
- Первый релиз **PtokaX для Android**.
- Реализован TCP NMDC (DC++) сервер с поддержкой `$Lock`/`$Key`, `$Supports`, `$ValidateNick`, `$GetPass`/`$MyPass`, `$MyINFO`, `$Search`/`$SR`, `$ConnectToMe`/`$RevConnectToMe`, публичного чата и ЛС.
- Интегрирован движок Lua 5.2 (LuaJ) с безопасной песочницей и PtokaX Lua API (`Core`, `SetMan`, `RegMan`, `BanMan`, `ProfMan`, `TmrMan`, `ScriptMan`).
- Добавлены 4 предустановленных Lua-скрипта (`welcome_bot.lua`, `chat_commands.lua`, `antispam.lua`, `auto_announcer.lua`).
- Добавлен встроенный редактор Lua-скриптов с проверкой синтаксиса, сниппетами API и импортом/экспортом `.lua`.
- Реализовано управление онлайн-пользователями, зарегистрированными аккаунтами (salted SHA-256), банами и профилями прав.
- Добавлены полные настройки сервера, живая консоль с командами, резервное копирование JSON и работа в фоне через Foreground Service.
- Добавлены GitHub Actions workflow, README, LICENSE и CONTRIBUTING.
