package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "document_records")
data class DocumentRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val filePath: String,
    val mimeType: String,
    val toolId: String,
    val sizeBytes: Long,
    val originalSizeBytes: Long,
    val pageCount: Int,
    val sha256Hash: String,
    val signerName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "saved_signatures")
data class SavedSignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val filePath: String,
    val createdAt: Long = System.currentTimeMillis(),
)
