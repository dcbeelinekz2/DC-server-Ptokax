# Вклад в проект / Contributing

Спасибо за интерес к развитию **PtokaX для Android** (автор: **DCBEELINEKZ**)!

## Как помочь
1. Сделайте Fork репозитория и создайте ветку (`git checkout -b feature/my-feature`).
2. Следуйте стилю Kotlin + Jetpack Compose и архитектуре MVVM.
3. Добавляйте юнит-тесты для изменений в протоколе NMDC или Lua API.
4. Убедитесь, что сборка и тесты проходят:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```
5. Отправьте Pull Request с описанием изменений.

## Добавление встроенных Lua-скриптов
Убедитесь, что скрипт использует стандартные API PtokaX (`Core`, `SetMan`, `RegMan`, `BanMan`, `ProfMan`, `TmrMan`, `ScriptMan`) и не полагается на внешние нативные библиотеки (`.dll`/`.so`).
