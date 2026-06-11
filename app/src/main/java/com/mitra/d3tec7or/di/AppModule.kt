package com.mitra.d3tec7or.di

import android.content.Context
import androidx.room.Room
import com.mitra.d3tec7or.data.db.AlertDao
import com.mitra.d3tec7or.data.db.AppDatabase
import com.mitra.d3tec7or.data.db.CertFingerprintDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "d3tec7or.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideCertFingerprintDao(db: AppDatabase): CertFingerprintDao =
        db.certFingerprintDao()

    @Provides
    fun provideAlertDao(db: AppDatabase): AlertDao = db.alertDao()
}
