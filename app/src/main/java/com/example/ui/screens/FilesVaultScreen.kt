package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DocumentRecordEntity
import com.example.domain.engine.FileIoHelper
import com.example.domain.model.DocTool
import com.example.ui.components.ToolBadgePill
import com.example.ui.components.rememberToolStyle
import com.example.ui.theme.LocalFolioAccents
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class VaultFilter(val label: String) {
    ALL("All"),
    PDF("PDF"),
    OFFICE("Office"),
    SIGNED("Signed"),
}

@Composable
fun FilesVaultScreen(
    documents: List<DocumentRecordEntity>,
    onPreviewPdf: (File, String) -> Unit,
    onShare: (DocumentRecordEntity) -> Unit,
    onExport: (DocumentRecordEntity) -> Unit,
    onVerifySeal: (File, String) -> Unit,
    onDelete: (DocumentRecordEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeFilter by remember { mutableStateOf(VaultFilter.ALL) }
    val filtered = remember(documents, activeFilter) {
        when (activeFilter) {
            VaultFilter.ALL -> documents
            VaultFilter.PDF -> documents.filter { it.mimeType == "application/pdf" }
            VaultFilter.OFFICE -> documents.filter { it.mimeType != "application/pdf" }
            VaultFilter.SIGNED -> documents.filter { it.toolId == DocTool.SIGN_PDF.id }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Document Vault", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${documents.size} local file${if (documents.size == 1) "" else "s"} ready to preview, share, or export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(VaultFilter.entries) { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("vault_filter_${filter.name}"),
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    EmptyVaultCard(isFiltered = activeFilter != VaultFilter.ALL)
                }
            } else {
                items(filtered, key = { it.id }) { doc ->
                    DocumentVaultCard(
                        record = doc,
                        onPreviewPdf = if (doc.mimeType == "application/pdf") {
                            { onPreviewPdf(File(doc.filePath), doc.displayName) }
                        } else null,
                        onShare = { onShare(doc) },
                        onExport = { onExport(doc) },
                        onVerifySeal = if (doc.toolId == DocTool.SIGN_PDF.id) {
                            { onVerifySeal(File(doc.filePath), doc.displayName) }
                        } else null,
                        onDelete = { onDelete(doc) },
                    )
                }
            }

            item(key = "spacer") { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun EmptyVaultCard(isFiltered: Boolean) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_vault_1798529434352)
    } else {
        null
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = R.drawable.img_empty_vault_1798529434352,
                contentDescription = "Empty document vault illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Text(
                text = if (isFiltered) "No matching documents" else stringResource(R.string.empty_files_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (isFiltered) {
                    "Try switching to another filter tab to view your other converted files."
                } else {
                    stringResource(R.string.empty_files_desc)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DocumentVaultCard(
    record: DocumentRecordEntity,
    onPreviewPdf: (() -> Unit)?,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onVerifySeal: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val tool = remember(record.toolId) { DocTool.fromId(record.toolId) }
    val style = rememberToolStyle(tool)
    val accents = LocalFolioAccents.current
    val dateLabel = remember(record.createdAt) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(record.createdAt))
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_doc_${record.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(style.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(style.icon, contentDescription = null, tint = style.accent, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = record.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${FileIoHelper.formatFileSize(record.sizeBytes)}  •  ${record.pageCount} pg  •  $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ToolBadgePill(text = tool.badgeText, accent = style.accent, container = style.container)
            }

            if (record.signerName != null) {
                Surface(
                    color = accents.verifiedGreenContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = accents.verifiedGreen,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Sealed by ${record.signerName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accents.verifiedGreen,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onPreviewPdf != null) {
                        IconButton(onClick = onPreviewPdf) {
                            Icon(Icons.Filled.Visibility, contentDescription = "Preview PDF", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (onVerifySeal != null) {
                        IconButton(onClick = onVerifySeal) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = "Verify cryptographic seal", tint = accents.verifiedGreen)
                        }
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Filled.Share, contentDescription = "Share document")
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Filled.Download, contentDescription = "Save copy to device")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete document", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
