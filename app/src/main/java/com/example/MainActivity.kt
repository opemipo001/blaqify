package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.engine.FileIoHelper
import com.example.domain.model.DocTool
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.VerificationResultDialog
import com.example.ui.screens.ExternalFileViewerScreen
import com.example.ui.screens.FilesVaultScreen
import com.example.ui.screens.SignDocumentScreen
import com.example.ui.screens.SignHubScreen
import com.example.ui.screens.ToolWorkspaceScreen
import com.example.ui.screens.ToolsHomeScreen
import com.example.ui.theme.FolioCraftTheme
import com.example.ui.viewmodel.FolioViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

private const val ROUTE_TOOLS = "tools"
private const val ROUTE_SIGN_HUB = "sign_hub"
private const val ROUTE_FILES = "files"
private const val ROUTE_WORKSPACE = "workspace/{toolId}"
private const val ROUTE_SIGN_DOC = "sign_document"
private const val ROUTE_EXTERNAL_VIEWER = "external_viewer"

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private data class PendingExport(val file: File, val displayName: String, val mimeType: String)
private data class ActivePdfPreview(val file: File, val displayName: String, val mimeType: String)

data class IncomingIntentRequest(
    val uris: List<Uri>,
    val mimeType: String?,
    val isMultiple: Boolean,
    val token: Long = System.nanoTime(),
)

class MainActivity : ComponentActivity() {
    private val _incomingIntent = MutableStateFlow<IncomingIntentRequest?>(null)
    private val incomingIntent: StateFlow<IncomingIntentRequest?> = _incomingIntent.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseIncomingIntent(intent)
        val app = application as FolioCraftApp
        setContent {
            FolioCraftTheme {
                FolioCraftRoot(
                    appContainer = app.container,
                    incomingIntentFlow = incomingIntent,
                    onConsumeIncomingIntent = { _incomingIntent.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingIntent(intent)
    }

    private fun parseIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                _incomingIntent.value = IncomingIntentRequest(
                    uris = listOf(uri),
                    mimeType = intent.type,
                    isMultiple = false,
                )
            }
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.data
                    ?: return
                _incomingIntent.value = IncomingIntentRequest(
                    uris = listOf(uri),
                    mimeType = intent.type,
                    isMultiple = false,
                )
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.filterNotNull()
                    .orEmpty()
                if (uris.isNotEmpty()) {
                    _incomingIntent.value = IncomingIntentRequest(
                        uris = uris,
                        mimeType = intent.type,
                        isMultiple = true,
                    )
                }
            }
        }
    }
}

