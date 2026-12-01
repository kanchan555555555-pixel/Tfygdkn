package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "converted_videos")
data class ConvertedVideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val outputUri: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val sourceSizeBytes: Long,
    val outputSizeBytes: Long,
    val durationMs: Long,
    val codecLabel: String,
    val averageBitrateBps: Int,
    val createdAtMs: Long = System.currentTimeMillis()
)
