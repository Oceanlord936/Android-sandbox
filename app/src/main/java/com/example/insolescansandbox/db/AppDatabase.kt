package com.example.insolescansandbox.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.insolescansandbox.model.photo.PhotoCaptureDao
import com.example.insolescansandbox.model.photo.PhotoCaptureEntity

@Database(entities = [PhotoCaptureEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {


    abstract fun photoCaptureDao(): PhotoCaptureDao
}