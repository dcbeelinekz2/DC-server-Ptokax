# Changelog

## v1.0.1 (2026-12-26)
- Добавлено авторство **DCBEELINEKZ** в приложении, метаданных, протоколе и документации (`LICENSE`, `README.md`, `Settings`).
- Обновлён адаптивный значок приложения в фирменном чёрно-жёлтом стиле **DCBEELINEKZ**.
- Исправлен и обновлён GitHub Actions workflow (`.github/workflows/android-build.yml`): переход на Node.js 24 действия (`actions/checkout@v6`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v6`), JDK 21 и автоматическая установка лицензий / Android SDK Platform 37.

## v1.0.0 (2026-12-26)
- Первый релиз **PtokaX для Android** от **DCBEELINEKZ**.
- Реализован TCP NMDC (DC++) сервер с поддержкой `$Lock`/`$Key`, `$Supports`, `$ValidateNick`, `$GetPass`/`$MyPass`, `$MyINFO`, `$Search`/`$SR`, `$ConnectToMe`/`$RevConnectToMe`, публичного чата и ЛС.
- Интегрирован движок Lua 5.2 (LuaJ) с безопасной песочницей и PtokaX Lua API (`Core`, `SetMan`, `RegMan`, `BanMan`, `ProfMan`, `TmrMan`, `ScriptMan`).
- Добавлены 4 предустановленных Lua-скрипта (`welcome_bot.lua`, `chat_commands.lua`, `antispam.lua`, `auto_announcer.lua`).
- Добавлен встроенный редактор Lua-скриптов с проверкой синтаксиса, сниппетами API и импортом/экспортом `.lua`.
- Реализовано управление онлайн-пользователями, зарегистрированными аккаунтами (salted SHA-256), банами и профилями прав.
- Добавлены полные настройки сервера, живая консоль с командами, резервное копирование JSON и работа в фоне через Foreground Service.
