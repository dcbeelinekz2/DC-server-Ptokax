package com.example.server

import com.example.data.HubConfigEntity
import com.example.data.HubRepository
import com.example.data.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.luaj.vm2.Globals
import org.luaj.vm2.LoadState
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaFunction
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.Bit32Lib
import org.luaj.vm2.lib.CoroutineLib
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.PackageLib
import org.luaj.vm2.lib.StringLib
import org.luaj.vm2.lib.TableLib
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.VarArgFunction
import org.luaj.vm2.lib.ZeroArgFunction
import org.luaj.vm2.lib.jse.JseBaseLib
import org.luaj.vm2.lib.jse.JseMathLib
import org.luaj.vm2.lib.jse.JseOsLib
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

interface HubLuaBridge {
    fun getConfig(): HubConfigEntity
    fun updateConfig(transform: (HubConfigEntity) -> HubConfigEntity)
    fun getOnlineUsers(): List<OnlineUser>
    fun getUser(nick: String): OnlineUser?
    fun getUpTimeSeconds(): Long
    fun getTotalShareBytes(): Long
    fun getScriptsPath(): String
    fun sendToAll(data: String)
    fun sendToNick(nick: String, data: String)
    fun sendToOps(data: String)
    fun sendToProfile(profileIndex: Int, data: String)
    fun sendPmToNick(nick: String, from: String, message: String)
    fun sendPmToAll(from: String, message: String)
    fun sendPmToOps(from: String, message: String)
    fun disconnectNick(nick: String)
    fun redirectNick(nick: String, address: String, reason: String)
    fun kickNick(nick: String, by: String, reason: String)
    fun restartHub()
    fun log(level: LogLevel, tag: String, message: String)
    fun reloadScriptsAsync()
    fun stopSingleScript(fileName: String)
    fun startSingleScript(fileName: String)
}

private data class LoadedScript(
    val fileName: String,
    val displayName: String,
    val globals: Globals,
    val timerJobs: CopyOnWriteArrayList<Job> = CopyOnWriteArrayList()
)

