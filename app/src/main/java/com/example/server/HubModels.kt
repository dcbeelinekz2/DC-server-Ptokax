package com.example.server

enum class ServerStatus {
    STOPPED,
    STARTING,
    RUNNING,
    STOPPING,
    ERROR
}

data class OnlineUser(
    val nick: String,
    val ip: String,
    val profileIndex: Int = -1, // -1 = unregistered
    val profileName: String = "Гость",
    val isOperator: Boolean = false,
    val isBot: Boolean = false,
    val shareBytes: Long = 0L,
    val description: String = "",
    val tag: String = "",
    val email: String = "",
    val connection: String = "",
    val slots: Int = 0,
    val isActive: Boolean = true,
    val supports: Set<String> = emptySet(),
    val myInfoRaw: String = "",
    val connectedAtMillis: Long = System.currentTimeMillis()
)

data class HubRuntimeSnapshot(
    val status: ServerStatus = ServerStatus.STOPPED,
    val errorMessage: String? = null,
    val startedAtMillis: Long = 0L,
    val activePorts: List<Int> = emptyList(),
    val localIps: List<String> = emptyList(),
    val onlineUsers: List<OnlineUser> = emptyList(),
    val totalShareBytes: Long = 0L,
    val peakUsers: Int = 0,
    val bytesIn: Long = 0L,
    val bytesOut: Long = 0L,
    val messagesCount: Long = 0L,
    val activeScriptsCount: Int = 0,
    val scriptErrorsCount: Int = 0,
    val uptimeSeconds: Long = 0L
)
