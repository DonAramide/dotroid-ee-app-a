package com.dotroid.ee.integrationlab.storage

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "test_runs")
data class TestRunEntity(
    @PrimaryKey val runId: String,
    val startedEpochMs: Long,
    val finishedEpochMs: Long?,
    val variant: String,
    val label: String,
)

@Entity(tableName = "test_case_results")
data class TestCaseResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: String,
    val testId: String,
    val requirement: String,
    val title: String,
    val groupName: String,
    val appAVersion: String,
    val appBVersion: String,
    val sdkVersion: String,
    val deviceIdentity: String,
    val androidVersion: String,
    val environment: String,
    val preconditions: String,
    val expected: String,
    val actual: String,
    val result: String,
    val durationMs: Long,
    val evidence: String,
    val timestampEpochMs: Long,
)

@Entity(tableName = "ipc_invocations")
data class IpcInvocationEntity(
    @PrimaryKey val invocationId: String,
    val interfaceName: String,
    val methodName: String,
    val requestId: String?,
    val correlationId: String?,
    val startedEpochMs: Long,
    val finishedEpochMs: Long,
    val durationMs: Long,
    val connectionState: String,
    val resultCategory: String,
    val errorCode: String?,
    val sanitizedRequest: String,
    val sanitizedResponse: String,
    val callbackSequence: Long?,
    val serviceInstanceId: String?,
)

@Entity(tableName = "local_requests")
data class LocalRequestReferenceEntity(
    @PrimaryKey val requestId: String,
    val correlationId: String,
    val transactionType: String,
    val amountMinor: Long,
    val currency: String,
    val merchantId: String,
    val terminalId: String,
    val fingerprint: String,
    val engineTransactionId: String?,
    val lastSequence: Long,
    val lastStatus: String,
    val authoritative: Boolean,
    val createdEpochMs: Long,
)

@Entity(tableName = "redacted_events")
data class RedactedPaymentEventEntity(
    @PrimaryKey val eventId: String,
    val requestId: String,
    val sequence: Long,
    val stage: String,
    val receivedEpochMs: Long,
)

@Entity(tableName = "configuration_presets")
data class ConfigurationPresetEntity(
    @PrimaryKey val name: String,
    val json: String,
    val builtIn: Boolean,
    val updatedEpochMs: Long,
)

@Entity(tableName = "connection_history")
data class ConnectionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val state: String,
    val detail: String,
    val epochMs: Long,
)

@Dao
interface EvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(entity: TestRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(entities: List<TestCaseResultEntity>)

    @Query("SELECT * FROM test_case_results ORDER BY timestampEpochMs DESC")
    suspend fun allResults(): List<TestCaseResultEntity>

    @Query("SELECT * FROM test_runs ORDER BY startedEpochMs DESC LIMIT 1")
    suspend fun latestRun(): TestRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvocation(entity: IpcInvocationEntity)

    @Query("SELECT * FROM ipc_invocations ORDER BY startedEpochMs DESC")
    suspend fun invocations(): List<IpcInvocationEntity>

    @Query("DELETE FROM ipc_invocations")
    suspend fun clearInvocations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRequest(entity: LocalRequestReferenceEntity)

    @Query("SELECT * FROM local_requests ORDER BY createdEpochMs DESC")
    suspend fun requests(): List<LocalRequestReferenceEntity>

    @Query("SELECT * FROM local_requests WHERE requestId = :requestId LIMIT 1")
    suspend fun request(requestId: String): LocalRequestReferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(entity: RedactedPaymentEventEntity)

    @Query("SELECT * FROM redacted_events ORDER BY sequence ASC")
    suspend fun events(): List<RedactedPaymentEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(entity: ConfigurationPresetEntity)

    @Query("SELECT * FROM configuration_presets ORDER BY name")
    suspend fun presets(): List<ConfigurationPresetEntity>

    @Insert
    suspend fun insertHistory(entity: ConnectionHistoryEntity)

    @Query("SELECT * FROM connection_history ORDER BY epochMs DESC LIMIT 50")
    suspend fun history(): List<ConnectionHistoryEntity>
}

@Database(
    entities = [
        TestRunEntity::class,
        TestCaseResultEntity::class,
        IpcInvocationEntity::class,
        LocalRequestReferenceEntity::class,
        RedactedPaymentEventEntity::class,
        ConfigurationPresetEntity::class,
        ConnectionHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun evidence(): EvidenceDao
}
