package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.SavedSignatureEntity
import com.example.domain.engine.StrokePoint
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.LocalFolioAccents
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SignHubScreen(
    signatures: List<SavedSignatureEntity>,
    isVerifying: Boolean,
    onOpenSignWorkflow: () -> Unit,
    onVerifyExternalPdf: (android.net.Uri) -> Unit,
    onSaveDrawnSignature: (String, List<List<StrokePoint>>, Float, Float, Int) -> Unit,
    onSaveTypedSignature: (String, String, Int, Int) -> Unit,
    onDeleteSignature: (SavedSignatureEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalFolioAccents.current
    var showCreator by remember { mutableStateOf(false) }

    val verifyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onVerifyExternalPdf(uri)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "title") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Secure Sign Studio", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Sign PDFs privately on-device and verify SHA-256 tamper-evident seals.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Primary Action Cards
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = accents.signTeal),
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenSignWorkflow)
                            .testTag("sign_hub_launch_sign"),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Draw, contentDescription = null, tint = Color.White)
                            }
                            Text("Sign a PDF", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "Place signature & audit seal",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .clickable(enabled = !isVerifying) {
                                verifyPicker.launch(arrayOf("application/pdf"))
                            }
                            .testTag("sign_hub_verify_pdf"),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accents.verifiedGreenContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isVerifying) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = accents.verifiedGreen)
                                }
                            }
                            Text("Verify Seal", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Check PDF integrity hash",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Saved Signatures Vault Header
            item(key = "vault_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Saved Signatures (${signatures.size})", style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = { showCreator = true },
                        colors = ButtonDefaults.buttonColors(containerColor = accents.signTeal),
                        modifier = Modifier.testTag("sign_hub_create_sig"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create")
                    }
                }
            }

            if (signatures.isEmpty()) {
                item(key = "empty_sigs") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Draw,
                                contentDescription = null,
                                tint = accents.signTeal,
                                modifier = Modifier.size(38.dp),
                            )
                            Text(stringResource(R.string.empty_signatures_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.empty_signatures_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { showCreator = true }) {
                                Text("Draw or Type Signature")
                            }
                        }
                    }
                }
            } else {
                items(signatures, key = { it.id }) { sig ->
                    val dateStr = remember(sig.createdAt) {
                        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(sig.createdAt))
                    }
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = File(sig.filePath),
                                    contentDescription = sig.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(sig.label, style = MaterialTheme.typography.titleSmall)
                                    Text("Saved $dateStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { onDeleteSignature(sig) },
                                    modifier = Modifier.testTag("delete_sig_${sig.id}"),
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete signature",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security Architecture Explainer Card
            item(key = "security_note") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = accents.signTeal)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("How Blaqify Sealing Works", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Your signature is embedded directly into the PDF alongside a SHA-256 content digest and unique Certificate Seal ID. If any page is altered later, Verify Seal immediately flags the mismatch. Everything stays strictly on your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "spacer") { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showCreator) {
        SignaturePadDialog(
            onDismiss = { showCreator = false },
            onSaveDrawn = { label, strokes, w, h, ink ->
                onSaveDrawnSignature(label, strokes, w, h, ink)
                showCreator = false
            },
            onSaveTyped = { label, text, ink, styleIdx ->
                onSaveTypedSignature(label, text, ink, styleIdx)
                showCreator = false
            },
        )
    }
}
