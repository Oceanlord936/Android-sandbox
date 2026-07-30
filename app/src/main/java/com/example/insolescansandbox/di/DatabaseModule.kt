package com.example.insolescansandbox.di

import android.content.Context
import androidx.room.Room
import com.example.insolescansandbox.db.AppDatabase
import com.example.insolescansandbox.model.photo.PhotoCaptureDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "insolescan.db").build()

    @Provides
    @Singleton
    fun providePhotoCaptureDao(database: AppDatabase): PhotoCaptureDao =
        database.photoCaptureDao()
}