class LuaScriptEngine(
    private val repository: HubRepository,
    private val bridge: HubLuaBridge,
    private val scope: CoroutineScope
) {
    private val loadedScripts = CopyOnWriteArrayList<LoadedScript>()
    private val timerIdCounter = AtomicInteger(1)
    private val timerRegistry = HashMap<Int, Pair<LoadedScript, Job>>()
    private val lock = Any()

    val activeCount: Int get() = loadedScripts.size

    @Volatile
    var errorCount: Int = 0
        private set

    fun loadAllScripts() {
        stopAllScripts()
        val cfg = bridge.getConfig()
        if (!cfg.luaScriptingEnabled) {
            bridge.log(LogLevel.LUA, "LUA", "Lua-скриптинг отключён в настройках.")
            return
        }
        val scripts = runBlocking(Dispatchers.IO) { repository.getScripts() }
        var errors = 0
        scripts.filter { it.enabled }.forEach { entity ->
            val ok = loadScriptInternal(entity.fileName, entity.displayName)
            if (!ok) errors++
        }
        errorCount = errors
        bridge.log(
            LogLevel.LUA,
            "LUA",
            "Загружено скриптов: ${loadedScripts.size}${if (errors > 0) " (ошибок: $errors)" else ""}"
        )
    }

    fun stopAllScripts() {
        val snapshot = ArrayList(loadedScripts)
        loadedScripts.clear()
        synchronized(timerRegistry) {
            timerRegistry.values.forEach { it.second.cancel() }
            timerRegistry.clear()
        }
        snapshot.forEach { script ->
            script.timerJobs.forEach { it.cancel() }
            invokeHookSafe(script, "OnExit")
        }
    }

    fun reloadScript(fileName: String): Boolean {
        unloadScript(fileName)
        val entity = runBlocking(Dispatchers.IO) { repository.getScripts().firstOrNull { it.fileName == fileName } }
            ?: return false
        return if (entity.enabled) loadScriptInternal(entity.fileName, entity.displayName) else true
    }

    fun unloadScript(fileName: String) {
        val existing = loadedScripts.firstOrNull { it.fileName == fileName } ?: return
        loadedScripts.remove(existing)
        existing.timerJobs.forEach { it.cancel() }
        synchronized(timerRegistry) {
            val toRemove = timerRegistry.filterValues { it.first === existing }.keys.toList()
            toRemove.forEach { timerRegistry.remove(it) }
        }
        invokeHookSafe(existing, "OnExit")
    }

    private fun loadScriptInternal(fileName: String, displayName: String): Boolean {
        val code = runBlocking(Dispatchers.IO) { repository.readScriptContent(fileName) }
        if (code.isBlank()) {
            reportScriptError(fileName, "Файл скрипта пуст")
            return false
        }
        return synchronized(lock) {
            try {
                val globals = createSandboxedGlobals(fileName)
                val script = LoadedScript(fileName, displayName, globals)
                installPtokaXApi(globals, script)

                val chunk = globals.load(code, fileName)
                chunk.call()
                loadedScripts.add(script)
                runBlocking(Dispatchers.IO) { repository.setScriptError(fileName, null) }
                invokeHookSafe(script, "OnStartup")
                bridge.log(LogLevel.LUA, "LUA", "Запущен скрипт: $fileName")
                true
            } catch (e: LuaError) {
                reportScriptError(fileName, e.message ?: "Ошибка выполнения Lua")
                false
            } catch (e: Exception) {
                reportScriptError(fileName, e.message ?: e.javaClass.simpleName)
                false
            }
        }
    }

    private fun reportScriptError(fileName: String, message: String) {
        errorCount++
        val clean = message.trim()
        bridge.log(LogLevel.ERROR, "LUA:$fileName", clean)
        scope.launch(Dispatchers.IO) {
            repository.setScriptError(fileName, clean)
        }
    }

    fun onUserConnected(user: OnlineUser) {
        val hook = when {
            user.isOperator -> "OpConnected"
            user.profileIndex >= 0 -> "RegConnected"
            else -> "UserConnected"
        }
        val luaUser = userToLuaTable(user)
        loadedScripts.toList().forEach { script ->
            val hasSpecific = !script.globals.get(hook).isnil()
            if (hasSpecific) {
                invokeHookSafe(script, hook, luaUser)
            } else if (hook != "UserConnected") {
                invokeHookSafe(script, "UserConnected", luaUser)
            }
        }
    }

    fun onUserDisconnected(user: OnlineUser) {
        val luaUser = userToLuaTable(user)
        loadedScripts.toList().forEach { script ->
            invokeHookSafe(script, "UserDisconnected", luaUser)
        }
    }

    /**
     * Returns true if any Lua script suppressed the message.
     */
    fun onChatArrival(user: OnlineUser, rawLine: String): Boolean {
        val luaUser = userToLuaTable(user)
        val data = LuaValue.valueOf(rawLine)
        for (script in loadedScripts.toList()) {
            val res = invokeHookSafe(script, "ChatArrival", luaUser, data)
            if (res.toboolean()) return true
        }
        return false
    }

    fun onToArrival(user: OnlineUser, rawLine: String): Boolean {
        val luaUser = userToLuaTable(user)
        val data = LuaValue.valueOf(rawLine)
        for (script in loadedScripts.toList()) {
            val res = invokeHookSafe(script, "ToArrival", luaUser, data)
            if (res.toboolean()) return true
        }
        return false
    }

    fun onSearchArrival(user: OnlineUser, rawLine: String): Boolean {
        val luaUser = userToLuaTable(user)
        val data = LuaValue.valueOf(rawLine)
        for (script in loadedScripts.toList()) {
            val res = invokeHookSafe(script, "SearchArrival", luaUser, data)
            if (res.toboolean()) return true
        }
        return false
    }

    fun onConnectToMeArrival(user: OnlineUser, rawLine: String): Boolean {
        val luaUser = userToLuaTable(user)
        val data = LuaValue.valueOf(rawLine)
        for (script in loadedScripts.toList()) {
            val res = invokeHookSafe(script, "ConnectToMeArrival", luaUser, data)
            if (res.toboolean()) return true
        }
        return false
    }

    private fun invokeHookSafe(script: LoadedScript, name: String, vararg args: LuaValue): LuaValue {
        return synchronized(lock) {
            try {
                val fn = script.globals.get(name)
                if (fn is LuaFunction) {
                    val result = when (args.size) {
                        0 -> fn.call()
                        1 -> fn.call(args[0])
                        2 -> fn.call(args[0], args[1])
                        else -> fn.invoke(LuaValue.varargsOf(args)).arg1()
                    }
                    result
                } else {
                    LuaValue.FALSE
                }
            } catch (e: LuaError) {
                reportScriptError(script.fileName, "[$name] ${e.message}")
                LuaValue.FALSE
            } catch (e: Exception) {
                reportScriptError(script.fileName, "[$name] ${e.message ?: e.javaClass.simpleName}")
                LuaValue.FALSE
            }
        }
    }

    private fun createSandboxedGlobals(scriptFileName: String): Globals {
        val globals = Globals()
        globals.load(JseBaseLib())
        globals.load(PackageLib())
        globals.load(Bit32Lib())
        globals.load(TableLib())
        globals.load(StringLib())
        globals.load(CoroutineLib())
        globals.load(JseMathLib())
        globals.load(JseOsLib())
        LoadState.install(globals)
        LuaC.install(globals)

        // Sandbox dangerous OS/global functions
        val osTable = globals.get("os")
        if (osTable.istable()) {
            osTable.set("execute", LuaValue.NIL)
            osTable.set("exit", LuaValue.NIL)
            osTable.set("remove", LuaValue.NIL)
            osTable.set("rename", LuaValue.NIL)
            osTable.set("tmpname", LuaValue.NIL)
        }
        globals.set("dofile", LuaValue.NIL)
        globals.set("loadfile", LuaValue.NIL)

        // Capture print() directly to Hub Console
        globals.STDOUT = PrintStream(ByteArrayOutputStream())
        globals.set("print", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val parts = (1..args.narg()).map { args.arg(it).tojstring() }
                bridge.log(LogLevel.LUA, "LUA:$scriptFileName", parts.joinToString("\t"))
                return LuaValue.NONE
            }
        })
        return globals
    }

    private fun installPtokaXApi(globals: Globals, script: LoadedScript) {
        // ---- Core ----
        val core = LuaTable()
        core.set("SendToAll", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                bridge.sendToAll(arg.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendToNick", object : TwoArgFunction() {
            override fun call(nick: LuaValue, data: LuaValue): LuaValue {
                bridge.sendToNick(nick.tojstring(), data.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendToUser", object : TwoArgFunction() {
            override fun call(user: LuaValue, data: LuaValue): LuaValue {
                val nick = extractNick(user)
                if (nick.isNotEmpty()) bridge.sendToNick(nick, data.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendToOps", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                bridge.sendToOps(arg.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendToProfile", object : TwoArgFunction() {
            override fun call(prof: LuaValue, data: LuaValue): LuaValue {
                bridge.sendToProfile(prof.toint(), data.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendPmToAll", object : TwoArgFunction() {
            override fun call(from: LuaValue, msg: LuaValue): LuaValue {
                bridge.sendPmToAll(from.tojstring(), msg.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("SendPmToNick", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                if (args.narg() >= 3) {
                    bridge.sendPmToNick(args.arg(1).tojstring(), args.arg(2).tojstring(), args.arg(3).tojstring())
                }
                return LuaValue.NONE
            }
        })
        core.set("SendPmToUser", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                if (args.narg() >= 3) {
                    val nick = extractNick(args.arg(1))
                    if (nick.isNotEmpty()) {
                        bridge.sendPmToNick(nick, args.arg(2).tojstring(), args.arg(3).tojstring())
                    }
                }
                return LuaValue.NONE
            }
        })
        core.set("SendPmToOps", object : TwoArgFunction() {
            override fun call(from: LuaValue, msg: LuaValue): LuaValue {
                bridge.sendPmToOps(from.tojstring(), msg.tojstring())
                return LuaValue.NIL
            }
        })
        core.set("Disconnect", object : OneArgFunction() {
            override fun call(user: LuaValue): LuaValue {
                val nick = extractNick(user)
                if (nick.isNotEmpty()) bridge.disconnectNick(nick)
                return LuaValue.NIL
            }
        })
        core.set("GetOnlineUsers", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val tbl = LuaTable()
                bridge.getOnlineUsers().filter { !it.isBot }.forEachIndexed { idx, user ->
                    tbl.set(idx + 1, userToLuaTable(user))
                }
                return tbl
            }
        })
        core.set("GetOnlineOps", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val tbl = LuaTable()
                bridge.getOnlineUsers().filter { !it.isBot && it.isOperator }.forEachIndexed { idx, user ->
                    tbl.set(idx + 1, userToLuaTable(user))
                }
                return tbl
            }
        })
        core.set("GetUser", object : OneArgFunction() {
            override fun call(nick: LuaValue): LuaValue {
                val user = bridge.getUser(nick.tojstring()) ?: return LuaValue.NIL
                return userToLuaTable(user)
            }
        })
        core.set("GetUsersCount", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(bridge.getOnlineUsers().count { !it.isBot })
        })
        core.set("GetUpTime", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(bridge.getUpTimeSeconds().toDouble())
        })
        core.set("GetCurrentSharedSize", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(bridge.getTotalShareBytes().toDouble())
        })
        core.set("GetPtokaXPath", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.valueOf(bridge.getScriptsPath())
        })
        core.set("Version", LuaValue.valueOf("PtokaX Android 1.0.1 by DCBEELINEKZ"))
        core.set("Restart", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                bridge.restartHub()
                return LuaValue.NIL
            }
        })
        globals.set("Core", core)

        // ---- SetMan (classic PtokaX IDs) ----
        val setMan = LuaTable()
        setMan.set("GetString", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue {
                val c = bridge.getConfig()
                val v = when (id.toint()) {
                    0 -> c.hubName
                    1 -> c.hubDescription
                    2 -> c.hubAddress
                    3 -> c.primaryPort.toString()
                    4 -> c.ownerEmail
                    10 -> c.hubTopic
                    11 -> c.redirectAddress
                    15 -> c.motdText
                    16 -> c.fullHubMessage
                    21 -> c.botNick
                    22 -> c.botDescription
                    23 -> c.botEmail
                    24 -> c.opChatNick
                    25 -> c.opChatDescription
                    29 -> c.commandPrefixes
                    else -> null
                }
                return if (v != null) LuaValue.valueOf(v) else LuaValue.NIL
            }
        })
        setMan.set("SetString", object : TwoArgFunction() {
            override fun call(id: LuaValue, value: LuaValue): LuaValue {
                val s = value.tojstring()
                bridge.updateConfig { c ->
                    when (id.toint()) {
                        0 -> c.copy(hubName = s)
                        1 -> c.copy(hubDescription = s)
                        2 -> c.copy(hubAddress = s)
                        10 -> c.copy(hubTopic = s)
                        11 -> c.copy(redirectAddress = s)
                        15 -> c.copy(motdText = s)
                        21 -> c.copy(botNick = s)
                        22 -> c.copy(botDescription = s)
                        23 -> c.copy(botEmail = s)
                        24 -> c.copy(opChatNick = s)
                        25 -> c.copy(opChatDescription = s)
                        else -> c
                    }
                }
                return LuaValue.TRUE
            }
        })
        setMan.set("GetNumber", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue {
                val c = bridge.getConfig()
                val v = when (id.toint()) {
                    0 -> c.maxUsers
                    1 -> c.minShareMb.toInt()
                    12 -> c.minNickLength
                    13 -> c.maxNickLength
                    16 -> c.maxChatMessageLength
                    21 -> c.primaryPort
                    28 -> c.defaultTempBanMinutes
                    else -> 0
                }
                return LuaValue.valueOf(v)
            }
        })
        setMan.set("SetNumber", object : TwoArgFunction() {
            override fun call(id: LuaValue, value: LuaValue): LuaValue {
                val n = value.toint()
                bridge.updateConfig { c ->
                    when (id.toint()) {
                        0 -> c.copy(maxUsers = n.coerceIn(1, 10000))
                        1 -> c.copy(minShareMb = n.toLong().coerceAtLeast(0))
                        12 -> c.copy(minNickLength = n.coerceIn(1, 32))
                        13 -> c.copy(maxNickLength = n.coerceIn(4, 64))
                        16 -> c.copy(maxChatMessageLength = n.coerceIn(32, 4096))
                        else -> c
                    }
                }
                return LuaValue.TRUE
            }
        })
        setMan.set("GetBool", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue {
                val c = bridge.getConfig()
                val b = when (id.toint()) {
                    0 -> c.antiFloodEnabled
                    1 -> c.registeredOnly
                    2 -> c.redirectOnFull
                    3 -> c.botEnabled
                    4 -> c.opChatEnabled
                    5 -> c.sendMotd
                    6 -> c.allowPassiveMode
                    7 -> c.allowSearch
                    else -> false
                }
                return LuaValue.valueOf(b)
            }
        })
        setMan.set("SetBool", object : TwoArgFunction() {
            override fun call(id: LuaValue, value: LuaValue): LuaValue {
                val b = value.toboolean()
                bridge.updateConfig { c ->
                    when (id.toint()) {
                        0 -> c.copy(antiFloodEnabled = b)
                        1 -> c.copy(registeredOnly = b)
                        2 -> c.copy(redirectOnFull = b)
                        3 -> c.copy(botEnabled = b)
                        4 -> c.copy(opChatEnabled = b)
                        5 -> c.copy(sendMotd = b)
                        6 -> c.copy(allowPassiveMode = b)
                        7 -> c.copy(allowSearch = b)
                        else -> c
                    }
                }
                return LuaValue.TRUE
            }
        })
        setMan.set("Save", object : ZeroArgFunction() {
            override fun call(): LuaValue = LuaValue.TRUE
        })
        globals.set("SetMan", setMan)

        // ---- RegMan ----
        val regMan = LuaTable()
        regMan.set("GetRegs", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val regs = runBlocking(Dispatchers.IO) { repository.getRegisteredUsers() }
                val tbl = LuaTable()
                regs.forEachIndexed { idx, r ->
                    tbl.set(idx + 1, LuaTable().apply {
                        set("sNick", r.nick)
                        set("iProfile", r.profileIndex)
                    })
                }
                return tbl
            }
        })
        regMan.set("GetReg", object : OneArgFunction() {
            override fun call(nick: LuaValue): LuaValue {
                val reg = runBlocking(Dispatchers.IO) { repository.findRegisteredUser(nick.tojstring()) }
                    ?: return LuaValue.NIL
                return LuaTable().apply {
                    set("sNick", reg.nick)
                    set("iProfile", reg.profileIndex)
                }
            }
        })
        regMan.set("AddReg", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val nick = args.arg(1).tojstring()
                val pass = args.arg(2).tojstring()
                val prof = if (args.narg() >= 3) args.arg(3).toint() else 3
                val ok = runBlocking(Dispatchers.IO) { repository.addOrUpdateReg(nick, pass, prof) }
                return LuaValue.valueOf(ok)
            }
        })
        regMan.set("DelReg", object : OneArgFunction() {
            override fun call(nick: LuaValue): LuaValue {
                runBlocking(Dispatchers.IO) { repository.deleteReg(nick.tojstring()) }
                return LuaValue.TRUE
            }
        })
        globals.set("RegMan", regMan)

        // ---- BanMan ----
        val banMan = LuaTable()
        banMan.set("Ban", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val target = extractNick(args.arg(1))
                val reason = if (args.narg() >= 2) args.arg(2).tojstring() else "Забанен скриптом"
                val by = if (args.narg() >= 3) args.arg(3).tojstring() else "Lua"
                val user = bridge.getUser(target)
                val ip = user?.ip ?: ""
                runBlocking(Dispatchers.IO) {
                    repository.addBan(ip, target, reason, by, null)
                }
                if (user != null) bridge.disconnectNick(user.nick)
                return LuaValue.TRUE
            }
        })
        banMan.set("BanIP", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val ip = args.arg(1).tojstring()
                val reason = if (args.narg() >= 2) args.arg(2).tojstring() else "Забанен скриптом"
                val by = if (args.narg() >= 3) args.arg(3).tojstring() else "Lua"
                runBlocking(Dispatchers.IO) { repository.addBan(ip, "", reason, by, null) }
                return LuaValue.TRUE
            }
        })
        banMan.set("BanNick", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val nick = args.arg(1).tojstring()
                val reason = if (args.narg() >= 2) args.arg(2).tojstring() else "Забанен скриптом"
                val by = if (args.narg() >= 3) args.arg(3).tojstring() else "Lua"
                runBlocking(Dispatchers.IO) { repository.addBan("", nick, reason, by, null) }
                bridge.disconnectNick(nick)
                return LuaValue.TRUE
            }
        })
        banMan.set("TempBan", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val target = extractNick(args.arg(1))
                val minutes = if (args.narg() >= 2) args.arg(2).tolong().coerceAtLeast(1L) else 15L
                val reason = if (args.narg() >= 3) args.arg(3).tojstring() else "Временный бан"
                val by = if (args.narg() >= 4) args.arg(4).tojstring() else "Lua"
                val user = bridge.getUser(target)
                runBlocking(Dispatchers.IO) {
                    repository.addBan(user?.ip ?: "", target, reason, by, minutes)
                }
                if (user != null) bridge.disconnectNick(user.nick)
                return LuaValue.TRUE
            }
        })
        banMan.set("Unban", object : OneArgFunction() {
            override fun call(target: LuaValue): LuaValue {
                val removed = runBlocking(Dispatchers.IO) { repository.removeBanByTarget(target.tojstring()) }
                return LuaValue.valueOf(removed > 0)
            }
        })
        banMan.set("GetBans", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val bans = runBlocking(Dispatchers.IO) { repository.getBans() }
                val tbl = LuaTable()
                bans.forEachIndexed { idx, b ->
                    tbl.set(idx + 1, LuaTable().apply {
                        set("sIP", b.ip)
                        set("sNick", b.nick)
                        set("sReason", b.reason)
                        set("sBy", b.bannedBy)
                        set("bTemp", LuaValue.valueOf(!b.isPermanent))
                    })
                }
                return tbl
            }
        })
        globals.set("BanMan", banMan)

        // ---- ProfMan ----
        val profMan = LuaTable()
        profMan.set("GetProfiles", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val profiles = runBlocking(Dispatchers.IO) { repository.getProfiles() }
                val tbl = LuaTable()
                profiles.forEachIndexed { idx, p ->
                    tbl.set(idx + 1, LuaTable().apply {
                        set("iProfile", p.index)
                        set("sProfileName", p.name)
                        set("bIsOp", LuaValue.valueOf(p.isOperator))
                    })
                }
                return tbl
            }
        })
        profMan.set("GetProfileName", object : OneArgFunction() {
            override fun call(idx: LuaValue): LuaValue {
                val prof = runBlocking(Dispatchers.IO) { repository.getProfile(idx.toint()) }
                    ?: return LuaValue.NIL
                return LuaValue.valueOf(prof.name)
            }
        })
        globals.set("ProfMan", profMan)

        // ---- TmrMan ----
        val tmrMan = LuaTable()
        tmrMan.set("AddTimer", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                val intervalMs = args.arg(1).tolong().coerceAtLeast(1000L)
                val callbackName = if (args.narg() >= 2) args.arg(2).tojstring() else "OnTimer"
                val id = timerIdCounter.getAndIncrement()
                val job = scope.launch(Dispatchers.Default) {
                    while (isActive) {
                        delay(intervalMs)
                        if (loadedScripts.contains(script)) {
                            invokeHookSafe(script, callbackName, LuaValue.valueOf(id))
                        } else break
                    }
                }
                script.timerJobs.add(job)
                synchronized(timerRegistry) { timerRegistry[id] = script to job }
                return LuaValue.valueOf(id)
            }
        })
        tmrMan.set("RemoveTimer", object : OneArgFunction() {
            override fun call(id: LuaValue): LuaValue {
                val timerId = id.toint()
                val entry = synchronized(timerRegistry) { timerRegistry.remove(timerId) }
                if (entry != null) {
                    entry.second.cancel()
                    entry.first.timerJobs.remove(entry.second)
                    return LuaValue.TRUE
                }
                return LuaValue.FALSE
            }
        })
        globals.set("TmrMan", tmrMan)

        // ---- ScriptMan ----
        val scriptMan = LuaTable()
        scriptMan.set("GetScripts", object : ZeroArgFunction() {
            override fun call(): LuaValue {
                val list = runBlocking(Dispatchers.IO) { repository.getScripts() }
                val tbl = LuaTable()
                list.forEachIndexed { idx, s ->
                    tbl.set(idx + 1, LuaTable().apply {
                        set("sName", s.fileName)
                        set("bEnabled", LuaValue.valueOf(s.enabled))
                    })
                }
                return tbl
            }
        })
        scriptMan.set("RestartScript", object : OneArgFunction() {
            override fun call(name: LuaValue): LuaValue {
                val target = name.tojstring()
                scope.launch(Dispatchers.IO) { reloadScript(target) }
                return LuaValue.TRUE
            }
        })
        scriptMan.set("StopScript", object : OneArgFunction() {
            override fun call(name: LuaValue): LuaValue {
                bridge.stopSingleScript(name.tojstring())
                return LuaValue.TRUE
            }
        })
        scriptMan.set("StartScript", object : OneArgFunction() {
            override fun call(name: LuaValue): LuaValue {
                bridge.startSingleScript(name.tojstring())
                return LuaValue.TRUE
            }
        })
        globals.set("ScriptMan", scriptMan)
    }

    private fun extractNick(value: LuaValue): String {
        return when {
            value.istable() -> value.get("sNick").tojstring()
            value.isstring() -> value.tojstring()
            else -> ""
        }
    }

    private fun userToLuaTable(user: OnlineUser): LuaTable {
        return LuaTable().apply {
            set("sNick", user.nick)
            set("sIP", user.ip)
            set("iProfile", user.profileIndex)
            set("sProfile", user.profileName)
            set("bOperator", LuaValue.valueOf(user.isOperator))
            set("iShareSize", user.shareBytes.toDouble())
            set("sDescription", user.description)
            set("sTag", user.tag)
            set("sEmail", user.email)
            set("sConnection", user.connection)
            set("iSlots", user.slots)
            set("bActive", LuaValue.valueOf(user.isActive))
        }
    }

    companion object {
        /**
         * Compiles Lua source without executing side effects to catch syntax errors in the editor.
         */
        fun validateSyntax(code: String, chunkName: String = "script.lua"): Result<Unit> {
            return runCatching {
                val globals = Globals()
                LoadState.install(globals)
                LuaC.install(globals)
                globals.load(code, chunkName)
                Unit
            }
        }
    }
}
