
package com.example.pavantraders.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(
            value = ["entityType", "entityId"],
            unique = true
        )
    ]
)
data class SyncOutboxEntry(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // PRODUCT, PARTY, PURCHASE, SALE,
    // STOCK, STOCK_MOVEMENT, LEDGER, CASH_FLOW
    val entityType: String,

    // Stable business identifier, not a local Room ID.
    val entityId: String,

    // UPSERT or DELETE
    val operation: String = "UPSERT",

    val queuedAt: Long = System.currentTimeMillis(),

    val attemptCount: Int = 0,

    val lastError: String = ""
)

@Dao
interface SyncOutboxDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: SyncOutboxEntry): Long

    @Query("""
        SELECT * FROM sync_outbox
        ORDER BY queuedAt ASC, id ASC
        LIMIT :limit
    """)
    suspend fun getPending(
        limit: Int = 100
    ): List<SyncOutboxEntry>

    @Query("""
        DELETE FROM sync_outbox
        WHERE id = :id
    """)
    suspend fun remove(id: Long)

    @Query("""
        UPDATE sync_outbox
        SET attemptCount = attemptCount + 1,
            lastError = :error
        WHERE id = :id
    """)
    suspend fun markFailed(
        id: Long,
        error: String
    )

    @Query("""
        DELETE FROM sync_outbox
        WHERE entityType = :entityType
        AND entityId = :entityId
    """)
    suspend fun removeForEntity(
        entityType: String,
        entityId: String
    )

    @Query("""
        SELECT COUNT(*) FROM sync_outbox
    """)
    suspend fun getPendingCount(): Int
}
