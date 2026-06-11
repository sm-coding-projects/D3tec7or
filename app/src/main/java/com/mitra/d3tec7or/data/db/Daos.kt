package com.mitra.d3tec7or.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CertFingerprintDao {
    @Query("SELECT * FROM cert_fingerprints WHERE host = :host")
    suspend fun forHost(host: String): CertFingerprintEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CertFingerprintEntity)

    @Query("DELETE FROM cert_fingerprints WHERE host = :host")
    suspend fun forget(host: String)

    @Query("SELECT * FROM cert_fingerprints ORDER BY host")
    fun all(): Flow<List<CertFingerprintEntity>>
}

@Dao
interface AlertDao {
    @Insert
    suspend fun insert(alert: AlertEntity): Long

    @Query("SELECT * FROM alerts ORDER BY timestampMillis DESC LIMIT :limit")
    fun recent(limit: Int = 200): Flow<List<AlertEntity>>

    @Query("UPDATE alerts SET acknowledged = 1 WHERE id = :id")
    suspend fun acknowledge(id: Long)

    @Query("DELETE FROM alerts")
    suspend fun clearAll()

    @Query(
        "SELECT COUNT(*) FROM alerts WHERE findingType = :type AND ssid = :ssid " +
            "AND timestampMillis > :sinceMillis"
    )
    suspend fun countRecentSimilar(type: String, ssid: String?, sinceMillis: Long): Int
}
