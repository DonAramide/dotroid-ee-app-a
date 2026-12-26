package com.dotroid.r84.persistencefixture

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotroid.ee.integrationlab.storage.PersistenceDatabaseInspector
import com.dotroid.ee.integrationlab.storage.PersistenceOpenPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class CorruptInspectDiagnosticTest {
    @Test
    fun inspectFileOnCorruptBytesReportsWhetherTheFileSurvives() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "r84-corrupt-diag.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        com.dotroid.ee.integrationlab.storage.SqliteHeaderInspector.clearInitialized(file)
        file.parentFile?.mkdirs()
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 9, 8, 7))
        val beforeExists = file.exists()
        val beforeLen = file.length()
        val beforeHash = sha256(file)
        val decision = PersistenceDatabaseInspector.inspectFile(file, 1, emptySet())
        val afterExists = file.exists()
        val afterLen = if (afterExists) file.length() else -1L
        val afterHash = if (afterExists) sha256(file) else "MISSING"
        val report = "beforeExists=$beforeExists beforeLen=$beforeLen beforeHash=$beforeHash allowed=${decision.allowed} diagnostic=${decision.diagnostic} afterExists=$afterExists afterLen=$afterLen afterHash=$afterHash"
        File(context.cacheDir, "r84-corrupt-diag.txt").writeText(report)
        println(report)
        assertTrue(report, decision.diagnostic == "DB_REFUSE_CORRUPT")
        assertTrue(report, afterExists && afterHash == beforeHash)
    }

    @Test
    fun healthyWalDatabaseWithStaleMainHeaderVersionIsAdmitted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "r84-wal-healthy.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        com.dotroid.ee.integrationlab.storage.SqliteHeaderInspector.clearInitialized(file)
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            db.enableWriteAheadLogging()
            db.execSQL("CREATE TABLE t (id INTEGER PRIMARY KEY, v TEXT)")
            db.execSQL("INSERT INTO t(v) VALUES ('wal-healthy')")
            db.version = 1
            val wal = File(file.path + "-wal")
            assertTrue(wal.isFile && wal.length() > 0L)
            val beforeDb = sha256(file)
            val beforeWal = sha256(wal)
            val decision = PersistenceDatabaseInspector.inspectFile(file, 1, emptySet())
            assertTrue(decision.allowed)
            assertEquals(PersistenceOpenPolicy.DIAG_OPEN, decision.diagnostic)
            assertEquals(1, decision.fromVersion)
            assertEquals(beforeDb, sha256(file))
            assertEquals(beforeWal, sha256(wal))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun validHeaderCorruptPagesAreRefusedAndPreserved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "r84-page-corrupt.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        com.dotroid.ee.integrationlab.storage.SqliteHeaderInspector.clearInitialized(file)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE t (id INTEGER PRIMARY KEY, v TEXT)")
            db.execSQL("INSERT INTO t(v) VALUES ('keep')")
            db.version = 1
        }
        val bytes = file.readBytes()
        val pageSize = ((bytes[16].toInt() and 0xff) shl 8) or (bytes[17].toInt() and 0xff)
        assertTrue(file.length() >= pageSize * 2L)
        for (i in pageSize until (pageSize * 2)) {
            bytes[i] = 0xFF.toByte()
        }
        file.writeBytes(bytes)
        val before = sha256(file)
        val decision = PersistenceDatabaseInspector.inspectFile(file, 1, emptySet())
        assertFalse(decision.allowed)
        assertEquals(PersistenceOpenPolicy.DIAG_CORRUPT, decision.diagnostic)
        assertEquals(before, sha256(file))
        file.delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(file.readBytes())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
