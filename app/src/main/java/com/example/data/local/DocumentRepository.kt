package com.example.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class DocumentRepository(
    private val context: Context,
    private val documentDao: DocumentRecordDao,
    private val signatureDao: SavedSignatureDao,
) {
    val documents: Flow<List<DocumentRecordEntity>> = documentDao.observeAll()
    val signatures: Flow<List<SavedSignatureEntity>> = signatureDao.observeAll()

    fun documentsDir(): File = File(context.filesDir, "documents").apply { mkdirs() }

    fun signaturesDir(): File = File(context.filesDir, "signatures").apply { mkdirs() }

    suspend fun insertDocument(record: DocumentRecordEntity): Long = documentDao.insert(record)

    suspend fun getDocumentById(id: Long): DocumentRecordEntity? = documentDao.getById(id)

    suspend fun deleteDocument(record: DocumentRecordEntity) = withContext(Dispatchers.IO) {
        File(record.filePath).delete()
        documentDao.deleteById(record.id)
    }

    suspend fun saveSignature(label: String, filePath: String): Long {
        return signatureDao.insert(
            SavedSignatureEntity(
                label = label.ifBlank { "My Signature" },
                filePath = filePath,
            )
        )
    }

    suspend fun deleteSignature(signature: SavedSignatureEntity) = withContext(Dispatchers.IO) {
        File(signature.filePath).delete()
        signatureDao.deleteById(signature.id)
    }
}
