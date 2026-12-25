package com.dotroid.ee.integrationlab.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

object PersistenceDatabaseInspector {
    private const val TAG = "PayAppPersistence"

    fun inspect(
        context: Context,
        databaseName: String,
        expectedVersion: Int,
        supportedFromVersions: Set<Int>,
    ): PersistenceOpenPolicy.Decision {
        return inspectFile(context.getDatabasePath(databaseName), expectedVersion, supportedFromVersions)
    }

    fun inspectFile(
        file: File,
        expectedVersion: Int,
        supportedFromVersions: Set<Int>,
    ): PersistenceOpenPolicy.Decision {
        if (!file.exists()) {
            return PersistenceOpenPolicy.decide(false, true, null, expectedVersion, supportedFromVersions)
        }
        val version = readUserVersion(file)
        val journal = File(file.path + "-journal")
        val interrupted = journal.exists() && journal.length() > 0L && version == null
        val decision = PersistenceOpenPolicy.decide(
            fileExists = true,
            readable = version != null,
            userVersion = version,
            expectedVersion = expectedVersion,
            supportedFromVersions = supportedFromVersions,
            interrupted = interrupted,
        )
        if (!decision.allowed) {
            Log.w(TAG, "open blocked name=${file.name} diagnostic=${decision.diagnostic} from=${decision.fromVersion} to=${decision.toVersion}")
        }
        return decision
    }

    fun requireOpenAllowed(decision: PersistenceOpenPolicy.Decision, databaseName: String) {
        if (!decision.allowed) {
            throw PersistenceBlockedException(decision.diagnostic, databaseName)
        }
    }

    private fun readUserVersion(file: File): Int? {
        return try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.version
            }
        } catch (_: Exception) {
            null
        }
    }
}
