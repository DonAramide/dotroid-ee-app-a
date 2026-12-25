package com.dotroid.ee.integrationlab.storage

import android.content.Context
import androidx.room.Room

object FailClosedAppDatabase {
    const val NAME = "integration-lab.db"
    const val VERSION = 1

    fun open(context: Context): AppDatabase {
        val decision = PersistenceDatabaseInspector.inspect(
            context.applicationContext,
            NAME,
            expectedVersion = VERSION,
            supportedFromVersions = emptySet(),
        )
        PersistenceDatabaseInspector.requireOpenAllowed(decision, NAME)
        return Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
            .build()
    }
}
