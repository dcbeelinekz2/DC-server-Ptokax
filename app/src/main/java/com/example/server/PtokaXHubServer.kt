package com.example.server

import com.example.data.HubConfigEntity
import com.example.data.HubRepository
import com.example.data.LogLevel
import com.example.data.PasswordHasher
import com.example.data.ProfileEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.Charset
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

private val NMDC_CHARSET: Charset = Charsets.UTF_8

private class ClientConnection(
    val socket: Socket,
    val ip: String,
    val out: BufferedOutputStream
) {
    @Volatile var nick: String = ""
    @Volatile var validated: Boolean = false
    @Volatile var authenticated: Boolean = false
    @Volatile var awaitingPass: Boolean = false
    @Volatile var pendingRegNick: String = ""
    @Volatile var pendingProfile: ProfileEntity? = null
    @Volatile var pendingRegHash: String = ""
    @Volatile var pendingRegSalt: String = ""
    @Volatile var keyChecked: Boolean = false
    @Volatile var supports: Set<String> = emptySet()
    @Volatile var lastChatMessage: String = ""
    @Volatile var closed: Boolean = false
    val chatTimestamps = ArrayDeque<Long>()
    val writeLock = Any()

    fun sendRaw(command: String): Long {
        if (closed || socket.isClosed) return 0L
        val normalized = if (command.endsWith("|")) command else "$command|"
        val bytes = normalized.toByteArray(NMDC_CHARSET)
        return try {
            synchronized(writeLock) {
                out.write(bytes)
                out.flush()
            }
            bytes.size.toLong()
        } catch (_: Exception) {
            closed = true
            0L
        }
    }

    fun close() {
        closed = true
        runCatching { socket.close() }
    }
}

