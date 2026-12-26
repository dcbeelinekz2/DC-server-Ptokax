package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode
import com.example.data.HubConfigEntity
import com.example.ui.components.NocCard
import com.example.ui.theme.AmberGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.TerminalEmerald
import com.example.ui.theme.VioletLua
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    config: HubConfigEntity,
    themeMode: AppThemeMode,
    onSaveConfig: (HubConfigEntity) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onExportConfigJson: suspend () -> String,
    onImportConfigJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(config) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(config) {
        draft = config
    }

    val isDirty = draft != config

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportConfigJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (json.isNotBlank()) onImportConfigJson(json)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (isDirty) {
                NocCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    borderColor = SignalCyan.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Несохранённые изменения",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { draft = config }) {
                            Text("Отмена")
                        }
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = { onSaveConfig(draft) },
                            modifier = Modifier.testTag("save_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Сохранить")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "Настройки сервера",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // 1. General
            item {
                SettingsGroupCard(title = "Основное", icon = Icons.Rounded.Hub, accent = SignalCyan) {
                    CfgText("Название хаба", draft.hubName) { draft = draft.copy(hubName = it) }
                    CfgText("Описание хаба", draft.hubDescription) { draft = draft.copy(hubDescription = it) }
                    CfgText("Топик (HubTopic)", draft.hubTopic) { draft = draft.copy(hubTopic = it) }
                    CfgText("Внешний адрес (опц., dchub://...)", draft.hubAddress) { draft = draft.copy(hubAddress = it) }
                    CfgText("E-mail администратора", draft.ownerEmail) { draft = draft.copy(ownerEmail = it) }
                    CfgSwitch("Только для зарегистрированных", draft.registeredOnly) { draft = draft.copy(registeredOnly = it) }
                    CfgSwitch("Автозапуск при открытии приложения", draft.autoStartOnLaunch) { draft = draft.copy(autoStartOnLaunch = it) }
                }
            }

            // 2. Network & Ports
            item {
                SettingsGroupCard(title = "Сеть и порты", icon = Icons.Rounded.Wifi, accent = TerminalEmerald) {
                    CfgNumber("Основной TCP-порт (≥ 1024)", draft.primaryPort.toString()) {
                        draft = draft.copy(primaryPort = (it.toIntOrNull() ?: 4111).coerceIn(1024, 65535))
                    }
                    CfgText("Доп. порты (через запятую)", draft.extraPorts) { draft = draft.copy(extraPorts = it) }
                    CfgNumber("Макс. пользователей", draft.maxUsers.toString()) {
                        draft = draft.copy(maxUsers = (it.toIntOrNull() ?: 200).coerceIn(1, 10000))
                    }
                    CfgNumber("Таймаут сокета (сек)", draft.socketTimeoutSec.toString()) {
                        draft = draft.copy(socketTimeoutSec = (it.toIntOrNull() ?: 60).coerceIn(15, 600))
                    }
                    CfgSwitch("Проверять \$Key при рукопожатии", draft.checkKey) { draft = draft.copy(checkKey = it) }
                }
            }

            // 3. Rules & Limits
            item {
                SettingsGroupCard(title = "Правила и лимиты", icon = Icons.Rounded.Rule, accent = AmberGold) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Мин. ник", draft.minNickLength.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(minNickLength = (it.toIntOrNull() ?: 2).coerceIn(1, 32))
                        }
                        CfgNumber("Макс. ник", draft.maxNickLength.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxNickLength = (it.toIntOrNull() ?: 32).coerceIn(4, 64))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Мин. шара (МБ)", draft.minShareMb.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(minShareMb = (it.toLongOrNull() ?: 0L).coerceAtLeast(0L))
                        }
                        CfgNumber("Макс. шара (ГБ, 0=∞)", draft.maxShareGb.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxShareGb = (it.toLongOrNull() ?: 0L).coerceAtLeast(0L))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Мин. слотов", draft.minSlots.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(minSlots = (it.toIntOrNull() ?: 0).coerceAtLeast(0))
                        }
                        CfgNumber("Макс. слотов (0=∞)", draft.maxSlots.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxSlots = (it.toIntOrNull() ?: 0).coerceAtLeast(0))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Макс. хабов (0=∞)", draft.maxHubs.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxHubs = (it.toIntOrNull() ?: 0).coerceAtLeast(0))
                        }
                        CfgNumber("Макс. длина чата", draft.maxChatMessageLength.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxChatMessageLength = (it.toIntOrNull() ?: 512).coerceIn(32, 4096))
                        }
                    }
                    CfgSwitch("Разрешить активный режим", draft.allowActiveMode) { draft = draft.copy(allowActiveMode = it) }
                    CfgSwitch("Разрешить пассивный режим", draft.allowPassiveMode) { draft = draft.copy(allowPassiveMode = it) }
                    CfgSwitch("Разрешить поиск (\$Search)", draft.allowSearch) { draft = draft.copy(allowSearch = it) }
                    CfgSwitch("Редирект при заполнении хаба", draft.redirectOnFull) { draft = draft.copy(redirectOnFull = it) }
                    if (draft.redirectOnFull) {
                        CfgText("Адрес редиректа", draft.redirectAddress) { draft = draft.copy(redirectAddress = it) }
                    }
                }
            }

            // 4. Security & Anti-flood
            item {
                SettingsGroupCard(title = "Защита и антифлуд", icon = Icons.Rounded.Security, accent = SignalCyan) {
                    CfgSwitch("Включить антифлуд чата", draft.antiFloodEnabled) { draft = draft.copy(antiFloodEnabled = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Макс. сообщений", draft.maxChatMsgsPerWindow.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxChatMsgsPerWindow = (it.toIntOrNull() ?: 5).coerceIn(1, 50))
                        }
                        CfgNumber("За окно (сек)", draft.chatWindowSec.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(chatWindowSec = (it.toIntOrNull() ?: 5).coerceIn(1, 60))
                        }
                    }
                    CfgSwitch("Блокировать дубликаты сообщений", draft.blockDuplicateMessages) { draft = draft.copy(blockDuplicateMessages = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CfgNumber("Соединений с IP", draft.maxConnsPerIp.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(maxConnsPerIp = (it.toIntOrNull() ?: 5).coerceIn(1, 50))
                        }
                        CfgNumber("TempBan (мин)", draft.defaultTempBanMinutes.toString(), Modifier.weight(1f)) {
                            draft = draft.copy(defaultTempBanMinutes = (it.toIntOrNull() ?: 15).coerceIn(1, 43200))
                        }
                    }
                    CfgSwitch("Показывать причину бана", draft.showBansReasonToUser) { draft = draft.copy(showBansReasonToUser = it) }
                    CfgSwitch("Запретить общий чат гостям", draft.disableMainChatForUnreg) { draft = draft.copy(disableMainChatForUnreg = it) }
                    CfgSwitch("Запретить ЛС гостям", draft.disablePrivateMessagesForUnreg) { draft = draft.copy(disablePrivateMessagesForUnreg = it) }
                }
            }

            // 5. Bot & OpChat
            item {
                SettingsGroupCard(title = "Бот и OpChat", icon = Icons.Rounded.SmartToy, accent = TerminalEmerald) {
                    CfgSwitch("Включить бота хаба", draft.botEnabled) { draft = draft.copy(botEnabled = it) }
                    CfgText("Ник бота", draft.botNick) { draft = draft.copy(botNick = it) }
                    CfgText("Описание бота", draft.botDescription) { draft = draft.copy(botDescription = it) }
                    CfgText("E-mail бота", draft.botEmail) { draft = draft.copy(botEmail = it) }
                    CfgSwitch("Включить OpChat", draft.opChatEnabled) { draft = draft.copy(opChatEnabled = it) }
                    CfgText("Ник OpChat", draft.opChatNick) { draft = draft.copy(opChatNick = it) }
                    CfgText("Описание OpChat", draft.opChatDescription) { draft = draft.copy(opChatDescription = it) }
                }
            }

            // 6. MOTD & Lua
            item {
                SettingsGroupCard(title = "Приветствие, MOTD и Lua", icon = Icons.Rounded.Code, accent = VioletLua) {
                    CfgSwitch("Отправлять MOTD при входе", draft.sendMotd) { draft = draft.copy(sendMotd = it) }
                    CfgText("Текст MOTD", draft.motdText, singleLine = false) { draft = draft.copy(motdText = it) }
                    CfgText("Правила (!rules)", draft.rulesText, singleLine = false) { draft = draft.copy(rulesText = it) }
                    CfgSwitch("Включить Lua-скриптинг", draft.luaScriptingEnabled) { draft = draft.copy(luaScriptingEnabled = it) }
                    CfgText("Префиксы команд", draft.commandPrefixes) { draft = draft.copy(commandPrefixes = it) }
                }
            }

            // 7. Theme & Backup
            item {
                SettingsGroupCard(title = "Оформление и резервная копия", icon = Icons.Rounded.Palette, accent = AmberGold) {
                    Text("Тема интерфейса", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportJsonLauncher.launch("ptokax_config.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Экспорт JSON", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Импорт JSON", maxLines = 1)
                        }
                    }
                    TextButton(
                        onClick = { showResetConfirm = true }
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Сбросить настройки по умолчанию")
                    }
                    Text(
                        text = "PtokaX для Android v1.0.1 • Автор: DCBEELINEKZ\nMIT License • Протокол NMDC • Движок Lua 5.2 (LuaJ)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Сбросить настройки?") },
            text = { Text("Все параметры сервера вернутся к значениям по умолчанию. Скрипты, баны и зарегистрированные пользователи останутся на месте.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        val defaults = HubConfigEntity()
                        draft = defaults
                        onSaveConfig(defaults)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Сбросить") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit
) {
    NocCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun CfgText(
    label: String,
    value: String,
    singleLine: Boolean = true,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 5,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CfgNumber(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun CfgSwitch(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
