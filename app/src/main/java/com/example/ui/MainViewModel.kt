package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PtokaXApp
import com.example.data.AppThemeMode
import com.example.data.BanEntity
import com.example.data.HubConfigEntity
import com.example.data.HubLogEntity
import com.example.data.LogLevel
import com.example.data.LuaScriptEntity
import com.example.data.ProfileEntity
import com.example.data.RegisteredUserEntity
import com.example.data.StarterScripts
import com.example.server.HubForegroundService
import com.example.server.HubRuntimeSnapshot
import com.example.server.LuaScriptEngine
import com.example.server.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScriptEditorState(
    val fileName: String,
    val displayName: String,
    val description: String,
    val content: String,
    val isNew: Boolean = false,
    val syntaxStatus: String? = null,
    val syntaxIsError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PtokaXApp
    private val repo = app.repository
    private val server = app.hubServer

    val snapshot: StateFlow<HubRuntimeSnapshot> = server.snapshot

    val config: StateFlow<HubConfigEntity> = repo.configFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, HubConfigEntity())

    val registeredUsers: StateFlow<List<RegisteredUserEntity>> = repo.registeredUsersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bans: StateFlow<List<BanEntity>> = repo.bansFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profiles: StateFlow<List<ProfileEntity>> = repo.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scripts: StateFlow<List<LuaScriptEntity>> = repo.scriptsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<HubLogEntity>> = repo.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val themeMode: StateFlow<AppThemeMode> = repo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppThemeMode.DARK)

    private val _editorState = MutableStateFlow<ScriptEditorState?>(null)
    val editorState: StateFlow<ScriptEditorState?> = _editorState.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureInitialized()
            val cfg = repo.getConfig()
            server.refreshConfig(cfg)
            server.refreshNetworkIps()
            if (cfg.autoStartOnLaunch && server.snapshot.value.status == ServerStatus.STOPPED) {
                HubForegroundService.startService(app)
            }
        }
        viewModelScope.launch {
            repo.configFlow.collect { cfg ->
                server.refreshConfig(cfg)
            }
        }
    }

    // ---- Server Controls ----
    fun startHub() {
        server.refreshNetworkIps()
        HubForegroundService.startService(app)
    }

    fun stopHub() {
        HubForegroundService.stopService(app)
    }

    fun restartHub() {
        HubForegroundService.restartService(app)
    }

    fun refreshIps() {
        server.refreshNetworkIps()
        emitMessage("Сетевые адреса обновлены")
    }

    fun copyToClipboard(label: String, text: String, successMsg: String = "Скопировано: $text") {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        emitMessage(successMsg)
    }

    // ---- Settings ----
    fun saveConfig(updated: HubConfigEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveConfig(updated)
            server.refreshConfig(updated)
            repo.addLog(LogLevel.INFO, "CFG", "Настройки хаба сохранены.")
            emitMessage("Настройки сохранены")
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repo.setThemeMode(mode) }
    }

    suspend fun exportConfigJson(): String = repo.exportConfigJson()

    fun importConfigJson(jsonText: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.importConfigJson(jsonText)
            if (ok) {
                server.refreshConfig(repo.getConfig())
                emitMessage("Конфигурация импортирована")
            } else {
                emitMessage("Ошибка: неверный формат JSON")
            }
        }
    }

    // ---- Users / Bans / Profiles ----
    fun kickUser(nick: String, reason: String) {
        server.kickNick(nick, "Admin", reason.ifBlank { "Отключён администратором" })
        emitMessage("Пользователь $nick отключён")
    }

    fun banUser(ip: String, nick: String, reason: String, durationMinutes: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.addBan(
                ip = ip,
                nick = nick,
                reason = reason.ifBlank { "Нарушение правил хаба" },
                bannedBy = "Admin",
                durationMinutes = durationMinutes
            )
            if (nick.isNotBlank()) server.disconnectNick(nick)
            val label = if (durationMinutes == null) "перманентный бан" else "бан на $durationMinutes мин."
            repo.addLog(LogLevel.WARN, "BAN", "Выдан $label: ${nick.ifBlank { ip }} ($reason)")
            emitMessage("Выдан $label")
        }
    }

    fun removeBan(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.removeBanById(id)
            emitMessage("Бан снят")
        }
    }

    fun clearAllBans() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearAllBans()
            repo.addLog(LogLevel.INFO, "BAN", "Список банов очищен.")
            emitMessage("Все баны удалены")
        }
    }

    fun redirectUser(nick: String, address: String, reason: String) {
        server.redirectNick(nick, address, reason)
        emitMessage("Перенаправлен: $nick → $address")
    }

    fun sendPm(nick: String, message: String) {
        val bot = config.value.botNick.ifBlank { "PtokaX-Bot" }
        server.sendPmToNick(nick, bot, message)
        emitMessage("ЛС отправлено для $nick")
    }

    fun saveRegisteredUser(nick: String, rawPassword: String, profileIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.addOrUpdateReg(nick, rawPassword, profileIndex)
            if (ok) {
                repo.addLog(LogLevel.INFO, "REG", "Сохранён аккаунт: $nick (профиль $profileIndex)")
                emitMessage("Пользователь $nick сохранён")
            } else {
                emitMessage("Укажите ник и пароль")
            }
        }
    }

    fun deleteRegisteredUser(nick: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteReg(nick)
            repo.addLog(LogLevel.INFO, "REG", "Удалён аккаунт: $nick")
            emitMessage("Аккаунт $nick удалён")
        }
    }

    fun saveProfile(profile: ProfileEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveProfile(profile)
            emitMessage("Профиль \"${profile.name}\" обновлён")
        }
    }

    // ---- Lua Scripts ----
    fun toggleScript(script: LuaScriptEntity, enabled: Boolean) {
        if (enabled) {
            server.startSingleScript(script.fileName)
            emitMessage("Включён: ${script.displayName}")
        } else {
            server.stopSingleScript(script.fileName)
            emitMessage("Отключён: ${script.displayName}")
        }
    }

    fun reloadAllScripts() {
        if (snapshot.value.status == ServerStatus.RUNNING) {
            server.reloadScriptsAsync()
            emitMessage("Перезагрузка Lua-скриптов…")
        } else {
            emitMessage("Запустите хаб для выполнения скриптов")
        }
    }

    fun moveScript(fileName: String, up: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.moveScript(fileName, up)
        }
    }

    fun deleteScript(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            server.stopSingleScript(fileName)
            repo.deleteScript(fileName)
            repo.addLog(LogLevel.LUA, "LUA", "Удалён скрипт: $fileName")
            emitMessage("Скрипт удалён")
        }
    }

    fun openScriptEditor(script: LuaScriptEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val content = repo.readScriptContent(script.fileName)
            _editorState.value = ScriptEditorState(
                fileName = script.fileName,
                displayName = script.displayName,
                description = script.description,
                content = content,
                isNew = false
            )
        }
    }

    fun openNewScriptEditor(fileNameRaw: String, displayName: String, description: String) {
        val fileName = repo.sanitizeFileName(fileNameRaw.ifBlank { "custom_script" })
        _editorState.value = ScriptEditorState(
            fileName = fileName,
            displayName = displayName.ifBlank { fileName.removeSuffix(".lua") },
            description = description.ifBlank { "Пользовательский Lua-скрипт" },
            content = StarterScripts.newScriptTemplate,
            isNew = true
        )
    }

    fun updateEditorContent(newContent: String) {
        _editorState.value = _editorState.value?.copy(
            content = newContent,
            syntaxStatus = null,
            syntaxIsError = false
        )
    }

    fun updateEditorMeta(displayName: String, description: String) {
        _editorState.value = _editorState.value?.copy(
            displayName = displayName,
            description = description
        )
    }

    fun checkEditorSyntax() {
        val st = _editorState.value ?: return
        val res = LuaScriptEngine.validateSyntax(st.content, st.fileName)
        _editorState.value = res.fold(
            onSuccess = {
                st.copy(syntaxStatus = "Синтаксис Lua корректен ✓", syntaxIsError = false)
            },
            onFailure = { err ->
                st.copy(syntaxStatus = err.message ?: "Ошибка синтаксиса", syntaxIsError = true)
            }
        )
    }

    fun saveEditorScript(reloadAfter: Boolean = true) {
        val st = _editorState.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val saved = repo.saveScript(
                fileName = st.fileName,
                content = st.content,
                displayName = st.displayName,
                description = st.description
            )
            _editorState.value = st.copy(
                fileName = saved.fileName,
                isNew = false,
                syntaxStatus = "Сохранено (${saved.fileName})",
                syntaxIsError = false
            )
            if (reloadAfter && saved.enabled && snapshot.value.status == ServerStatus.RUNNING) {
                server.startSingleScript(saved.fileName)
            }
            emitMessage("Скрипт ${saved.fileName} сохранён")
        }
    }

    fun closeScriptEditor() {
        _editorState.value = null
    }

    fun importLuaScript(fileName: String, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = repo.saveScript(
                fileName = fileName,
                content = content,
                displayName = fileName.removeSuffix(".lua"),
                description = "Импортированный Lua-скрипт",
                enabled = true
            )
            if (snapshot.value.status == ServerStatus.RUNNING) {
                server.startSingleScript(saved.fileName)
            }
            repo.addLog(LogLevel.LUA, "LUA", "Импортирован скрипт: ${saved.fileName}")
            emitMessage("Импортирован: ${saved.fileName}")
        }
    }

    suspend fun readScriptForExport(fileName: String): String = repo.readScriptContent(fileName)

    // ---- Console ----
    fun sendConsoleInput(text: String) {
        server.sendFromConsole(text)
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearLogs()
            emitMessage("Журнал очищен")
        }
    }

    fun buildLogsExportText(): String {
        return logs.value.asReversed().joinToString("\n") {
            val t = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date(it.timestampMillis))
            "[$t] [${it.level}] [${it.tag}] ${it.message}"
        }
    }

    fun emitMessage(msg: String) {
        _toastMessage.tryEmit(msg)
    }
}