class PtokaXHubServer(
    private val repository: HubRepository
) : HubLuaBridge {
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serverSockets = CopyOnWriteArrayList<ServerSocket>()
    private val acceptJobs = CopyOnWriteArrayList<Job>()
    private var tickerJob: Job? = null

    private val clients = ConcurrentHashMap<String, ClientConnection>() // lowercase nick -> conn
    private val users = ConcurrentHashMap<String, OnlineUser>() // lowercase nick -> OnlineUser
    private val pendingConns = CopyOnWriteArrayList<ClientConnection>()
    private val ipConnCounts = ConcurrentHashMap<String, Int>()

    private val bytesInCounter = AtomicLong(0L)
    private val bytesOutCounter = AtomicLong(0L)
    private val messagesCounter = AtomicLong(0L)
    @Volatile private var peakUsersCount: Int = 0
    @Volatile private var startedAtMillis: Long = 0L
    @Volatile private var currentConfig: HubConfigEntity = HubConfigEntity()

    private val luaEngine = LuaScriptEngine(repository, this, serverScope)

    private val _snapshot = MutableStateFlow(
        HubRuntimeSnapshot(localIps = NmdcProtocol.getLocalIpv4Addresses())
    )
    val snapshot: StateFlow<HubRuntimeSnapshot> = _snapshot.asStateFlow()

    val isRunning: Boolean
        get() = _snapshot.value.status == ServerStatus.RUNNING || _snapshot.value.status == ServerStatus.STARTING

    fun refreshConfig(config: HubConfigEntity) {
        val prev = currentConfig
        currentConfig = config
        if (_snapshot.value.status == ServerStatus.RUNNING) {
            if (prev.hubName != config.hubName) broadcastRaw("\$HubName ${config.hubName}")
            if (prev.hubTopic != config.hubTopic) broadcastRaw("\$HubTopic ${config.hubTopic}")
            if (prev.botEnabled != config.botEnabled || prev.botNick != config.botNick) {
                syncVirtualBots()
            }
        }
    }

    fun refreshNetworkIps() {
        val ips = NmdcProtocol.getLocalIpv4Addresses()
        _snapshot.update { it.copy(localIps = ips) }
    }

    fun start() {
        if (isRunning) return
        _snapshot.update { it.copy(status = ServerStatus.STARTING, errorMessage = null) }

        serverScope.launch {
            try {
                repository.ensureInitialized()
                currentConfig = repository.getConfig()
                val portsToBind = buildList {
                    add(currentConfig.primaryPort)
                    addAll(NmdcProtocol.parseExtraPorts(currentConfig.extraPorts, currentConfig.primaryPort))
                }

                val boundPorts = mutableListOf<Int>()
                for (port in portsToBind) {
                    try {
                        val ss = ServerSocket().apply {
                            reuseAddress = true
                            bind(InetSocketAddress("0.0.0.0", port))
                        }
                        serverSockets.add(ss)
                        boundPorts.add(port)
                        val job = serverScope.launch { acceptLoop(ss, port) }
                        acceptJobs.add(job)
                    } catch (e: Exception) {
                        log(LogLevel.ERROR, "NET", "Не удалось открыть порт $port: ${e.message}")
                    }
                }

                if (boundPorts.isEmpty()) {
                    val err = "Не удалось открыть ни один порт (${portsToBind.joinToString()}). На Android без root используйте порт ≥ 1024."
                    _snapshot.update { it.copy(status = ServerStatus.ERROR, errorMessage = err) }
                    log(LogLevel.ERROR, "HUB", err)
                    return@launch
                }

                startedAtMillis = System.currentTimeMillis()
                bytesInCounter.set(0L)
                bytesOutCounter.set(0L)
                messagesCounter.set(0L)
                peakUsersCount = 0

                syncVirtualBots()
                luaEngine.loadAllScripts()

                _snapshot.update {
                    it.copy(
                        status = ServerStatus.RUNNING,
                        errorMessage = null,
                        startedAtMillis = startedAtMillis,
                        activePorts = boundPorts,
                        localIps = NmdcProtocol.getLocalIpv4Addresses(),
                        activeScriptsCount = luaEngine.activeCount,
                        scriptErrorsCount = luaEngine.errorCount
                    )
                }
                startTicker()
                publishSnapshot()
                log(
                    LogLevel.INFO,
                    "HUB",
                    "Сервер \"${currentConfig.hubName}\" запущен на портах: ${boundPorts.joinToString(", ")}"
                )
            } catch (e: Exception) {
                val msg = "Ошибка запуска: ${e.message ?: e.javaClass.simpleName}"
                _snapshot.update { it.copy(status = ServerStatus.ERROR, errorMessage = msg) }
                log(LogLevel.ERROR, "HUB", msg)
            }
        }
    }

    fun stop() {
        if (_snapshot.value.status == ServerStatus.STOPPED) return
        _snapshot.update { it.copy(status = ServerStatus.STOPPING) }
        serverScope.launch {
            shutdownInternal()
            _snapshot.update {
                HubRuntimeSnapshot(
                    status = ServerStatus.STOPPED,
                    localIps = NmdcProtocol.getLocalIpv4Addresses()
                )
            }
            log(LogLevel.INFO, "HUB", "Сервер остановлен.")
        }
    }

    override fun restartHub() {
        serverScope.launch {
            log(LogLevel.INFO, "HUB", "Перезапуск сервера…")
            shutdownInternal()
            delay(350)
            start()
        }
    }

    private fun shutdownInternal() {
        tickerJob?.cancel()
        tickerJob = null
        luaEngine.stopAllScripts()
        acceptJobs.forEach { it.cancel() }
        acceptJobs.clear()
        serverSockets.forEach { runCatching { it.close() } }
        serverSockets.clear()

        val allConns = (clients.values + pendingConns).distinct()
        allConns.forEach {
            it.sendRaw("<${currentConfig.botNick}> Сервер останавливается…")
            it.close()
        }
        clients.clear()
        users.clear()
        pendingConns.clear()
        ipConnCounts.clear()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serverScope.launch {
            while (isActive && _snapshot.value.status == ServerStatus.RUNNING) {
                delay(1000)
                publishSnapshot()
            }
        }
    }

    private fun syncVirtualBots() {
        // Remove previous virtual bots
        val oldBots = users.values.filter { it.isBot }.map { it.nick.lowercase() }
        oldBots.forEach { users.remove(it) }

        val cfg = currentConfig
        if (cfg.botEnabled && cfg.botNick.isNotBlank()) {
            val bot = OnlineUser(
                nick = cfg.botNick,
                ip = "127.0.0.1",
                profileIndex = 0,
                profileName = "Bot",
                isOperator = true,
                isBot = true,
                description = cfg.botDescription,
                email = cfg.botEmail,
                myInfoRaw = NmdcProtocol.formatBotMyInfo(cfg.botNick, cfg.botDescription, cfg.botEmail)
            )
            users[bot.nick.lowercase()] = bot
        }
        if (cfg.opChatEnabled && cfg.opChatNick.isNotBlank() && !cfg.opChatNick.equals(cfg.botNick, true)) {
            val opChat = OnlineUser(
                nick = cfg.opChatNick,
                ip = "127.0.0.1",
                profileIndex = 0,
                profileName = "OpChat",
                isOperator = true,
                isBot = true,
                description = cfg.opChatDescription,
                email = "opchat@ptokax.local",
                myInfoRaw = NmdcProtocol.formatBotMyInfo(cfg.opChatNick, cfg.opChatDescription, "opchat@ptokax.local")
            )
            users[opChat.nick.lowercase()] = opChat
        }
        publishSnapshot()
    }

    private suspend fun acceptLoop(serverSocket: ServerSocket, port: Int) {
        while (serverScope.isActive && !serverSocket.isClosed) {
            try {
                val socket = serverSocket.accept()
                val ip = socket.inetAddress?.hostAddress ?: "unknown"
                val curIpCount = ipConnCounts.compute(ip) { _, count -> (count ?: 0) + 1 } ?: 1
                if (curIpCount > currentConfig.maxConnsPerIp && ip != "127.0.0.1") {
                    decrementIpConnCount(ip)
                    log(LogLevel.WARN, "NET", "Превышен лимит подключений с IP $ip ($curIpCount)")
                    runCatching { socket.close() }
                    continue
                }
                socket.soTimeout = (currentConfig.socketTimeoutSec.coerceIn(15, 600)) * 1000
                socket.tcpNoDelay = true

                val conn = ClientConnection(socket, ip, BufferedOutputStream(socket.getOutputStream()))
                pendingConns.add(conn)
                serverScope.launch { handleClient(conn, port) }
            } catch (_: Exception) {
                if (serverSocket.isClosed) break
            }
        }
    }

    private suspend fun handleClient(conn: ClientConnection, port: Int) {
        log(LogLevel.NET, "NET", "Новое подключение: ${conn.ip}:$port")
        try {
            // Check IP ban immediately
            val ipBan = repository.findActiveBan(conn.ip, "")
            if (ipBan != null) {
                val reason = if (currentConfig.showBansReasonToUser) " Причина: ${ipBan.reason}" else ""
                conn.sendRaw("<${currentConfig.botNick}> ${currentConfig.banRedirectMessage}$reason")
                log(LogLevel.WARN, "BAN", "Отклонён забаненный IP: ${conn.ip} (${ipBan.reason})")
                return
            }

            // Send NMDC Lock & HubName
            val lock = NmdcProtocol.DEFAULT_LOCK
            sendAndCount(conn, "\$Lock $lock Pk=${NmdcProtocol.DEFAULT_PK}")
            sendAndCount(conn, "\$HubName ${currentConfig.hubName}")

            val input = BufferedInputStream(conn.socket.getInputStream())
            val decoder = NmdcFrameDecoder()
            val rawChunk = ByteArray(4096)

            while (!conn.closed && !conn.socket.isClosed && serverScope.isActive) {
                val read = try {
                    input.read(rawChunk)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                if (read == -1) break
                bytesInCounter.addAndGet(read.toLong())
                val continueReading = decoder.consume(rawChunk, read) { frame ->
                    processCommand(conn, frame, lock)
                    !conn.closed
                }
                if (!continueReading) {
                    if (!conn.closed) {
                        log(LogLevel.WARN, "NET", "Переполнение буфера от ${conn.ip}")
                    }
                    break
                }
            }
        } catch (_: Exception) {
            // Client disconnected abruptly
        } finally {
            cleanupClient(conn)
        }
    }

    private suspend fun processCommand(conn: ClientConnection, line: String, expectedLock: String) {
        when {
            line.startsWith("\$Supports ") -> {
                conn.supports = line.removePrefix("\$Supports ").split(' ').filter { it.isNotBlank() }.toSet()
                sendAndCount(conn, "\$Supports NoGetINFO NoHello UserCommand UserIP2 TTHSearch")
            }

            line.startsWith("\$Key ") -> {
                val providedKey = line.removePrefix("\$Key ").trim()
                if (currentConfig.checkKey && !NmdcProtocol.isValidKey(expectedLock, providedKey)) {
                    log(LogLevel.WARN, "NET", "Неверный \$Key от ${conn.ip}")
                    conn.close()
                    return
                }
                conn.keyChecked = true
            }

            line.startsWith("\$ValidateNick ") -> {
                val nick = line.removePrefix("\$ValidateNick ").trim()
                handleValidateNick(conn, nick)
            }

            line.startsWith("\$MyPass ") -> {
                if (conn.awaitingPass) {
                    val pass = line.removePrefix("\$MyPass ")
                    handleMyPass(conn, pass)
                }
            }

            line.startsWith("\$Version ") -> {
                // Standard handshake metadata; ignored after recording
            }

            line.startsWith("\$GetNickList") -> {
                if (conn.authenticated) {
                    sendNickListAndOps(conn)
                }
            }

            line.startsWith("\$MyINFO ") -> {
                if (conn.authenticated) {
                    handleMyInfo(conn, line)
                }
            }

            line.startsWith("\$GetINFO ") -> {
                if (conn.authenticated) {
                    val targetNick = line.removePrefix("\$GetINFO ").substringBefore(' ').trim()
                    users[targetNick.lowercase()]?.myInfoRaw?.takeIf { it.isNotEmpty() }?.let {
                        sendAndCount(conn, it)
                    }
                }
            }

            line.startsWith("<") -> {
                if (conn.authenticated) handlePublicChat(conn, line)
            }

            line.startsWith("\$To: ") -> {
                if (conn.authenticated) handlePrivateMessage(conn, line)
            }

            line.startsWith("\$Search ") || line.startsWith("\$MultiSearch ") -> {
                if (conn.authenticated && currentConfig.allowSearch) {
                    val user = users[conn.nick.lowercase()] ?: return
                    if (!luaEngine.onSearchArrival(user, line)) {
                        broadcastRaw(line, excludeNick = conn.nick)
                    }
                }
            }

            line.startsWith("\$SR ") -> {
                if (conn.authenticated && currentConfig.allowSearch) {
                    val marker = line.lastIndexOf('\u0005')
                    if (marker > 0) {
                        val target = line.substring(marker + 1).trim()
                        val cleaned = line.substring(0, marker)
                        sendToNick(target, cleaned)
                    }
                }
            }

            line.startsWith("\$ConnectToMe ") -> {
                if (conn.authenticated) {
                    val user = users[conn.nick.lowercase()] ?: return
                    if (!luaEngine.onConnectToMeArrival(user, line)) {
                        val targetNick = line.removePrefix("\$ConnectToMe ").substringBefore(' ').trim()
                        sendToNick(targetNick, line)
                    }
                }
            }

            line.startsWith("\$RevConnectToMe ") -> {
                if (conn.authenticated) {
                    val parts = line.split(' ')
                    if (parts.size >= 3) {
                        sendToNick(parts[2], line)
                    }
                }
            }

            line.startsWith("\$Kick ") -> {
                if (conn.authenticated) {
                    val sender = users[conn.nick.lowercase()] ?: return
                    val senderProf = repository.getProfile(sender.profileIndex)
                    if (senderProf?.canKick == true) {
                        val target = line.removePrefix("\$Kick ").trim()
                        kickNick(target, sender.nick, "Кик оператором")
                    }
                }
            }

            line.startsWith("\$OpForceMove ") -> {
                if (conn.authenticated) {
                    val sender = users[conn.nick.lowercase()] ?: return
                    val senderProf = repository.getProfile(sender.profileIndex)
                    if (senderProf?.canRedirect == true) {
                        val who = Regex("\\\$Who:([^$]+)").find(line)?.groupValues?.get(1)?.trim().orEmpty()
                        val where = Regex("\\\$Where:([^$]+)").find(line)?.groupValues?.get(1)?.trim().orEmpty()
                        val msg = Regex("\\\$Msg:(.*)").find(line)?.groupValues?.get(1)?.trim().orEmpty()
                        if (who.isNotEmpty() && where.isNotEmpty()) {
                            redirectNick(who, where, msg)
                        }
                    }
                }
            }

            line.startsWith("\$Quit ") -> {
                conn.close()
            }
        }
    }

    private suspend fun handleValidateNick(conn: ClientConnection, nick: String) {
        val cfg = currentConfig
        if (cfg.checkKey && !conn.keyChecked) {
            sendAndCount(conn, "\$ValidateDenide")
            log(LogLevel.WARN, "NET", "Отсутствует \$Key от ${conn.ip}")
            conn.close()
            return
        }
        if (!NmdcProtocol.isValidNick(nick, cfg.minNickLength, cfg.maxNickLength)) {
            sendAndCount(conn, "\$ValidateDenide")
            sendAndCount(conn, "<${cfg.botNick}> Недопустимый ник (длина ${cfg.minNickLength}–${cfg.maxNickLength}, без пробелов и \$|<>).")
            conn.close()
            return
        }
        val key = nick.lowercase()
        if (users.containsKey(key)) {
            sendAndCount(conn, "\$ValidateDenide")
            sendAndCount(conn, "<${cfg.botNick}> ${cfg.nickTakenMessage}")
            conn.close()
            return
        }
        val ban = repository.findActiveBan(conn.ip, nick)
        if (ban != null) {
            val reason = if (cfg.showBansReasonToUser) " Причина: ${ban.reason}" else ""
            sendAndCount(conn, "<${cfg.botNick}> ${cfg.banRedirectMessage}$reason")
            conn.close()
            return
        }

        val reg = repository.findRegisteredUser(nick)
        if (reg != null) {
            val profile = repository.getProfile(reg.profileIndex)
            conn.pendingRegNick = reg.nick
            conn.pendingProfile = profile
            conn.pendingRegHash = reg.passwordHash
            conn.pendingRegSalt = reg.passwordSalt
            conn.awaitingPass = true
            sendAndCount(conn, "\$GetPass")
            return
        }

        if (cfg.registeredOnly) {
            sendAndCount(conn, "<${cfg.botNick}> ${cfg.regOnlyMessage}")
            conn.close()
            return
        }

        val onlineCount = users.values.count { !it.isBot }
        if (onlineCount >= cfg.maxUsers) {
            if (cfg.redirectOnFull && cfg.redirectAddress.isNotBlank()) {
                sendAndCount(conn, "\$ForceMove ${cfg.redirectAddress}")
            } else {
                sendAndCount(conn, "<${cfg.botNick}> ${cfg.fullHubMessage}")
            }
            conn.close()
            return
        }

        finalizeLogin(conn, nick, null)
    }

    private suspend fun handleMyPass(conn: ClientConnection, pass: String) {
        conn.awaitingPass = false
        val ok = PasswordHasher.verify(pass, conn.pendingRegSalt, conn.pendingRegHash)
        if (!ok) {
            sendAndCount(conn, "\$BadPass")
            sendAndCount(conn, "<${currentConfig.botNick}> ${currentConfig.wrongPassMessage}")
            log(LogLevel.WARN, "AUTH", "Неверный пароль для ${conn.pendingRegNick} (${conn.ip})")
            conn.close()
            return
        }
        val profile = conn.pendingProfile
        val onlineCount = users.values.count { !it.isBot }
        if (onlineCount >= currentConfig.maxUsers && profile?.bypassHubFull != true) {
            sendAndCount(conn, "<${currentConfig.botNick}> ${currentConfig.fullHubMessage}")
            conn.close()
            return
        }
        finalizeLogin(conn, conn.pendingRegNick, profile)
    }

    private fun finalizeLogin(conn: ClientConnection, nick: String, profile: ProfileEntity?) {
        conn.nick = nick
        conn.validated = true
        conn.authenticated = true
        pendingConns.remove(conn)
        clients[nick.lowercase()] = conn

        val user = OnlineUser(
            nick = nick,
            ip = conn.ip,
            profileIndex = profile?.index ?: -1,
            profileName = profile?.name ?: "Гость",
            isOperator = profile?.isOperator == true
        )
        users[nick.lowercase()] = user

        val realCount = users.values.count { !it.isBot }
        if (realCount > peakUsersCount) peakUsersCount = realCount

        sendAndCount(conn, "\$Hello $nick")
        if (currentConfig.hubTopic.isNotBlank()) {
            sendAndCount(conn, "\$HubTopic ${currentConfig.hubTopic}")
        }
        if (profile?.isOperator == true) {
            sendAndCount(conn, "\$LogedIn $nick")
        }
        sendNickListAndOps(conn)

        if (currentConfig.sendMotd && currentConfig.motdText.isNotBlank()) {
            val bot = currentConfig.botNick.ifBlank { "PtokaX" }
            sendAndCount(conn, "<$bot> \n${NmdcProtocol.escapeChat(currentConfig.motdText)}")
        }

        // Notify other users of new join
        if (user.isOperator) {
            broadcastOpList()
        } else {
            broadcastRaw("\$Hello $nick", excludeNick = nick)
        }

        // UserIP2 for operators
        if (profile?.canSeeUserIp == true) {
            val ips = users.values.filter { !it.isBot }.joinToString("$$") { "${it.nick} ${it.ip}" }
            if (ips.isNotEmpty()) sendAndCount(conn, "\$UserIP $ips$$")
        }

        luaEngine.onUserConnected(user)
        publishSnapshot()
        log(LogLevel.INFO, "JOIN", "$nick (${user.ip}) вошёл [${user.profileName}]")
    }

    private suspend fun handleMyInfo(conn: ClientConnection, raw: String) {
        val parsed = NmdcProtocol.parseMyInfo(raw) ?: return
        val existing = users[conn.nick.lowercase()] ?: return
        val prof = repository.getProfile(existing.profileIndex)
        val cfg = currentConfig

        if (prof?.bypassLimits != true) {
            val minShareBytes = cfg.minShareMb * 1024L * 1024L
            if (minShareBytes > 0 && parsed.shareBytes < minShareBytes) {
                sendAndCount(conn, "<${cfg.botNick}> Минимальная шара: ${cfg.minShareMb} МБ (у вас ${NmdcProtocol.formatShare(parsed.shareBytes)}).")
                conn.close()
                return
            }
            if (cfg.maxShareGb > 0 && parsed.shareBytes > cfg.maxShareGb * 1024L * 1024L * 1024L) {
                sendAndCount(conn, "<${cfg.botNick}> Превышен лимит максимальной шары (${cfg.maxShareGb} ГБ).")
                conn.close()
                return
            }
            if (cfg.minSlots > 0 && parsed.slots < cfg.minSlots) {
                sendAndCount(conn, "<${cfg.botNick}> Минимум слотов: ${cfg.minSlots}.")
                conn.close()
                return
            }
            if (cfg.maxSlots > 0 && parsed.slots > cfg.maxSlots) {
                sendAndCount(conn, "<${cfg.botNick}> Максимум слотов: ${cfg.maxSlots}.")
                conn.close()
                return
            }
            if (cfg.maxHubs > 0 && parsed.hubsCount > cfg.maxHubs) {
                sendAndCount(conn, "<${cfg.botNick}> Слишком много открытых хабов (лимит: ${cfg.maxHubs}).")
                conn.close()
                return
            }
            if (!cfg.allowPassiveMode && !parsed.isActive) {
                sendAndCount(conn, "<${cfg.botNick}> Пассивный режим запрещён на этом хабе.")
                conn.close()
                return
            }
            if (!cfg.allowActiveMode && parsed.isActive) {
                sendAndCount(conn, "<${cfg.botNick}> Активный режим запрещён на этом хабе.")
                conn.close()
                return
            }
        }

        val updated = existing.copy(
            description = parsed.description,
            tag = parsed.tag,
            connection = parsed.connection,
            email = parsed.email,
            shareBytes = parsed.shareBytes,
            slots = parsed.slots,
            isActive = parsed.isActive,
            myInfoRaw = raw
        )
        users[conn.nick.lowercase()] = updated
        broadcastRaw(raw)
        publishSnapshot()
    }

    private suspend fun handlePublicChat(conn: ClientConnection, line: String) {
        val user = users[conn.nick.lowercase()] ?: return
        val cfg = currentConfig
        val msgStart = line.indexOf("> ")
        if (msgStart < 0) return
        val message = line.substring(msgStart + 2)
        val prof = repository.getProfile(user.profileIndex)

        if (cfg.disableMainChatForUnreg && user.profileIndex < 0) {
            sendAndCount(conn, "<${cfg.botNick}> Общий чат доступен только зарегистрированным пользователям.")
            return
        }

        if (message.length > cfg.maxChatMessageLength && prof?.bypassLimits != true) {
            sendAndCount(conn, "<${cfg.botNick}> Сообщение слишком длинное (макс. ${cfg.maxChatMessageLength} симв.).")
            return
        }

        // Anti-flood check
        if (cfg.antiFloodEnabled && prof?.bypassAntiFlood != true) {
            val now = System.currentTimeMillis()
            val windowMs = cfg.chatWindowSec * 1000L
            while (conn.chatTimestamps.peekFirst()?.let { now - it > windowMs } == true) {
                conn.chatTimestamps.removeFirst()
            }
            if (conn.chatTimestamps.size >= cfg.maxChatMsgsPerWindow) {
                sendAndCount(conn, "<${cfg.botNick}> Антифлуд: подождите пару секунд перед отправкой.")
                return
            }
            if (cfg.blockDuplicateMessages && message.equals(conn.lastChatMessage, ignoreCase = false) && message.length > 3) {
                sendAndCount(conn, "<${cfg.botNick}> Повторяющееся сообщение заблокировано.")
                return
            }
            conn.chatTimestamps.addLast(now)
            conn.lastChatMessage = message
        }

        // Built-in commands
        val prefixes = cfg.commandPrefixes.ifBlank { "!" }
        if (message.isNotEmpty() && prefixes.contains(message[0])) {
            val handled = handleHubCommand(message.substring(1).trim(), user, prof)
            if (handled) return
        }

        // Lua ChatArrival hook
        val normalizedLine = "<${user.nick}> $message"
        if (luaEngine.onChatArrival(user, normalizedLine)) {
            return
        }

        messagesCounter.incrementAndGet()
        broadcastRaw(normalizedLine)
        log(LogLevel.CHAT, "CHAT", "<${user.nick}> $message")
    }

    private suspend fun handlePrivateMessage(conn: ClientConnection, line: String) {
        val user = users[conn.nick.lowercase()] ?: return
        val cfg = currentConfig
        if (cfg.disablePrivateMessagesForUnreg && user.profileIndex < 0) {
            sendAndCount(conn, "<${cfg.botNick}> Личные сообщения доступны только зарегистрированным.")
            return
        }
        val toMatch = Regex("^\\\$To:\\s*(\\S+)\\s+From:\\s*(\\S+)\\s+\\\$<([^>]+)>\\s*(.*)$").find(line) ?: return
        val target = toMatch.groupValues[1]
        val body = toMatch.groupValues[4]

        if (luaEngine.onToArrival(user, line)) return

        // OpChat routing
        if (cfg.opChatEnabled && target.equals(cfg.opChatNick, ignoreCase = true)) {
            val prof = repository.getProfile(user.profileIndex)
            if (prof?.canSendOpChat == true || user.isOperator) {
                users.values.filter { !it.isBot && it.isOperator }.forEach { op ->
                    sendToNick(op.nick, "\$To: ${op.nick} From: ${cfg.opChatNick} \$<${user.nick}> $body")
                }
                log(LogLevel.CHAT, "OPCHAT", "<${user.nick}> $body")
            } else {
                sendPmToNick(user.nick, cfg.opChatNick, "Доступ к OpChat разрешён только операторам.")
            }
            return
        }

        sendToNick(target, "\$To: $target From: ${user.nick} \$<${user.nick}> $body")
        messagesCounter.incrementAndGet()
    }

    private suspend fun handleHubCommand(rawCmd: String, sender: OnlineUser?, prof: ProfileEntity?): Boolean {
        val parts = rawCmd.split(Regex("\\s+"), limit = 3)
        val cmd = parts.getOrNull(0)?.lowercase() ?: return false
        val arg1 = parts.getOrNull(1).orEmpty()
        val arg2 = parts.getOrNull(2).orEmpty()
        val isConsoleAdmin = sender == null
        val bot = currentConfig.botNick.ifBlank { "PtokaX" }

        fun reply(text: String) {
            if (sender != null) {
                sendToNick(sender.nick, "<$bot> $text")
            } else {
                log(LogLevel.CMD, "CMD", text)
            }
        }

        when (cmd) {
            "help" -> {
                val base = "Команды: !help, !rules, !motd, !users, !uptime, !stats, !time, !dice, !coin, !hubinfo, !topshare"
                val op = if (isConsoleAdmin || sender?.isOperator == true) {
                    "\nОператор: !kick <ник> [причина], !ban <ник|IP> [причина], !tempban <ник> <мин> [причина], !unban <ник|IP>, !reguser <ник> <пароль> [профиль], !delreg <ник>, !topic <текст>, !reload"
                } else ""
                reply(base + op)
                return true
            }
            "rules" -> {
                reply("Правила хаба:\n${currentConfig.rulesText}")
                return true
            }
            "motd" -> {
                reply(currentConfig.motdText)
                return true
            }
            "users" -> {
                val list = users.values.filter { !it.isBot }
                reply("Онлайн (${list.size}): ${list.joinToString(", ") { it.nick }.ifEmpty { "нет пользователей" }}")
                return true
            }
            "uptime" -> {
                reply("Аптайм сервера: ${NmdcProtocol.formatUptime(getUpTimeSeconds())}")
                return true
            }
            "stats" -> {
                val realCount = users.values.count { !it.isBot }
                reply("Хаб: ${currentConfig.hubName} | Онлайн: $realCount/${currentConfig.maxUsers} | Пик: $peakUsersCount | Шара: ${NmdcProtocol.formatShare(getTotalShareBytes())} | Скрипты Lua: ${luaEngine.activeCount} | Сообщений: ${messagesCounter.get()}")
                return true
            }
            "kick" -> {
                if (!isConsoleAdmin && prof?.canKick != true) { reply("Недостаточно прав."); return true }
                if (arg1.isEmpty()) { reply("Использование: !kick <ник> [причина]"); return true }
                kickNick(arg1, sender?.nick ?: "Admin", arg2.ifBlank { "Нарушение правил" })
                reply("Пользователь $arg1 отключён.")
                return true
            }
            "ban" -> {
                if (!isConsoleAdmin && prof?.canBan != true) { reply("Недостаточно прав."); return true }
                if (arg1.isEmpty()) { reply("Использование: !ban <ник|IP> [причина]"); return true }
                val targetUser = getUser(arg1)
                val ip = targetUser?.ip ?: if (arg1.count { it == '.' } == 3) arg1 else ""
                val nick = targetUser?.nick ?: if (ip.isEmpty()) arg1 else ""
                val reason = arg2.ifBlank { "Бан оператором" }
                repository.addBan(ip, nick, reason, sender?.nick ?: "Admin", null)
                if (targetUser != null) disconnectNick(targetUser.nick)
                reply("Выдан постоянный бан: $arg1 ($reason)")
                log(LogLevel.WARN, "BAN", "${sender?.nick ?: "Admin"} забанил $arg1: $reason")
                return true
            }
            "tempban" -> {
                if (!isConsoleAdmin && prof?.canTempBan != true) { reply("Недостаточно прав."); return true }
                val sub = rawCmd.split(Regex("\\s+"), limit = 4)
                val target = sub.getOrNull(1).orEmpty()
                val mins = sub.getOrNull(2)?.toLongOrNull() ?: currentConfig.defaultTempBanMinutes.toLong()
                val reason = sub.getOrNull(3).orEmpty().ifBlank { "Временный бан" }
                if (target.isEmpty()) { reply("Использование: !tempban <ник> <минут> [причина]"); return true }
                val targetUser = getUser(target)
                repository.addBan(targetUser?.ip ?: "", targetUser?.nick ?: target, reason, sender?.nick ?: "Admin", mins)
                if (targetUser != null) disconnectNick(targetUser.nick)
                reply("Временный бан $target на $mins мин. ($reason)")
                return true
            }
            "unban" -> {
                if (!isConsoleAdmin && prof?.canUnban != true) { reply("Недостаточно прав."); return true }
                if (arg1.isEmpty()) { reply("Использование: !unban <ник|IP>"); return true }
                val removed = repository.removeBanByTarget(arg1)
                reply(if (removed > 0) "Бан снят: $arg1" else "Бан не найден: $arg1")
                return true
            }
            "reguser" -> {
                if (!isConsoleAdmin && prof?.canManageRegs != true) { reply("Недостаточно прав."); return true }
                val sub = rawCmd.split(Regex("\\s+"), limit = 4)
                val nick = sub.getOrNull(1).orEmpty()
                val pass = sub.getOrNull(2).orEmpty()
                val profIdx = sub.getOrNull(3)?.toIntOrNull() ?: 3
                if (nick.isEmpty() || pass.isEmpty()) { reply("Использование: !reguser <ник> <пароль> [профиль 0-3]"); return true }
                repository.addOrUpdateReg(nick, pass, profIdx)
                reply("Пользователь $nick зарегистрирован (профиль $profIdx).")
                return true
            }
            "delreg" -> {
                if (!isConsoleAdmin && prof?.canManageRegs != true) { reply("Недостаточно прав."); return true }
                if (arg1.isEmpty()) { reply("Использование: !delreg <ник>"); return true }
                repository.deleteReg(arg1)
                reply("Регистрация удалена: $arg1")
                return true
            }
            "topic" -> {
                if (!isConsoleAdmin && prof?.canChangeTopic != true) { reply("Недостаточно прав."); return true }
                val newTopic = rawCmd.substringAfter(" ", "").trim()
                updateConfig { it.copy(hubTopic = newTopic) }
                broadcastRaw("\$HubTopic $newTopic")
                reply("Топик обновлён: $newTopic")
                return true
            }
            "reload" -> {
                if (!isConsoleAdmin && prof?.canManageScripts != true) { reply("Недостаточно прав."); return true }
                reloadScriptsAsync()
                reply("Перезагрузка Lua-скриптов запущена…")
                return true
            }
        }
        return false
    }

    /**
     * Sends a message or runs a `!command` directly from the Android Hub Console UI.
     */
    fun sendFromConsole(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        serverScope.launch {
            val prefixes = currentConfig.commandPrefixes.ifBlank { "!" }
            if (prefixes.contains(text[0])) {
                val handled = handleHubCommand(text.substring(1).trim(), null, null)
                if (handled) return@launch
            }
            if (_snapshot.value.status == ServerStatus.RUNNING) {
                val bot = currentConfig.botNick.ifBlank { "PtokaX-Bot" }
                broadcastRaw("<$bot> ${NmdcProtocol.escapeChat(text)}")
                messagesCounter.incrementAndGet()
                log(LogLevel.CHAT, "ADMIN", "<$bot> $text")
            } else {
                log(LogLevel.WARN, "CMD", "Сервер остановлен. Запустите хаб для отправки сообщений.")
            }
        }
    }

    private fun sendNickListAndOps(conn: ClientConnection) {
        val allUsers = users.values.toList()
        if (allUsers.isNotEmpty()) {
            val nickList = allUsers.joinToString("$$") { it.nick } + "$$"
            sendAndCount(conn, "\$NickList $nickList")
            allUsers.forEach { u ->
                if (u.myInfoRaw.isNotEmpty()) {
                    sendAndCount(conn, u.myInfoRaw)
                }
            }
        }
        val ops = allUsers.filter { it.isOperator }
        if (ops.isNotEmpty()) {
            val opList = ops.joinToString("$$") { it.nick } + "$$"
            sendAndCount(conn, "\$OpList $opList")
        }
    }

    private fun broadcastOpList() {
        val ops = users.values.filter { it.isOperator }
        val opList = ops.joinToString("$$") { it.nick } + "$$"
        broadcastRaw("\$OpList $opList")
    }

    private fun cleanupClient(conn: ClientConnection) {
        pendingConns.remove(conn)
        conn.close()
        val ip = conn.ip
        decrementIpConnCount(ip)

        if (conn.nick.isNotEmpty()) {
            val key = conn.nick.lowercase()
            if (clients[key] === conn) {
                clients.remove(key)
                val removed = users.remove(key)
                if (removed != null) {
                    luaEngine.onUserDisconnected(removed)
                    broadcastRaw("\$Quit ${removed.nick}")
                    publishSnapshot()
                    log(LogLevel.INFO, "QUIT", "${removed.nick} отключился")
                }
            }
        }
    }

    private fun decrementIpConnCount(ip: String) {
        ipConnCounts.compute(ip) { _, count -> if (count == null || count <= 1) null else count - 1 }
    }

    private fun sendAndCount(conn: ClientConnection, cmd: String) {
        bytesOutCounter.addAndGet(conn.sendRaw(cmd))
    }

    private fun broadcastRaw(cmd: String, excludeNick: String? = null) {
        clients.values.forEach { c ->
            if (excludeNick == null || !c.nick.equals(excludeNick, ignoreCase = true)) {
                bytesOutCounter.addAndGet(c.sendRaw(cmd))
            }
        }
    }

    private fun publishSnapshot() {
        val realUsers = users.values.filter { !it.isBot }.sortedWith(
            compareByDescending<OnlineUser> { it.isOperator }.thenBy { it.nick.lowercase() }
        )
        val totalShare = realUsers.sumOf { it.shareBytes }
        val uptime = getUpTimeSeconds()
        _snapshot.update {
            it.copy(
                onlineUsers = realUsers,
                totalShareBytes = totalShare,
                peakUsers = peakUsersCount,
                bytesIn = bytesInCounter.get(),
                bytesOut = bytesOutCounter.get(),
                messagesCount = messagesCounter.get(),
                activeScriptsCount = luaEngine.activeCount,
                scriptErrorsCount = luaEngine.errorCount,
                uptimeSeconds = uptime
            )
        }
    }

    // ---- HubLuaBridge implementation ----
    override fun getConfig(): HubConfigEntity = currentConfig

    override fun updateConfig(transform: (HubConfigEntity) -> HubConfigEntity) {
        val updated = transform(currentConfig)
        currentConfig = updated
        serverScope.launch(Dispatchers.IO) { repository.saveConfig(updated) }
    }

    override fun getOnlineUsers(): List<OnlineUser> = users.values.toList()
    override fun getUser(nick: String): OnlineUser? = users[nick.lowercase()]
    override fun getUpTimeSeconds(): Long =
        if (startedAtMillis > 0 && _snapshot.value.status == ServerStatus.RUNNING) {
            ((System.currentTimeMillis() - startedAtMillis) / 1000L).coerceAtLeast(0L)
        } else 0L

    override fun getTotalShareBytes(): Long = users.values.filter { !it.isBot }.sumOf { it.shareBytes }
    override fun getScriptsPath(): String = repository.scriptsDir.absolutePath

    override fun sendToAll(data: String) = broadcastRaw(data)
    override fun sendToNick(nick: String, data: String) {
        clients[nick.lowercase()]?.let { sendAndCount(it, data) }
    }
    override fun sendToOps(data: String) {
        users.values.filter { !it.isBot && it.isOperator }.forEach { op ->
            sendToNick(op.nick, data)
        }
    }
    override fun sendToProfile(profileIndex: Int, data: String) {
        users.values.filter { !it.isBot && it.profileIndex == profileIndex }.forEach { u ->
            sendToNick(u.nick, data)
        }
    }
    override fun sendPmToNick(nick: String, from: String, message: String) {
        sendToNick(nick, "\$To: $nick From: $from \$<$from> $message")
    }
    override fun sendPmToAll(from: String, message: String) {
        users.values.filter { !it.isBot }.forEach { u ->
            sendPmToNick(u.nick, from, message)
        }
    }
    override fun sendPmToOps(from: String, message: String) {
        users.values.filter { !it.isBot && it.isOperator }.forEach { op ->
            sendPmToNick(op.nick, from, message)
        }
    }
    override fun disconnectNick(nick: String) {
        clients[nick.lowercase()]?.close()
    }
    override fun redirectNick(nick: String, address: String, reason: String) {
        val conn = clients[nick.lowercase()] ?: return
        if (reason.isNotBlank()) sendAndCount(conn, "<${currentConfig.botNick}> $reason")
        sendAndCount(conn, "\$ForceMove $address")
        log(LogLevel.INFO, "REDIR", "$nick -> $address")
        conn.close()
    }
    override fun kickNick(nick: String, by: String, reason: String) {
        val conn = clients[nick.lowercase()] ?: return
        sendAndCount(conn, "<${currentConfig.botNick}> Вы отключены ($by): $reason")
        broadcastRaw("<${currentConfig.botNick}> $nick отключён ($by): $reason")
        log(LogLevel.WARN, "KICK", "$nick отключён ($by): $reason")
        conn.close()
    }
    override fun log(level: LogLevel, tag: String, message: String) {
        serverScope.launch(Dispatchers.IO) {
            repository.addLog(level, tag, message)
        }
    }
    override fun reloadScriptsAsync() {
        serverScope.launch(Dispatchers.IO) {
            if (_snapshot.value.status == ServerStatus.RUNNING) {
                luaEngine.loadAllScripts()
                publishSnapshot()
            }
        }
    }
    override fun stopSingleScript(fileName: String) {
        serverScope.launch(Dispatchers.IO) {
            repository.setScriptEnabled(fileName, false)
            luaEngine.unloadScript(fileName)
            publishSnapshot()
        }
    }
    override fun startSingleScript(fileName: String) {
        serverScope.launch(Dispatchers.IO) {
            repository.setScriptEnabled(fileName, true)
            if (_snapshot.value.status == ServerStatus.RUNNING) {
                luaEngine.reloadScript(fileName)
                publishSnapshot()
            }
        }
    }

    fun getScriptState(fileName: String): Boolean {
        return _snapshot.value.status == ServerStatus.RUNNING &&
            runBlocking(Dispatchers.IO) { repository.getScripts().firstOrNull { it.fileName == fileName }?.enabled == true }
    }
}
