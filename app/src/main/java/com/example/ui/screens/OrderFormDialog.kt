package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomerEntity
import com.example.data.local.MenuItemWithVariants
import com.example.data.local.OrderType
import com.example.data.local.OrderWithDetails
import com.example.data.repository.OrderDraftItem
import com.example.data.repository.SyncConflictResolver
import com.example.ui.theme.StatusAlertRed
import com.example.ui.theme.StatusApproachingContainer
import com.example.ui.theme.StatusApproachingOrange
import com.example.ui.theme.StatusPaidContainer
import com.example.ui.theme.StatusPaidGreen
import com.example.ui.theme.StatusSyncBlue
import com.example.ui.theme.StatusSyncContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderFormDialog(
    customers: List<CustomerEntity>,
    menuItems: List<MenuItemWithVariants>,
    canCreateCustomer: Boolean,
    initialOrder: OrderWithDetails? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        customerId: Long,
        orderType: OrderType,
        address: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discount: Long,
        deliveryFee: Long,
        initialDp: Long,
        notes: String
    ) -> Unit,
    onQuickCreateCustomer: () -> Unit
) {
    val isEditing = initialOrder != null
    val initialCustomer = remember(initialOrder, customers) {
        if (initialOrder != null) {
            customers.firstOrNull { it.customerId == initialOrder.order.customerId }
                ?: customers.firstOrNull { it.cloudId == initialOrder.order.customerCloudId }
                ?: customers.firstOrNull()
        } else {
            customers.firstOrNull()
        }
    }

    var selectedCustomer by remember(initialCustomer) { mutableStateOf(initialCustomer) }
    var orderType by remember(initialOrder) {
        mutableStateOf(initialOrder?.order?.orderType ?: OrderType.DELIVERY)
    }
    var address by remember(initialOrder, initialCustomer) {
        mutableStateOf(
            initialOrder?.order?.deliveryAddress?.ifBlank { initialCustomer?.address.orEmpty() }
                ?: initialCustomer?.address
                ?: "Gresik"
        )
    }
    var scheduledEpochMs by remember(initialOrder) {
        mutableLongStateOf(
            initialOrder?.order?.scheduledDateTimeEpochMs
                ?: SyncConflictResolver.defaultScheduledEpochMs(
                    nowEpochMs = System.currentTimeMillis(),
                    daysAhead = 1,
                    hourOfDay = 10,
                    minute = 0
                )
        )
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val draftItems = remember(initialOrder) {
        mutableStateListOf<OrderDraftItem>().apply {
            if (initialOrder != null) {
                addAll(
                    initialOrder.items.map { item ->
                        OrderDraftItem(
                            menuItemCloudId = item.menuItemCloudId,
                            menuNameSnapshot = item.menuNameSnapshot,
                            variantNameSnapshot = item.variantNameSnapshot,
                            unitPriceSnapshotRupiah = item.unitPriceSnapshotRupiah,
                            quantity = item.quantity,
                            specialNotes = item.specialNotes
                        )
                    }
                )
            }
        }
    }

    val availableMenus = remember(menuItems) { menuItems.filter { it.item.available } }
    var selectedMenu by remember(availableMenus) { mutableStateOf(availableMenus.firstOrNull()) }
    var selectedVariant by remember(selectedMenu) { mutableStateOf(selectedMenu?.variants?.firstOrNull()) }
    var pickerQuantity by remember { mutableIntStateOf(1) }

    var deliveryFeeText by remember(initialOrder) {
        mutableStateOf(
            (initialOrder?.order?.deliveryFeeRupiah
                ?: if ((initialOrder?.order?.orderType ?: OrderType.DELIVERY) == OrderType.DELIVERY) 10_000L else 0L
            ).toString()
        )
    }
    var discountText by remember(initialOrder) {
        mutableStateOf((initialOrder?.order?.discountRupiah ?: 0L).toString())
    }
    var dpText by remember(initialOrder) {
        mutableStateOf(if (isEditing) "0" else "50000")
    }
    var notes by remember(initialOrder) {
        mutableStateOf(initialOrder?.order?.notes.orEmpty())
    }

    val addMenuSelectionToDraft: () -> Unit = {
        val menu = selectedMenu
        if (menu != null) {
            val variantName = selectedVariant?.let { "${it.name} ${it.sizeLabel}".trim() }.orEmpty()
            val unitPrice = menu.item.priceRupiah + (selectedVariant?.priceDeltaRupiah ?: 0L)
            val existingIdx = draftItems.indexOfFirst {
                it.menuItemCloudId == menu.item.cloudId && it.variantNameSnapshot == variantName
            }
            if (existingIdx >= 0) {
                val cur = draftItems[existingIdx]
                draftItems[existingIdx] = cur.copy(quantity = cur.quantity + pickerQuantity)
            } else {
                draftItems.add(
                    OrderDraftItem(
                        menuItemCloudId = menu.item.cloudId,
                        menuNameSnapshot = menu.item.name,
                        variantNameSnapshot = variantName,
                        unitPriceSnapshotRupiah = unitPrice,
                        quantity = pickerQuantity
                    )
                )
            }
            pickerQuantity = 1
        }
    }

    val effectiveItemsPreview: List<OrderDraftItem> = if (draftItems.isNotEmpty()) {
        draftItems.toList()
    } else if (!isEditing && selectedMenu != null) {
        val menu = selectedMenu!!
        val unitPrice = menu.item.priceRupiah + (selectedVariant?.priceDeltaRupiah ?: 0L)
        listOf(
            OrderDraftItem(
                menuItemCloudId = menu.item.cloudId,
                menuNameSnapshot = menu.item.name,
                variantNameSnapshot = selectedVariant?.let { "${it.name} ${it.sizeLabel}".trim() }.orEmpty(),
                unitPriceSnapshotRupiah = unitPrice,
                quantity = pickerQuantity
            )
        )
    } else {
        emptyList()
    }

    val subtotal = effectiveItemsPreview.sumOf { it.unitPriceSnapshotRupiah * it.quantity.toLong() }
    val fee = if (orderType == OrderType.DELIVERY) deliveryFeeText.toLongOrNull() ?: 0L else 0L
    val discount = discountText.toLongOrNull() ?: 0L
    val totalPreview = (subtotal + fee - discount).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Edit Pesanan ${initialOrder!!.order.orderNumber}" else "Pesanan Baru"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (customers.isEmpty()) {
                    Text(
                        if (canCreateCustomer) {
                            "Belum ada pelanggan. Tambahkan pelanggan terlebih dahulu."
                        } else {
                            "Belum ada pelanggan. Minta Owner atau Admin menambahkan pelanggan terlebih dahulu."
                        }
                    )
                    if (canCreateCustomer) {
                        OutlinedButton(onClick = onQuickCreateCustomer) {
                            Text("Tambah Pelanggan")
                        }
                    }
                } else {
                    Text(
                        "Pelanggan: ${selectedCustomer?.fullName ?: "-"}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        customers.forEach { c ->
                            FilterChip(
                                selected = selectedCustomer?.customerId == c.customerId,
                                onClick = {
                                    selectedCustomer = c
                                    if (!isEditing || address.isBlank()) {
                                        address = c.address
                                    }
                                },
                                label = { Text(c.fullName) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OrderType.entries.forEach { t ->
                            FilterChip(
                                selected = orderType == t,
                                onClick = {
                                    orderType = t
                                    deliveryFeeText = if (t == OrderType.DELIVERY) {
                                        if ((deliveryFeeText.toLongOrNull() ?: 0L) == 0L) "10000" else deliveryFeeText
                                    } else {
                                        "0"
                                    }
                                },
                                label = { Text(t.label) }
                            )
                        }
                    }

                    if (orderType == OrderType.DELIVERY) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Alamat Pengiriman") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("order_address_input")
                        )
                    }

                    val scheduleTitle = if (orderType == OrderType.DELIVERY) {
                        "Tanggal & Jam Pengiriman (WIB)"
                    } else {
                        "Tanggal & Jam Pengambilan (WIB)"
                    }
                    Text(scheduleTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedCard(
                            onClick = { showDatePicker = true },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("order_date_picker_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CalendarMonth,
                                    contentDescription = "Pilih Tanggal",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        "Tanggal",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        SyncConflictResolver.formatWibDateOnly(scheduledEpochMs),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        OutlinedCard(
                            onClick = { showTimePicker = true },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 52.dp)
                                .testTag("order_time_picker_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Schedule,
                                    contentDescription = "Pilih Jam",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        "Jam",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        SyncConflictResolver.formatWibTimeOnly(scheduledEpochMs),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { scheduledEpochMs = System.currentTimeMillis() + 2L * 3600_000L }
                        ) { Text("2 Jam Lagi") }
                        OutlinedButton(
                            onClick = {
                                scheduledEpochMs = SyncConflictResolver.defaultScheduledEpochMs(
                                    System.currentTimeMillis(), daysAhead = 1, hourOfDay = 10, minute = 0
                                )
                            }
                        ) { Text("Besok 10:00") }
                        OutlinedButton(
                            onClick = {
                                scheduledEpochMs = SyncConflictResolver.defaultScheduledEpochMs(
                                    System.currentTimeMillis(), daysAhead = 1, hourOfDay = 14, minute = 0
                                )
                            }
                        ) { Text("Besok 14:00") }
                        OutlinedButton(
                            onClick = {
                                scheduledEpochMs = SyncConflictResolver.defaultScheduledEpochMs(
                                    System.currentTimeMillis(), daysAhead = 2, hourOfDay = 10, minute = 0
                                )
                            }
                        ) { Text("Lusa 10:00") }
                    }

                    val leadTimeMs = scheduledEpochMs - System.currentTimeMillis()
                    val (badgeText, badgeBg, badgeFg) = when {
                        leadTimeMs < 3600_000L -> Triple(
                            "Jadwal < 1 jam dari sekarang (pengingat otomatis dilewati)",
                            StatusApproachingContainer,
                            StatusApproachingOrange
                        )
                        leadTimeMs <= 48L * 3600_000L -> Triple(
                            "Pengingat otomatis aktif: H-1 Jam sebelum jadwal",
                            StatusSyncContainer,
                            StatusSyncBlue
                        )
                        else -> Triple(
                            "Pengingat otomatis aktif: H-24 Jam & H-1 Jam",
                            StatusPaidContainer,
                            StatusPaidGreen
                        )
                    }
                    Surface(
                        color = badgeBg,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeFg,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    HorizontalDivider()

                    Text(
                        "Item Pesanan (${draftItems.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (draftItems.isEmpty()) {
                        Text(
                            text = "Pilih menu di bawah lalu tekan '+ Tambah Item' (atau langsung simpan untuk 1 menu terpilih).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        draftItems.forEachIndexed { index, item ->
                            Surface(
                                tonalElevation = 1.dp,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.menuNameSnapshot,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val sub = buildString {
                                            if (item.variantNameSnapshot.isNotBlank()) {
                                                append(item.variantNameSnapshot)
                                                append(" • ")
                                            }
                                            append(formatRupiah(item.unitPriceSnapshotRupiah))
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (item.quantity > 1) {
                                                    draftItems[index] = item.copy(quantity = item.quantity - 1)
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Kurangi jumlah", modifier = Modifier.size(18.dp))
                                        }
                                        Text("${item.quantity}", fontWeight = FontWeight.Bold)
                                        IconButton(
                                            onClick = {
                                                draftItems[index] = item.copy(quantity = item.quantity + 1)
                                            }
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Tambah jumlah", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = { draftItems.removeAt(index) }
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Hapus item",
                                                tint = StatusAlertRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text("Tambah Menu", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableMenus.forEach { m ->
                            FilterChip(
                                selected = selectedMenu?.item?.menuItemId == m.item.menuItemId,
                                onClick = {
                                    selectedMenu = m
                                    selectedVariant = m.variants.firstOrNull()
                                },
                                label = { Text(m.item.name) }
                            )
                        }
                    }

                    selectedMenu?.variants?.takeIf { it.isNotEmpty() }?.let { vars ->
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            vars.forEach { v ->
                                FilterChip(
                                    selected = selectedVariant?.variantId == v.variantId,
                                    onClick = { selectedVariant = v },
                                    label = { Text("${v.name} ${v.sizeLabel}".trim()) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(onClick = { if (pickerQuantity > 1) pickerQuantity-- }) {
                                Icon(Icons.Filled.Remove, contentDescription = "Kurangi")
                            }
                            Text("$pickerQuantity", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { pickerQuantity++ }) {
                                Icon(Icons.Filled.Add, contentDescription = "Tambah")
                            }
                        }
                        OutlinedButton(
                            enabled = selectedMenu != null,
                            onClick = addMenuSelectionToDraft,
                            modifier = Modifier.testTag("add_order_item_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah Item")
                        }
                    }

                    if (orderType == OrderType.DELIVERY) {
                        OutlinedTextField(
                            value = deliveryFeeText,
                            onValueChange = { deliveryFeeText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Ongkos Kirim (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Diskon (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!isEditing) {
                        OutlinedTextField(
                            value = dpText,
                            onValueChange = { dpText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Uang Muka / DP (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Catatan Khusus") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Subtotal", style = MaterialTheme.typography.bodyMedium)
                                Text(formatRupiah(subtotal), style = MaterialTheme.typography.bodyMedium)
                            }
                            if (fee > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Ongkir", style = MaterialTheme.typography.bodyMedium)
                                    Text(formatRupiah(fee), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (discount > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Diskon", style = MaterialTheme.typography.bodyMedium)
                                    Text("-${formatRupiah(discount)}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Total Tagihan", fontWeight = FontWeight.Bold)
                                Text(
                                    formatRupiah(totalPreview),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (initialOrder != null) {
                                val paid = initialOrder.order.paidAmountRupiah
                                val estRemaining = (totalPreview - paid).coerceAtLeast(0L)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Sudah Dibayar (${formatRupiah(paid)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Sisa: ${formatRupiah(estRemaining)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedCustomer != null && effectiveItemsPreview.isNotEmpty(),
                onClick = {
                    val cust = selectedCustomer ?: return@Button
                    onSubmit(
                        cust.customerId,
                        orderType,
                        address,
                        scheduledEpochMs,
                        effectiveItemsPreview,
                        discount,
                        fee,
                        if (isEditing) 0L else (dpText.toLongOrNull() ?: 0L),
                        notes
                    )
                },
                modifier = Modifier.testTag(
                    if (isEditing) "confirm_save_order_button" else "confirm_create_order_button"
                )
            ) {
                Text(if (isEditing) "Simpan Perubahan" else "Simpan Pesanan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SyncConflictResolver.epochMsToUtcDateMillis(scheduledEpochMs)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedDateUtc = datePickerState.selectedDateMillis
                        if (pickedDateUtc != null) {
                            val (h, m) = SyncConflictResolver.extractWibHourMinute(scheduledEpochMs)
                            scheduledEpochMs = SyncConflictResolver.combineWibDateAndTime(pickedDateUtc, h, m)
                        }
                        showDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val (initHour, initMinute) = remember(scheduledEpochMs) {
            SyncConflictResolver.extractWibHourMinute(scheduledEpochMs)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Jam Pengiriman (WIB)") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(4.dp))
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val currentUtcDate = SyncConflictResolver.epochMsToUtcDateMillis(scheduledEpochMs)
                        scheduledEpochMs = SyncConflictResolver.combineWibDateAndTime(
                            utcDateMillis = currentUtcDate,
                            hourOfDay = timePickerState.hour,
                            minute = timePickerState.minute
                        )
                        showTimePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Batal") }
            }
        )
    }
}
