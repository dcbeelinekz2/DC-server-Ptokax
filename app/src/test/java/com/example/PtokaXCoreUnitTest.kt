package com.example

import com.example.data.PasswordHasher
import com.example.data.StarterScripts
import com.example.server.LuaScriptEngine
import com.example.server.NmdcFrameDecoder
import com.example.server.NmdcProtocol
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PtokaXCoreUnitTest {

    @Test
    fun lockToKey_isDeterministicAndValid() {
        val lock = NmdcProtocol.DEFAULT_LOCK
        val key = NmdcProtocol.lockToKey(lock)
        assertTrue(key.isNotEmpty())
        assertTrue(NmdcProtocol.isValidKey(lock, key))
        assertFalse(NmdcProtocol.isValidKey(lock, "WRONGKEY"))
        assertTrue(NmdcProtocol.lockToKey("A").isNotEmpty())
    }

    @Test
    fun isValidNick_checksLengthAndForbiddenChars() {
        assertTrue(NmdcProtocol.isValidNick("Operator_1", 2, 32))
        assertFalse(NmdcProtocol.isValidNick("A", 2, 32))
        assertFalse(NmdcProtocol.isValidNick("bad nick", 2, 32))
        assertFalse(NmdcProtocol.isValidNick("bad\$nick", 2, 32))
        assertFalse(NmdcProtocol.isValidNick("bad|nick", 2, 32))
    }

    @Test
    fun parseMyInfo_extractsShareSlotsModeAndTag() {
        val raw = "\$MyINFO \$ALL Alice My desc<ApexDC++ V:1.6.4,M:A,H:2/1/0,S:5>\$ \$100\u0001\$alice@mail.ru\$1073741824\$"
        val parsed = NmdcProtocol.parseMyInfo(raw)
        assertNotNull(parsed)
        assertEquals("Alice", parsed!!.nick)
        assertEquals("My desc", parsed.description)
        assertEquals(1073741824L, parsed.shareBytes)
        assertEquals(5, parsed.slots)
        assertEquals(3, parsed.hubsCount)
        assertTrue(parsed.isActive)
    }

    @Test
    fun parseMyInfo_rejectsIncompleteFrames() {
        assertNull(NmdcProtocol.parseMyInfo("\$MyINFO \$ALL Alice incomplete"))
    }

    @Test
    fun nmdcFrameDecoder_preservesUtf8AcrossReadsAndSeparatesFrames() = runBlocking {
        val decoder = NmdcFrameDecoder()
        val input = "<Alice> Привет|<Bob> мир|".toByteArray(Charsets.UTF_8)
        val splitAt = "<Alice> ".toByteArray(Charsets.UTF_8).size + 1
        val frames = mutableListOf<String>()

        assertTrue(decoder.consume(input, splitAt) {
            frames.add(it)
            true
        })
        assertTrue(decoder.consume(input.copyOfRange(splitAt, input.size), input.size - splitAt) {
            frames.add(it)
            true
        })
        assertEquals(listOf("<Alice> Привет", "<Bob> мир"), frames)
    }

    @Test
    fun nmdcFrameDecoder_rejectsOversizedFrames() = runBlocking {
        val decoder = NmdcFrameDecoder(maxFrameBytes = 3)
        val oversized = "abcd".toByteArray(Charsets.UTF_8)
        assertFalse(decoder.consume(oversized, oversized.size) { true })
    }

    @Test
    fun parseExtraPorts_filtersInvalidAndDuplicates() {
        val ports = NmdcProtocol.parseExtraPorts("4112, 80, 4111, 4112, 1209, abc", 4111)
        assertEquals(listOf(4112, 1209), ports)
    }

    @Test
    fun passwordHasher_verifiesCorrectPasswordOnly() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("SecretPass123", salt)
        assertTrue(PasswordHasher.verify("SecretPass123", salt, hash))
        assertFalse(PasswordHasher.verify("WrongPass", salt, hash))
    }

    @Test
    fun all24BundledLuaScripts_existAndPassSyntaxCheck() {
        val assetsDir = listOf(
            File("src/main/assets/scripts"),
            File("app/src/main/assets/scripts")
        ).firstOrNull { it.isDirectory }
        assertNotNull("assets/scripts directory must exist", assetsDir)

        val githubDir = listOf(
            File("../scripts"),
            File("scripts")
        ).firstOrNull { it.isDirectory }
        assertNotNull("GitHub scripts/ directory must exist", githubDir)

        assertEquals(24, StarterScripts.bundled.size)
        val enabledCount = StarterScripts.bundled.count { it.enabledByDefault }
        assertEquals("Only base scripts should be enabled by default", 2, enabledCount)

        for (spec in StarterScripts.bundled) {
            val assetFile = File(assetsDir, spec.fileName)
            assertTrue("Missing asset script: ${spec.fileName}", assetFile.exists())
            val githubFile = File(githubDir, spec.fileName)
            assertTrue("Missing GitHub script: ${spec.fileName}", githubFile.exists())

            val code = assetFile.readText(Charsets.UTF_8)
            assertEquals("GitHub and asset script must match: ${spec.fileName}", code, githubFile.readText(Charsets.UTF_8))

            val res = LuaScriptEngine.validateSyntax(code, spec.fileName)
            assertTrue("Syntax error in ${spec.fileName}: ${res.exceptionOrNull()?.message}", res.isSuccess)
        }

        val templateRes = LuaScriptEngine.validateSyntax(StarterScripts.newScriptTemplate, "template.lua")
        assertTrue(templateRes.isSuccess)
    }

    @Test
    fun luaSyntaxCheck_catchesInvalidCode() {
        val bad = "function broken(\n  Core.SendToAll('hi')\nend"
        assertTrue(LuaScriptEngine.validateSyntax(bad, "bad.lua").isFailure)
    }
}
