package com.tvclean.core.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandValidatorTest {
    @Test
    fun rejectsArbitraryShellInjectionInPackageName() {
        val result = CommandValidator.disablePackage("com.example.app; rm -rf /")
        assertTrue(result.isFailure)
    }

    @Test
    fun blocksDisablingSystemCriticalPackage() {
        val result = CommandValidator.disablePackage("com.android.systemui")
        assertTrue(result.isFailure)
    }

    @Test
    fun allowsDisablingOptionalPreloadPackage() {
        val result = CommandValidator.disablePackage("com.tcl.partnercustomizer")
        assertTrue(result.isSuccess)
        assertEquals("pm disable-user --user 0 com.tcl.partnercustomizer", result.getOrThrow().command)
    }

    @Test
    fun trimCachesNeverUsesPmClear() {
        val cmd = CommandValidator.trimCachesSafe()
        assertTrue(!cmd.command.contains("pm clear"))
        assertTrue(cmd.command.startsWith("pm trim-caches"))
    }
}
