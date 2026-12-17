package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPermission
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.MenuItemWithVariants
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.OrderWithDetails
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.RolePermissionPolicy
import com.example.data.local.SyncStatus
import com.example.data.local.UserRole
import com.example.data.repository.OrderDraftItem
import com.example.data.repository.SyncConflictResolver
import com.example.ui.receipt.ReceiptPreviewDialog
import com.example.ui.theme.StatusAlertContainer
import com.example.ui.theme.StatusAlertRed
import com.example.ui.theme.StatusApproachingContainer
import com.example.ui.theme.StatusApproachingOrange
import com.example.ui.theme.StatusPaidContainer
import com.example.ui.theme.StatusPaidGreen
import com.example.ui.theme.StatusSyncBlue
import com.example.ui.theme.StatusSyncContainer

@Composable
fun OrdersTab(
    orders: List<OrderWithDetails>,
    customers: List<CustomerEntity>,
    menuItems: List<MenuItemWithVariants>,
    settings: AppSettingsEntity,
    activeRole: UserRole,
    permissions: Set<AppPermission>,
    onAdvanceStatus: (String, OrderStatus, OrderType) -> Unit,
    onCancelOrder: (String) -> Unit,
    onAddPayment: (String, Long, PaymentType, String) -> Unit,
    onUpdateOrder: (
        orderCloudId: String,
        customerId: Long,
        orderType: OrderType,
        address: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discount: Long,
        deliveryFee: Long,
        notes: String
    ) -> Unit,
    onOpenNewOrder: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<OrderType?>(null) }
    var paymentDialogOrder by remember { mutableStateOf<OrderWithDetails?>(null) }
    var receiptDialogOrder by remember { mutableStateOf<OrderWithDetails?>(null) }
    var editingOrder by remember { mutableStateOf<OrderWithDetails?>(null) }

    val canCreateOrder = AppPermission.CREATE_ORDER in permissions
    val canEditOrder = AppPermission.EDIT_ORDER in permissions
    val canRecordPayment = AppPermission.RECORD_PAYMENT in permissions
    val canIssueRefund = AppPermission.ISSUE_REFUND in permissions
    val canCancelOrder = AppPermission.CANCEL_ORDER in permissions
    val canPrintReceipt = AppPermission.PRINT_RECEIPT in permissions

    val filtered = remember(orders, searchQuery, selectedTypeFilter) {
        orders.filter { details ->
            val matchesQuery = searchQuery.isBlank() ||
                details.order.customerNameSnapshot.contains(searchQuery, ignoreCase = true) ||
                details.order.orderNumber.contains(searchQuery, ignoreCase = true) ||
                details.order.customerWhatsappSnapshot.contains(searchQuery, ignoreCase = true)
            val matchesType = selectedTypeFilter == null || details.order.orderType == selectedTypeFilter
            matchesQuery && matchesType
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama, WA, atau nomor pesanan") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("orders_search_input"),
                shape = MaterialTheme.shapes.medium
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTypeFilter == null,
                    onClick = { selectedTypeFilter = null },
                    label = { Text("Semua") }
                )
                FilterChip(
                    selected = selectedTypeFilter == OrderType.DELIVERY,
                    onClick = { selectedTypeFilter = OrderType.DELIVERY },
                    label = { Text("Delivery") }
                )
                FilterChip(
                    selected = selectedTypeFilter == OrderType.PICKUP,
                    onClick = { selectedTypeFilter = OrderType.PICKUP },
                    label = { Text("Pickup") }
                )
            }
        }

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Belum ada pesanan", style = MaterialTheme.typography.titleMedium)
                if (canCreateOrder) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onOpenNewOrder) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Buat Pesanan Pertama")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.order.cloudId }) { details ->
                    val canAdvance = RolePermissionPolicy.canAdvanceStatus(
                        activeRole,
                        details.order.orderStatus,
                        details.order.orderType
                    )
                    OrderCard(
                        details = details,
                        canAdvance = canAdvance,
                        canEdit = canEditOrder && !details.order.orderStatus.isTerminal,
                        canRecordPayment = canRecordPayment,
                        canPrintReceipt = canPrintReceipt,
                        canCancel = canCancelOrder && !details.order.orderStatus.isTerminal,
                        showFinancials = canRecordPayment || AppPermission.VIEW_FINANCIALS in permissions,
                        onAdvanceStatus = {
                            onAdvanceStatus(
                                details.order.cloudId,
                                details.order.orderStatus,
                                details.order.orderType
                            )
                        },
                        onEditOrder = { editingOrder = details },
                        onCancelOrder = { onCancelOrder(details.order.cloudId) },
                        onOpenPaymentDialog = { paymentDialogOrder = details },
                        onOpenReceipt = { receiptDialogOrder = details },
                        onOpenWhatsApp = {
                            val normalized = SyncConflictResolver.normalizeWhatsapp(details.order.customerWhatsappSnapshot)
                            val menuSummary = details.items.joinToString(", ") {
                                "${it.quantity}x ${it.menuNameSnapshot}"
                            }
                            val msg = buildString {
                                append("Halo Kak ${details.order.customerNameSnapshot}.\n\n")
                                append("Terima kasih telah memesan di Dapur Bumbu Jawa.\n")
                                append("Nomor Pesanan: ${details.order.orderNumber}\n")
                                append("Menu: $menuSummary\n")
                                append("Jadwal: ${SyncConflictResolver.formatWibDateTime(details.order.scheduledDateTimeEpochMs)}\n")
                                append("Jenis: ${details.order.orderType.label}\n")
                                append("Total: ${formatRupiah(details.order.totalRupiah)}\n")
                                append("Sisa: ${formatRupiah(details.order.remainingAmountRupiah)}\n\n")
                                append("Cita Rasa Ngangenin!")
                            }
                            val uri = Uri.parse("https://wa.me/$normalized?text=${Uri.encode(msg)}")
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    )
                }
            }
        }
    }

    paymentDialogOrder?.let { orderDetails ->
        AddPaymentDialog(
            order = orderDetails,
            allowRefund = canIssueRefund,
            onDismiss = { paymentDialogOrder = null },
            onConfirm = { amount, type, note ->
                onAddPayment(orderDetails.order.cloudId, amount, type, note)
                paymentDialogOrder = null
            }
        )
    }

    receiptDialogOrder?.let { orderDetails ->
        ReceiptPreviewDialog(
            orderDetails = orderDetails,
            settings = settings,
            onDismiss = { receiptDialogOrder = null },
            onStatusMessage = onShowMessage
        )
    }

    editingOrder?.let { orderDetails ->
        OrderFormDialog(
            customers = customers,
            menuItems = menuItems,
            canCreateCustomer = AppPermission.EDIT_CUSTOMER in permissions,
            initialOrder = orderDetails,
            onDismiss = { editingOrder = null },
            onSubmit = { customerId, orderType, addr, scheduledMs, items, disc, fee, _, notes ->
                onUpdateOrder(
                    orderDetails.order.cloudId,
                    customerId,
                    orderType,
                    addr,
                    scheduledMs,
                    items,
                    disc,
                    fee,
                    notes
                )
                editingOrder = null
            },
            onQuickCreateCustomer = { editingOrder = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderCard(
    details: OrderWithDetails,
    canAdvance: Boolean,
    canEdit: Boolean,
    canRecordPayment: Boolean,
    canPrintReceipt: Boolean,
    canCancel: Boolean,
    showFinancials: Boolean,
    onAdvanceStatus: () -> Unit,
    onEditOrder: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenPaymentDialog: () -> Unit,
    onOpenReceipt: () -> Unit,
    onOpenWhatsApp: () -> Unit
) {
    val order = details.order
    val syncColor = when (order.syncStatus) {
        SyncStatus.SYNCED -> StatusPaidGreen to StatusPaidContainer
        SyncStatus.CONFLICT -> StatusAlertRed to StatusAlertContainer
        else -> StatusSyncBlue to StatusSyncContainer
    }
    val payColor = when (order.paymentStatus) {
        PaymentStatus.PAID -> StatusPaidGreen to StatusPaidContainer
        PaymentStatus.DP -> StatusApproachingOrange to StatusApproachingContainer
        else -> StatusAlertRed to StatusAlertContainer
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.orderNumber,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${order.customerNameSnapshot} • ${order.orderType.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(color = syncColor.second, shape = MaterialTheme.shapes.small) {
                    Text(
                        text = order.syncStatus.name,
                        color = syncColor.first,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = SyncConflictResolver.formatWibDateTime(order.scheduledDateTimeEpochMs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )

            details.items.forEach { item ->
                Text(
                    text = "• ${item.quantity}x ${item.menuNameSnapshot}" +
                        if (item.variantNameSnapshot.isNotBlank()) " (${item.variantNameSnapshot})" else "",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showFinancials) {
                    Column {
                        Text(
                            text = "Total ${formatRupiah(order.totalRupiah)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sisa: ${formatRupiah(order.remainingAmountRupiah)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = if (order.orderType == OrderType.DELIVERY) order.deliveryAddress else "Ambil di Restoran",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = payColor.second, shape = MaterialTheme.shapes.small) {
                        Text(
                            text = order.paymentStatus.label,
                            color = payColor.first,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = order.orderStatus.label,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (canAdvance || canRecordPayment) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canAdvance) {
                        Button(
                            onClick = onAdvanceStatus,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lanjut")
                        }
                    }
                    if (canRecordPayment) {
                        OutlinedButton(
                            onClick = onOpenPaymentDialog,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bayar")
                        }
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canEdit) {
                    OutlinedButton(
                        onClick = onEditOrder,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("edit_order_${order.cloudId}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Pesanan", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
                if (canPrintReceipt) {
                    OutlinedButton(
                        onClick = onOpenReceipt,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("receipt_order_${order.cloudId}")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Cetak / Kirim Struk", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Struk")
                    }
                }
                OutlinedButton(
                    onClick = onOpenWhatsApp,
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Filled.Chat, contentDescription = "Kirim WhatsApp", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WA")
                }
                if (canCancel) {
                    OutlinedButton(
                        onClick = onCancelOrder,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            Icons.Filled.Cancel,
                            contentDescription = "Batalkan Pesanan",
                            tint = StatusAlertRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Batal", color = StatusAlertRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddPaymentDialog(
    order: OrderWithDetails,
    allowRefund: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long, PaymentType, String) -> Unit
) {
    var amountText by remember { mutableStateOf(order.order.remainingAmountRupiah.coerceAtLeast(0L).toString()) }
    var selectedType by remember { mutableStateOf(PaymentType.FULL) }
    var note by remember { mutableStateOf("Pelunasan") }
    val allowedTypes = remember(allowRefund) {
        if (allowRefund) PaymentType.entries else listOf(PaymentType.DP, PaymentType.FULL)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pembayaran") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pesanan ${order.order.orderNumber} • Sisa ${formatRupiah(order.order.remainingAmountRupiah)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allowedTypes.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    if (amt > 0L) onConfirm(amt, selectedType, note)
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
