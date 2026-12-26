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

    /**
     * Computes standard NMDC $Key from $Lock string.
     */
    fun lockToKey(lock: String): String {
        if (lock.isEmpty()) return ""
        val bytes = lock.toByteArray(Charsets.ISO_8859_1)
        val key = IntArray(bytes.size)
        for (i in 1 until bytes.size) {
            key[i] = (bytes[i].toInt() and 0xFF) xor (bytes[i - 1].toInt() and 0xFF)
        }
        key[0] = (bytes[0].toInt() and 0xFF) xor
            (bytes[bytes.size - 1].toInt() and 0xFF) xor
            (bytes[bytes.size - 2].toInt() and 0xFF) xor 5

        for (i in key.indices) {
            key[i] = ((key[i] shl 4) and 0xF0) or ((key[i] ushr 4) and 0x0F)
        }

        val sb = StringBuilder()
        for (v in key) {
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
        if (!raw.startsWith("\$MyINFO \$ALL ")) return null
        val afterPrefix = raw.removePrefix("\$MyINFO \$ALL ")
        val firstSpace = afterPrefix.indexOf(' ')
        if (firstSpace <= 0) return null
        val nick = afterPrefix.substring(0, firstSpace)
        val rest = afterPrefix.substring(firstSpace + 1)
        val parts = rest.split('$')
        if (parts.size < 5) return null

        val descAndTag = parts[0]
        val tagStart = descAndTag.lastIndexOf('<')
        val tagEnd = descAndTag.lastIndexOf('>')
        val tag = if (tagStart >= 0 && tagEnd > tagStart) {
            descAndTag.substring(tagStart, tagEnd + 1)
        } else {
            ""
        }
        val desc = if (tagStart >= 0 && tagEnd > tagStart) {
            descAndTag.substring(0, tagStart)
        } else {
            descAndTag
        }

        val connection = parts[2].trimEnd { it.code <= 16 }
        val email = parts[3]
        val shareBytes = parts[4].trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L

        val isActive = when {
            tag.contains(",M:A", ignoreCase = true) -> true
            tag.contains(",M:P", ignoreCase = true) -> false
            else -> true
        }
        val slots = Regex("S:(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val hubsMatch = Regex("H:(\\d+)(?:/(\\d+))?(?:/(\\d+))?").find(tag)
        val hubsCount = if (hubsMatch != null) {
            (hubsMatch.groupValues[1].toIntOrNull() ?: 0) +
                (hubsMatch.groupValues[2].toIntOrNull() ?: 0) +
                (hubsMatch.groupValues[3].toIntOrNull() ?: 0)
        } else 0

        return ParsedMyInfo(
            nick = nick,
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
