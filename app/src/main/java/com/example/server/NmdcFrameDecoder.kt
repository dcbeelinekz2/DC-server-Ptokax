package com.example.server

internal class NmdcFrameDecoder(
    private val maxFrameBytes: Int = DEFAULT_MAX_FRAME_BYTES
) {
    init {
        require(maxFrameBytes > 0)
    }

    private var frame = ByteArray(INITIAL_CAPACITY.coerceAtMost(maxFrameBytes))
    private var frameSize = 0

    suspend fun consume(
        input: ByteArray,
        length: Int,
        onFrame: suspend (String) -> Boolean
    ): Boolean {
        require(length in 0..input.size)
        for (index in 0 until length) {
            val byte = input[index]
            if (byte == FRAME_SEPARATOR) {
                val decoded = String(frame, 0, frameSize, Charsets.UTF_8).trim('\r', '\n')
                frameSize = 0
                if (decoded.isNotEmpty() && !onFrame(decoded)) return false
            } else {
                if (frameSize == maxFrameBytes) return false
                ensureCapacity(frameSize + 1)
                frame[frameSize++] = byte
            }
        }
        return true
    }

    private fun ensureCapacity(required: Int) {
        if (required <= frame.size) return
        val capacity = (frame.size * 2).coerceAtMost(maxFrameBytes)
        frame = frame.copyOf(capacity.coerceAtLeast(required))
    }

    private companion object {
        const val INITIAL_CAPACITY = 1024
        const val DEFAULT_MAX_FRAME_BYTES = 65_536
        const val FRAME_SEPARATOR: Byte = '|'.code.toByte()
    }
}
