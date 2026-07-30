package com.example.insolescansandbox.model.photo

import androidx.room.Dao
import androidx.room.Insert


// Dao in kotline is more of a "repository "
@Dao
interface PhotoCaptureDao {


    // wiring the PhotoCaptureEntity entiry to the local db
    @Insert
    suspend fun insert(entity: PhotoCaptureEntity)
}