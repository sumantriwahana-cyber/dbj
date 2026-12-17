package com.example.ui.receipt

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettingsEntity
import com.example.data.local.OrderWithDetails
import com.example.data.repository.SyncConflictResolver
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.MaroonPrimary
import com.example.ui.theme.StatusPaidGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReceiptPreviewDialog(
    orderDetails: OrderWithDetails,
    settings: AppSettingsEntity,
    onDismiss: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    val order = orderDetails.order

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        ReceiptGenerator.writePdfToUri(context, uri, orderDetails, settings)
                    }
                }
                isBusy = false
                result.onSuccess {
                    onStatusMessage("Struk PDF ${order.orderNumber} berhasil disimpan.")
                }.onFailure {
                    onStatusMessage("Gagal menyimpan PDF: ${it.localizedMessage}")
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = MaroonPrimary)
                Text("Struk & Resi Pesanan")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = Color.White,
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_brand_logo),
                                contentDescription = settings.restaurantName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, GoldAccent, CircleShape)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = settings.restaurantName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaroonPrimary
                            )
                            Text(
                                text = settings.tagline,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF9A7B1C)
                            )
                            Text(
                                text = "WA: ${settings.whatsappNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF5D5350),
                                textAlign = TextAlign.Center
                            )
                        }

                        HorizontalDivider(color = Color(0xFFE5DDD7))

                        ReceiptKeyValueRow("No. Struk", order.orderNumber, bold = true)
                        ReceiptKeyValueRow("Pelanggan", order.customerNameSnapshot)
                        ReceiptKeyValueRow("WhatsApp", order.customerWhatsappSnapshot)
                        ReceiptKeyValueRow("Layanan", order.orderType.label)
                        ReceiptKeyValueRow(
                            "Jadwal",
                            SyncConflictResolver.formatWibDateTime(order.scheduledDateTimeEpochMs)
                        )

                        HorizontalDivider(color = Color(0xFFE5DDD7))

                        orderDetails.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.quantity}x ${item.menuNameSnapshot}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF1E1918)
                                    )
                                    if (item.variantNameSnapshot.isNotBlank()) {
                                        Text(
                                            text = item.variantNameSnapshot,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF6A5E5C)
                                        )
                                    }
                                }
                                Text(
                                    text = ReceiptGenerator.formatRupiah(item.subtotalRupiah),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF1E1918)
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFFE5DDD7))

                        ReceiptKeyValueRow("Subtotal", ReceiptGenerator.formatRupiah(order.subtotalRupiah))
                        if (order.discountRupiah > 0L) {
                            ReceiptKeyValueRow("Diskon", "-${ReceiptGenerator.formatRupiah(order.discountRupiah)}")
                        }
                        if (order.deliveryFeeRupiah > 0L) {
                            ReceiptKeyValueRow("Ongkir", ReceiptGenerator.formatRupiah(order.deliveryFeeRupiah))
                        }
                        ReceiptKeyValueRow(
                            "Total",
                            ReceiptGenerator.formatRupiah(order.totalRupiah),
                            bold = true,
                            valueColor = MaroonPrimary
                        )
                        ReceiptKeyValueRow(
                            "Sudah Bayar",
                            ReceiptGenerator.formatRupiah(order.paidAmountRupiah),
                            valueColor = StatusPaidGreen
                        )
                        ReceiptKeyValueRow(
                            "Sisa",
                            ReceiptGenerator.formatRupiah(order.remainingAmountRupiah),
                            bold = true
                        )
                        ReceiptKeyValueRow("Status", "${order.paymentStatus.label} • ${order.orderStatus.label}")
                    }
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Menyiapkan struk...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            runCatching {
                                ReceiptGenerator.printReceipt(context, orderDetails, settings)
                            }.onFailure {
                                onStatusMessage("Gagal membuka cetak: ${it.localizedMessage}")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_receipt_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cetak")
                    }

                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                scope.launch {
                                    isBusy = true
                                    val res = runCatching {
                                        withContext(Dispatchers.IO) {
                                            ReceiptGenerator.savePdfToDownloadsQPlus(context, orderDetails, settings)
                                        }
                                    }
                                    isBusy = false
                                    res.onSuccess { savedPath ->
                                        onStatusMessage("Struk PDF tersimpan di $savedPath")
                                    }.onFailure {
                                        createPdfLauncher.launch(ReceiptGenerator.buildPdfFileName(order.orderNumber))
                                    }
                                }
                            } else {
                                createPdfLauncher.launch(ReceiptGenerator.buildPdfFileName(order.orderNumber))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_pdf_receipt_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan PDF")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        ReceiptGenerator.exportJpgToCache(context, orderDetails, settings)
                                    }
                                }
                                isBusy = false
                                res.onSuccess { jpgFile ->
                                    val intent = ReceiptGenerator.createShareIntent(
                                        context = context,
                                        file = jpgFile,
                                        mimeType = "image/jpeg",
                                        order = orderDetails
                                    )
                                    context.startActivity(
                                        Intent.createChooser(intent, "Kirim Struk JPG ke Pelanggan")
                                    )
                                }.onFailure {
                                    onStatusMessage("Gagal menyiapkan JPG: ${it.localizedMessage}")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_jpg_receipt_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kirim JPG")
                    }

                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                val res = runCatching {
                                    withContext(Dispatchers.IO) {
                                        ReceiptGenerator.exportPdfToCache(context, orderDetails, settings)
                                    }
                                }
                                isBusy = false
                                res.onSuccess { pdfFile ->
                                    val intent = ReceiptGenerator.createShareIntent(
                                        context = context,
                                        file = pdfFile,
                                        mimeType = "application/pdf",
                                        order = orderDetails
                                    )
                                    context.startActivity(
                                        Intent.createChooser(intent, "Kirim Struk PDF ke Pelanggan")
                                    )
                                }.onFailure {
                                    onStatusMessage("Gagal menyiapkan PDF: ${it.localizedMessage}")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_pdf_receipt_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kirim PDF")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun ReceiptKeyValueRow(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: Color = Color(0xFF1E1918)
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF6A5E5C)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor
        )
    }
}
