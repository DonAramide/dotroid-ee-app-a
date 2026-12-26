package com.dotroid.ee.integrationlab.storage

import android.content.Context
import androidx.room.Room

object FailClosedAppDatabase {
    const val NAME = "integration-lab.db"
    const val VERSION = 1

    fun open(context: Context): AppDatabase {
        val app = context.applicationContext
        val file = app.getDatabasePath(NAME)
        val decision = PersistenceDatabaseInspector.inspect(
            app,
            NAME,
            expectedVersion = VERSION,
            supportedFromVersions = emptySet(),
        )
        PersistenceDatabaseInspector.requireOpenAllowed(decision, NAME)
        val db = Room.databaseBuilder(app, AppDatabase::class.java, NAME)
            .openHelperFactory(NonDestructiveRoomOpenHelperFactory())
            .build()
        try {
            db.openHelper.writableDatabase
        } catch (error: Exception) {
            runCatching { db.close() }
            throw PersistenceBlockedException(PersistenceOpenPolicy.DIAG_CORRUPT, NAME)
        }
        SqliteHeaderInspector.markInitialized(file)
        return db
    }
}
