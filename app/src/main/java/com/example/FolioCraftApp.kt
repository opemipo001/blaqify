package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.data.local.DocumentRepository
import com.example.data.local.FolioDatabase
import com.example.domain.engine.OfficeToPdfEngine
import com.example.domain.engine.PdfToOfficeEngine
import com.example.domain.engine.PdfToolsEngine
import com.example.domain.engine.SecureSignEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: FolioDatabase = Room.databaseBuilder(
        appContext,
        FolioDatabase::class.java,
        "foliocraft.db",
    ).build()

    val documentRepository = DocumentRepository(
        context = appContext,
        documentDao = database.documentRecordDao(),
        signatureDao = database.savedSignatureDao(),
    )

    val officeToPdfEngine = OfficeToPdfEngine(appContext)
    val pdfToOfficeEngine = PdfToOfficeEngine(appContext)
    val pdfToolsEngine = PdfToolsEngine(appContext)
    val secureSignEngine = SecureSignEngine(appContext)
}

class FolioCraftApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        container = AppContainer(this)
    }
}