@Composable
fun FolioCraftRoot(
    appContainer: AppContainer,
    incomingIntentFlow: StateFlow<IncomingIntentRequest?>,
    onConsumeIncomingIntent: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: FolioViewModel = viewModel(
        factory = FolioViewModel.factory(context, appContainer),
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TOOLS

    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val signatures by viewModel.signatures.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val processingState by viewModel.processingState.collectAsStateWithLifecycle()
    val verificationResult by viewModel.verificationResult.collectAsStateWithLifecycle()
    val verifying by viewModel.verifying.collectAsStateWithLifecycle()
    val externalSession by viewModel.externalSession.collectAsStateWithLifecycle()
    val loadingExternalFile by viewModel.loadingExternalFile.collectAsStateWithLifecycle()
    val externalError by viewModel.externalError.collectAsStateWithLifecycle()
    val incomingRequest by incomingIntentFlow.collectAsStateWithLifecycle()

    LaunchedEffect(incomingRequest?.token) {
        val req = incomingRequest ?: return@LaunchedEffect
        onConsumeIncomingIntent()
        if (req.isMultiple && req.uris.size > 1) {
            val isImages = req.mimeType?.startsWith("image/") == true
            val targetTool = if (isImages) DocTool.IMAGE_TO_PDF else DocTool.MERGE_PDF
            viewModel.resetWorkspace()
            viewModel.addSelectedUris(req.uris, replaceExisting = true)
            navController.navigate("workspace/${targetTool.id}") {
                launchSingleTop = true
            }
        } else {
            val uri = req.uris.firstOrNull() ?: return@LaunchedEffect
            viewModel.openExternalUri(uri, req.mimeType)
            navController.navigate(ROUTE_EXTERNAL_VIEWER) {
                launchSingleTop = true
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingExport by remember { mutableStateOf<PendingExport?>(null) }
    var activePreview by remember { mutableStateOf<ActivePdfPreview?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { targetUri ->
        val item = pendingExport
        pendingExport = null
        if (targetUri != null && item != null) {
            scope.launch {
                val ok = FileIoHelper.exportFileToUri(context, item.file, targetUri)
                snackbarHostState.showSnackbar(
                    if (ok) "Saved copy of ${item.displayName}" else "Could not save copy."
                )
            }
        }
    }

    fun requestExport(file: File, displayName: String, mimeType: String) {
        if (!file.exists()) {
            scope.launch { snackbarHostState.showSnackbar("File no longer exists on device.") }
            return
        }
        pendingExport = PendingExport(file, displayName, mimeType)
        exportLauncher.launch(displayName)
    }

    fun shareFileSafe(file: File, mimeType: String) {
        if (!file.exists()) {
            scope.launch { snackbarHostState.showSnackbar("File no longer exists on device.") }
            return
        }
        FileIoHelper.shareFile(context, file, mimeType)
    }

    val tabs = remember {
        listOf(
            TopLevelTab(ROUTE_TOOLS, R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build),
            TopLevelTab(ROUTE_SIGN_HUB, R.string.nav_sign, Icons.Filled.Draw, Icons.Outlined.Draw),
            TopLevelTab(ROUTE_FILES, R.string.nav_files, Icons.Filled.Folder, Icons.Outlined.Folder),
        )
    }
    val showTopLevelNav = currentRoute in setOf(ROUTE_TOOLS, ROUTE_SIGN_HUB, ROUTE_FILES)

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp,
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    if (tab.route == ROUTE_FILES && documents.isNotEmpty()) {
                                        BadgedBox(badge = { Badge { Text("${documents.size}") } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_TOOLS,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(ROUTE_TOOLS) {
                        ToolsHomeScreen(
                            searchQuery = searchQuery,
                            onSearchChange = viewModel::updateSearchQuery,
                            recentCount = documents.size,
                            signatureCount = signatures.size,
                            onSelectTool = { tool ->
                                viewModel.resetWorkspace()
                                if (tool == DocTool.SIGN_PDF) {
                                    navController.navigate(ROUTE_SIGN_DOC)
                                } else {
                                    navController.navigate("workspace/${tool.id}")
                                }
                            },
                        )
                    }

                    composable(ROUTE_SIGN_HUB) {
                        SignHubScreen(
                            signatures = signatures,
                            isVerifying = verifying,
                            onOpenSignWorkflow = {
                                viewModel.resetWorkspace()
                                navController.navigate(ROUTE_SIGN_DOC)
                            },
                            onVerifyExternalPdf = viewModel::verifyPdfUri,
                            onSaveDrawnSignature = { label, strokes, w, h, ink ->
                                viewModel.saveDrawnSignature(label, strokes, w, h, ink)
                            },
                            onSaveTypedSignature = { label, text, ink, styleIdx ->
                                viewModel.saveTypedSignature(label, text, ink, styleIdx)
                            },
                            onDeleteSignature = viewModel::deleteSignature,
                        )
                    }

                    composable(ROUTE_FILES) {
                        FilesVaultScreen(
                            documents = documents,
                            onPreviewPdf = { file, name ->
                                activePreview = ActivePdfPreview(file, name, "application/pdf")
                            },
                            onShare = { doc -> shareFileSafe(File(doc.filePath), doc.mimeType) },
                            onExport = { doc -> requestExport(File(doc.filePath), doc.displayName, doc.mimeType) },
                            onVerifySeal = { file, name -> viewModel.verifyPdfFile(file, name) },
                            onDelete = viewModel::deleteDocument,
                        )
                    }

                    composable(
                        route = ROUTE_WORKSPACE,
                        arguments = listOf(navArgument("toolId") { type = NavType.StringType }),
                    ) { entry ->
                        val tool = DocTool.fromId(entry.arguments?.getString("toolId"))
                        ToolWorkspaceScreen(
                            tool = tool,
                            selectedFiles = selectedFiles,
                            processingState = processingState,
                            onBack = { navController.popBackStack() },
                            onAddUris = viewModel::addSelectedUris,
                            onRemoveFile = viewModel::removeSelectedFile,
                            onMoveFile = viewModel::moveSelectedFile,
                            onRunImageToPdf = viewModel::runImageToPdf,
                            onRunConversion = viewModel::runOfficeOrPdfConversion,
                            onRunMerge = viewModel::runMergePdf,
                            onRunSplit = viewModel::runSplitPdf,
                            onRunCompress = viewModel::runCompressPdf,
                            onPreviewPdf = { file, name ->
                                activePreview = ActivePdfPreview(file, name, "application/pdf")
                            },
                            onShareOutput = { out -> shareFileSafe(File(out.filePath), out.mimeType) },
                            onExportOutput = { out -> requestExport(File(out.filePath), out.displayName, out.mimeType) },
                        )
                    }

                    composable(ROUTE_SIGN_DOC) {
                        SignDocumentScreen(
                            selectedFiles = selectedFiles,
                            signatures = signatures,
                            processingState = processingState,
                            onBack = { navController.popBackStack() },
                            onPickPdfUri = { uri -> viewModel.addSelectedUris(listOf(uri), replaceExisting = true) },
                            onSaveDrawnSignature = viewModel::saveDrawnSignature,
                            onSaveTypedSignature = viewModel::saveTypedSignature,
                            onSignDocument = viewModel::runSignPdf,
                            onPreviewPdf = { file, name ->
                                activePreview = ActivePdfPreview(file, name, "application/pdf")
                            },
                            onShareOutput = { out -> shareFileSafe(File(out.filePath), out.mimeType) },
                            onExportOutput = { out -> requestExport(File(out.filePath), out.displayName, out.mimeType) },
                            onVerifySeal = { file, name -> viewModel.verifyPdfFile(file, name) },
                        )
                    }

                    composable(ROUTE_EXTERNAL_VIEWER) {
                        ExternalFileViewerScreen(
                            session = externalSession,
                            isLoading = loadingExternalFile,
                            errorMessage = externalError,
                            onBackToHome = {
                                if (!navController.popBackStack()) {
                                    navigateTopLevel(ROUTE_TOOLS)
                                }
                            },
                            onOpenInTool = { session, tool ->
                                viewModel.preloadExternalSessionForTool(session)
                                if (tool == DocTool.SIGN_PDF) {
                                    navController.navigate(ROUTE_SIGN_DOC)
                                } else {
                                    navController.navigate("workspace/${tool.id}")
                                }
                            },
                            onVerifyPdf = { file, name -> viewModel.verifyPdfFile(file, name) },
                            onShareFile = { file, mime -> shareFileSafe(file, mime) },
                            onSaveCopy = { file, name, mime -> requestExport(file, name, mime) },
                        )
                    }
                }
            }
        }
    }

    activePreview?.let { preview ->
        PdfPreviewDialog(
            file = preview.file,
            displayName = preview.displayName,
            onDismiss = { activePreview = null },
            onShare = { shareFileSafe(preview.file, preview.mimeType) },
            onExport = { requestExport(preview.file, preview.displayName, preview.mimeType) },
        )
    }

    verificationResult?.let { result ->
        VerificationResultDialog(
            result = result,
            onDismiss = viewModel::dismissVerification,
        )
    }
}
