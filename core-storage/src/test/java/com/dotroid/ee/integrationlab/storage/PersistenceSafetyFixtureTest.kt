package com.dotroid.ee.integrationlab.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class PersistenceSafetyFixtureTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun freshInstallIsAllowed() {
        val decision = PersistenceOpenPolicy.decide(false, true, null, 1, emptySet())
        assertTrue(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_FRESH, decision.diagnostic)
    }

    @Test
    fun currentVersionOpens() {
        val decision = PersistenceOpenPolicy.decide(true, true, 1, 1, emptySet())
        assertTrue(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_OPEN, decision.diagnostic)
    }

    @Test
    fun upgradeWithoutMigrationIsRefused() {
        val decision = PersistenceOpenPolicy.decide(true, true, 0, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_MISSING_MIGRATION, decision.diagnostic)
    }

    @Test
    fun unsupportedDowngradeIsRefused() {
        val decision = PersistenceOpenPolicy.decide(true, true, 2, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_DOWNGRADE, decision.diagnostic)
    }

    @Test
    fun missingMigrationIsRefused() {
        val decision = PersistenceOpenPolicy.decide(true, true, 0, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_MISSING_MIGRATION, decision.diagnostic)
    }

    @Test
    fun corruptedDatabaseIsRefused() {
        val decision = PersistenceOpenPolicy.decide(true, false, null, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_CORRUPT, decision.diagnostic)
    }

    @Test
    fun interruptedMigrationIsRefused() {
        val decision = PersistenceOpenPolicy.decide(true, false, null, 1, emptySet(), interrupted = true)
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_INTERRUPTED, decision.diagnostic)
    }

    @Test
    fun refusedOpenPreservesUnknownOutcomeFixture() {
        val db = temp.newFile("integration-lab.db")
        db.writeText("requestId=fixture-1 lastStatus=UNKNOWN_OUTCOME")
        val before = sha256(db)
        val decision = PersistenceOpenPolicy.decide(true, true, 2, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(before, sha256(db))
        assertTrue(db.readText().contains("UNKNOWN_OUTCOME"))
    }

    @Test
    fun previouslyInitializedMissingDatabaseIsRefused() {
        val decision = PersistenceOpenPolicy.decide(
            fileExists = false,
            readable = true,
            userVersion = null,
            expectedVersion = 1,
            supportedFromVersions = emptySet(),
            previouslyInitialized = true,
        )
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_MISSING, decision.diagnostic)
    }

    @Test
    fun headerInspectorRejectsEightByteCorruptionWithoutOpeningSqlite() {
        val db = temp.newFile("corrupt-header.db")
        db.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 9, 8, 7))
        val before = sha256(db)
        val header = SqliteHeaderInspector.inspect(db)
        assertFalse(header.valid)
        val decision = PersistenceOpenPolicy.decide(true, header.valid, header.userVersion, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_CORRUPT, decision.diagnostic)
        assertEquals(before, sha256(db))
        assertEquals(8L, db.length())
    }

    @Test
    fun restartAfterRefusalStillSeesOriginalBytes() {
        val db = temp.newFile("integration-lab.db")
        db.writeBytes(byteArrayOf(9, 8, 7, 6))
        val before = sha256(db)
        assertFalse(PersistenceOpenPolicy.decide(true, true, 3, 1, emptySet()).allowed)
        assertFalse(PersistenceOpenPolicy.decide(true, true, 3, 1, emptySet()).allowed)
        assertEquals(before, sha256(db))
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }
}
