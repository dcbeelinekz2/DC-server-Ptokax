package com.example.server

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

data class ParsedMyInfo(
    val nick: String,
    val description: String,
    val tag: String,
    val connection: String,
    val email: String,
    val shareBytes: Long,
    val isActive: Boolean,
    val slots: Int,
    val hubsCount: Int
)

object NmdcProtocol {
    const val DEFAULT_LOCK = "EXTENDEDPROTOCOLABCABCABCABCABCABC"
    const val DEFAULT_PK = "PtokaX_DCBEELINEKZ"
    private val INVALID_NICK_CHARS = setOf('$', '|', ' ', '<', '>', '\r', '\n', '\t')
    private val SLOTS_REGEX = Regex("S:(\\d+)")
    private val HUBS_REGEX = Regex("H:(\\d+)(?:/(\\d+))?(?:/(\\d+))?")

    /**
     * Computes standard NMDC $Key from $Lock string.
     */
    fun lockToKey(lock: String): String {
        if (lock.isEmpty()) return ""
        val bytes = lock.toByteArray(Charsets.ISO_8859_1)
        val lastIndex = bytes.lastIndex
        val beforeLastIndex = (lastIndex - 1).coerceAtLeast(0)
        val sb = StringBuilder(bytes.size)
        for (i in bytes.indices) {
            val value = if (i == 0) {
                (bytes[0].toInt() and 0xFF) xor
                    (bytes[lastIndex].toInt() and 0xFF) xor
                    (bytes[beforeLastIndex].toInt() and 0xFF) xor 5
            } else {
                (bytes[i].toInt() and 0xFF) xor (bytes[i - 1].toInt() and 0xFF)
            }
            val v = ((value shl 4) and 0xF0) or ((value ushr 4) and 0x0F)
            when (v) {
                0 -> sb.append("/%DCN000%/")
                5 -> sb.append("/%DCN005%/")
                36 -> sb.append("/%DCN036%/")
                96 -> sb.append("/%DCN096%/")
                124 -> sb.append("/%DCN124%/")
                126 -> sb.append("/%DCN126%/")
                else -> sb.append(v.toChar())
            }
        }
        return sb.toString()
    }

    fun isValidKey(lock: String, key: String): Boolean {
        val expected = lockToKey(lock)
        return expected.isNotEmpty() && key.trim() == expected
    }

    fun isValidNick(nick: String, minLen: Int, maxLen: Int): Boolean {
        if (nick.length < minLen || nick.length > maxLen) return false
        return nick.none { it in INVALID_NICK_CHARS || it.code < 33 }
    }

    /**
     * Parses `$MyINFO $ALL <nick> <desc><tag>$ $<conn><flag>$<email>$<share>$`.
     */
    fun parseMyInfo(raw: String): ParsedMyInfo? {
        val prefix = "\$MyINFO \$ALL "
        if (!raw.startsWith(prefix)) return null
        val nickStart = prefix.length
        val nickEnd = raw.indexOf(' ', nickStart)
        if (nickEnd <= nickStart) return null

        val descStart = nickEnd + 1
        val descEnd = raw.indexOf('$', descStart)
        if (descEnd < 0) return null
        val separatorEnd = raw.indexOf('$', descEnd + 1)
        if (separatorEnd < 0) return null
        val connectionEnd = raw.indexOf('$', separatorEnd + 1)
        if (connectionEnd < 0) return null
        val emailEnd = raw.indexOf('$', connectionEnd + 1)
        if (emailEnd < 0) return null
        val shareStart = emailEnd + 1
        val shareEnd = raw.indexOf('$', shareStart).let { if (it < 0) raw.length else it }

        val descAndTag = raw.substring(descStart, descEnd)
        val tagStart = descAndTag.lastIndexOf('<')
        val tagEnd = descAndTag.lastIndexOf('>')
        val hasTag = tagStart >= 0 && tagEnd > tagStart
        val tag = if (hasTag) {
            descAndTag.substring(tagStart, tagEnd + 1)
        } else {
            ""
        }
        val desc = if (hasTag) {
            descAndTag.substring(0, tagStart)
        } else {
            descAndTag
        }

        val connection = raw.substring(separatorEnd + 1, connectionEnd).trimEnd { it.code <= 16 }
        val email = raw.substring(connectionEnd + 1, emailEnd)
        val shareBytes = raw.substring(shareStart, shareEnd).trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L

        val isActive = when {
            tag.contains(",M:A", ignoreCase = true) -> true
            tag.contains(",M:P", ignoreCase = true) -> false
            else -> true
        }
        val slots = SLOTS_REGEX.find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val hubsMatch = HUBS_REGEX.find(tag)
        val hubsCount = if (hubsMatch != null) {
            (hubsMatch.groupValues[1].toIntOrNull() ?: 0) +
                (hubsMatch.groupValues[2].toIntOrNull() ?: 0) +
                (hubsMatch.groupValues[3].toIntOrNull() ?: 0)
        } else 0

        return ParsedMyInfo(
            nick = raw.substring(nickStart, nickEnd),
            description = desc,
            tag = tag,
            connection = connection,
            email = email,
            shareBytes = shareBytes,
            isActive = isActive,
            slots = slots,
            hubsCount = hubsCount
        )
    }

    fun formatBotMyInfo(nick: String, description: String, email: String): String {
        return "\$MyINFO \$ALL $nick $description<PtokaX V:1.0,M:A,H:0/0/1,S:0>$ \$0.01\u0001\$$email\$0\$"
    }

    fun escapeChat(text: String): String {
        return text
            .replace("|", "&#124;")
            .replace("$", "&#36;")
    }

    fun formatShare(bytes: Long): String {
        if (bytes < 1024L) return "$bytes Б"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f КБ", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f МБ", mb)
        val gb = mb / 1024.0
        if (gb < 1024.0) return String.format(Locale.US, "%.2f ГБ", gb)
        val tb = gb / 1024.0
        return String.format(Locale.US, "%.2f ТБ", tb)
    }

    fun formatUptime(seconds: Long): String {
        val d = seconds / 86400
        val h = (seconds % 86400) / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            d > 0 -> String.format(Locale.US, "%dд %02d:%02d:%02d", d, h, m, s)
            h > 0 -> String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
            else -> String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun getLocalIpv4Addresses(): List<String> {
        val result = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        addr.hostAddress?.let { result.add(it) }
                    }
                }
            }
        }
        // Prefer typical LAN prefixes first (192.168, 10., 172.16-31)
        return result.distinct().sortedBy { ip ->
            when {
                ip.startsWith("192.168.") -> 0
                ip.startsWith("10.") -> 1
                ip.startsWith("172.") -> 2
                else -> 3
            }
        }
    }

    fun parseExtraPorts(raw: String, primaryPort: Int): List<Int> {
        return raw.split(',', ';', ' ')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1024..65535 && it != primaryPort }
            .distinct()
    }
}
