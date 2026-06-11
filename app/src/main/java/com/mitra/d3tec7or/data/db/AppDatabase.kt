package com.mitra.d3tec7or.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [CertFingerprintEntity::class, AlertEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun certFingerprintDao(): CertFingerprintDao
    abstract fun alertDao(): AlertDao
}
