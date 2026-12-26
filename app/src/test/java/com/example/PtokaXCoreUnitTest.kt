package com.example

import com.example.data.PasswordHasher
import com.example.data.StarterScripts
import com.example.server.LuaScriptEngine
import com.example.server.NmdcProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PtokaXCoreUnitTest {

    @Test
    fun lockToKey_isDeterministicAndValid() {
        val lock = NmdcProtocol.DEFAULT_LOCK
        val key = NmdcProtocol.lockToKey(lock)
        assertTrue(key.isNotEmpty())
        assertTrue(NmdcProtocol.isValidKey(lock, key))
        assertFalse(NmdcProtocol.isValidKey(lock, "WRONGKEY"))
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
    fun starterLuaScripts_allPassSyntaxCheck() {
        assertTrue(StarterScripts.bundled.isNotEmpty())
        for (spec in StarterScripts.bundled) {
            val res = LuaScriptEngine.validateSyntax(spec.code, spec.fileName)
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
