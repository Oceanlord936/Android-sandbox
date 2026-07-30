package com.example.insolescansandbox.model.photo

import androidx.room.Entity
import androidx.room.PrimaryKey

// create local table for images

//auto gen id
// has dir url
// has capture time
@Entity(tableName = "photo_captures")
data class PhotoCaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val capturedAt: Long
)