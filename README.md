# PtokaX для Android (DC++ Hub Server + Lua)

**Автор / Author:** **DCBEELINEKZ**

![Author](https://img.shields.io/badge/Author-DCBEELINEKZ-FFCC00?style=for-the-badge&logoColor=0A0A0A&labelColor=0A0A0A)
![Platform](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Lua](https://img.shields.io/badge/Lua-5.2_(LuaJ)-2C2D72?style=for-the-badge&logo=lua&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)

Полноценный локальный **NMDC (DC++) хаб-сервер PtokaX** для Android от **DCBEELINEKZ** с поддержкой **Lua-скриптов (Lua 5.2 через LuaJ)**, управлением пользователями, профилями, банами, встроенным редактором скриптов, живой консолью и всеми ключевыми настройками сервера.

> **Language / Язык:** [Русский](#возможности) · [English Summary](#english-summary)

---

## Возможности

- **Реальный TCP-сервер NMDC (DC++)**
  - Работает прямо на устройстве в фоне через Android Foreground Service (`dataSync`).
  - Поддержка нескольких портов (по умолчанию `4111`, т.к. на не-root Android порты `< 1024` заблокированы системой).
  - Автоопределение локального IPv4 адреса (Wi-Fi / LAN / Hotspot) и копирование ссылки `dchub://IP:PORT` в одно касание.
  - Полное рукопожатие NMDC: `$Lock`, `$Supports`, `$Key`, `$ValidateNick`, `$GetPass`/`$MyPass`, `$Version`, `$GetNickList`, `$MyINFO`, `$HubName`, `$HubTopic`, `$OpList`, `$UserIP`, `$Search`/`$SR`, `$ConnectToMe`/`$RevConnectToMe`, `$To:`, `$Kick`, `$OpForceMove`, `$Quit`.
  - Проверка `$Key` перед входом, UTF-8-safe разбор команд между TCP-пакетами и ограничение размера входящего кадра.
  - Встроенный бот хаба (настраиваемый ник, описание, e-mail) и OpChat для операторов.
- **Поддержка Lua-скриптов (совместимый PtokaX Lua API)**
  - Добавление скриптов через **Импорт `.lua`** (Storage Access Framework — без лишних разрешений на память).
  - Создание скриптов из встроенного шаблона PtokaX и редактирование во встроенном редакторе с моноширинным шрифтом `JetBrains Mono`, нумерацией строк, панелью сниппетов API и проверкой синтаксиса.
  - Включение/отключение каждого скрипта на лету, изменение порядка запуска, перезагрузка всех скриптов, просмотр ошибок выполнения в реальном времени и экспорт `.lua`.
  - Поддержка хуков: `OnStartup`, `OnExit`, `UserConnected`, `RegConnected`, `OpConnected`, `UserDisconnected`, `ChatArrival`, `ToArrival`, `SearchArrival`, `ConnectToMeArrival`, `OnTimer`.
  - Библиотеки API: `Core`, `SetMan`, `RegMan`, `BanMan`, `ProfMan`, `TmrMan`, `ScriptMan`.
  - Безопасная песочница (отключены `os.execute`, `io.popen`, `os.exit` и рефлексия Java).
  - В комплекте **24 готовых Lua-скрипта** на все случаи жизни (подробный каталог в [`scripts/README.md`](scripts/README.md)): по умолчанию включены `welcome_bot.lua` и `chat_commands.lua`, остальные 22 добавлены **выключенными** (антиреклама, фильтр слов, антифлуд, NickGuard, система варнов, «Тихий час», инструменты операторов, викторина, русская рулетка, 8-Ball, «Угадай число», голосования, карма, `!seen`, `!afk`, рекорды, офлайн-почта, калькулятор, планировщик MOTD и др.).
- **Пользователи, профили и баны**
  - Просмотр онлайн-пользователей (ник, IP, клиент, шара, слоты, профиль) с быстрыми действиями: ЛС, кик, бан, временный бан, редирект.
  - Регистрация пользователей с безопасным хешированием паролей (salted SHA-256).
  - Постоянные и временные баны по IP и/или нику с причиной и сроком действия.
  - Настраиваемые профили прав (`Master`, `Operator`, `VIP`, `Reg`) как в классическом PtokaX.
- **Живая консоль и чат**
  - Поток событий в реальном времени с фильтрацией (`Все`, `Чат`, `Lua`, `Сеть`, `Ошибки`), поиском, очисткой и экспортом лога.
  - Отправка сообщений в общий чат от лица сервера и выполнение встроенных админ-команд (`!help`, `!stats`, `!users`, `!uptime`, `!kick`, `!ban`, `!tempban`, `!unban`, `!reguser`, `!delreg`, `!topic`, `!reload`).
- **Полный набор настроек PtokaX**
  - Основное (имя, описание, топик, адрес, автозапуск, только для зарегистрированных).
  - Сеть и порты (TCP-порт, дополнительные порты, макс. пользователей, таймаут, валидация `$Key`).
  - Правила и лимиты (мин./макс. длина ника, мин. шара в МБ, макс. слотов, фильтр пассивного режима, редирект при заполнении).
  - Защита и антифлуд (лимит сообщений, длина строки, авто-бан при флуде, блокировка дубликатов).
  - Бот и OpChat (ники, описания, режим работы).
  - Приветствие, правила и MOTD.
  - Резервное копирование (экспорт/импорт конфигурации JSON) и переключатель темы (Тёмная / Светлая / Системная).

---

## Стек технологий

- **Kotlin** + **Jetpack Compose** + **Material Design 3**
- **Room Database** (KSP) — локальное хранение настроек, пользователей, банов, профилей, метаданных скриптов и логов
- **Kotlin Coroutines & Flow** — неблокирующий TCP-сервер и реактивный UI
- **LuaJ 3.0.1 (`org.luaj:luaj-jse`)** — чистая Java-реализация Lua 5.2 без нативных `.so` библиотек (работает на ARM64, ARMv7, x86_64)
- **Android Foreground Service** — стабильная работа сервера в фоне
- **Адаптивный UI** — `NavigationBar` на смартфонах и `NavigationRail` на планшетах/складных устройствах

---

## Подключение с DC++ клиента

1. Подключите телефон и ПК/другие устройства к одной Wi-Fi сети (или включите точку доступа на телефоне).
2. Запустите хаб в приложении **PtokaX**.
3. Скопируйте адрес вида `dchub://192.168.1.42:4111`.
4. Откройте любой NMDC-клиент (**ApexDC++**, **FlylinkDC++**, **StrongDC++**, **AirDC++**, **EiskaltDC++**, **GreylinkDC++**) и добавьте адрес в Избранные хабы.

> **Важно:** На устройствах без root ОС Android запрещает прослушивание портов ниже `1024`, поэтому по умолчанию используется порт `4111`.

---

## Сборка APK без ошибок

### Требования
- JDK 17+
- Android SDK (compileSdk 37, minSdk 24)
- Gradle 8.x / 9.x (или встроенный `./gradlew`)

### Локальная сборка

```bash
git clone https://github.com/dcbeelinekz2/DC-server-Ptokax.git
cd DC-server-Ptokax

# Запуск модульных тестов (NMDC протокол + Lua движок)
./gradlew :app:testDebugUnitTest

# Сборка Debug APK
./gradlew :app:assembleDebug

# Сборка подписанного Release APK (предварительно задайте переменные подписи)
./gradlew :app:assembleRelease
```

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Подписанный Release APK: `app/build/outputs/apk/release/app-release.apk`

Для Release задайте `KEYSTORE_PATH`, `STORE_PASSWORD` и `KEY_PASSWORD` в окружении сборки; alias ключа — `upload`. Храните keystore и пароли вне репозитория и сделайте защищённую резервную копию: без этого ключа нельзя подписать обновление, которое установится поверх уже опубликованного приложения. Не передавайте приватный keystore в CI или в репозиторий. Workflow GitHub Actions собирает Debug APK и запускает тесты; для подписанной Release-сборки используйте доверенную локальную машину с Android SDK.

Для автоматической подписанной сборки в GitHub Actions добавьте в **Settings → Secrets and variables → Actions** секреты `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` и `ANDROID_KEY_PASSWORD`. Значение первого секрета — base64 содержимого `.jks`; остальные — пароль хранилища и пароль ключа `upload`. Сам keystore никогда не коммитится в репозиторий.

### Сборка через GitHub Actions
В репозитории уже настроен workflow `.github/workflows/android-build.yml`:
1. Запушьте код в ветку `main` (или `master`).
2. Перейдите во вкладку **Actions** в GitHub.
3. Дождитесь выполнения **Android Build & Test**.
4. Скачайте готовый APK из раздела **Artifacts → PtokaX-DCBEELINEKZ-debug-apk**.

---

## Пример совместимого Lua-скрипта

```lua
-- Пример скрипта для PtokaX Android
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    Core.SendToOps("<" .. sBot .. "> Скрипт успешно запущен!")
end

function UserConnected(tUser)
    Core.SendToUser(tUser, "<" .. sBot .. "> Добро пожаловать, " .. tUser.sNick .. "!")
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if msg == "!hello" then
        Core.SendToAll("<" .. sBot .. "> Привет, " .. tUser.sNick .. "!")
        return true -- подавить исходное сообщение
    end
end
```

---

## English Summary

**PtokaX for Android** is a self-hosted NMDC (DC++) hub server built with Kotlin, Jetpack Compose, Material 3, Room, and LuaJ. It runs directly on your Android device via a Foreground Service and supports:
- Multi-client NMDC TCP server with full handshake, chat, PMs, active/passive search, and transfer negotiation.
- Enforced NMDC `$Key` validation and UTF-8-safe command framing across TCP reads.
- Real **Lua 5.2 scripting** compatible with classic PtokaX APIs (`Core`, `SetMan`, `RegMan`, `BanMan`, `ProfMan`, `TmrMan`, `ScriptMan`), complete with SAF `.lua` import/export and an in-app code editor.
- User/Operator registration (salted SHA-256), permanent & temporary bans, customizable permission profiles, live console & admin commands, and full server settings.
- Out-of-the-box GitHub Actions workflow (`.github/workflows/android-build.yml`) to test and build the APK cleanly.

## Лицензия

Проект распространяется под лицензией [MIT](LICENSE).
