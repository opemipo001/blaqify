package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentRecordDao {
    @Query("SELECT * FROM document_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DocumentRecordEntity>>

    @Query("SELECT * FROM document_records WHERE id = :id")
    suspend fun getById(id: Long): DocumentRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: DocumentRecordEntity): Long

    @Query("DELETE FROM document_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedSignatureDao {
    @Query("SELECT * FROM saved_signatures ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedSignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SavedSignatureEntity): Long

    @Query("DELETE FROM saved_signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [DocumentRecordEntity::class, SavedSignatureEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun documentRecordDao(): DocumentRecordDao
    abstract fun savedSignatureDao(): SavedSignatureDao
}
