package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppPermission
import com.example.data.local.CustomerEntity
import com.example.data.local.MenuGalleryStorage
import com.example.data.local.MenuItemEntity
import com.example.data.local.MenuItemWithVariants
import com.example.data.local.MenuPhotoCatalog
import com.example.ui.theme.StatusAlertRed
import com.example.ui.theme.StatusPaidContainer
import com.example.ui.theme.StatusPaidGreen
import kotlinx.coroutines.launch

@Composable
fun MenuTab(
    menuItems: List<MenuItemWithVariants>,
    permissions: Set<AppPermission>,
    onToggleAvailability: (String, Boolean) -> Unit,
    onUpsertMenuItem: (String?, String, String, String, Long, String?) -> Unit,
    onDeleteMenuItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val canEditMenu = AppPermission.EDIT_MENU in permissions
    val canToggleStock = AppPermission.TOGGLE_MENU_STOCK in permissions

    var showAddDialog by remember { mutableStateOf(false) }
    var editingMenu by remember { mutableStateOf<MenuItemEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        if (canEditMenu) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_menu_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Menu")
                }
            }
        } else {
            RoleRestrictionBanner(
                text = if (canToggleStock) {
                    "Mode Staf Dapur: dapat mengubah status stok. Edit harga & menu khusus Owner dan Admin."
                } else {
                    "Mode Baca: tambah, edit, dan hapus menu hanya untuk Owner dan Admin."
                }
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(menuItems, key = { it.item.cloudId }) { entry ->
                val item = entry.item

                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MenuItemPhoto(
                                photoKey = item.photoKey,
                                menuName = item.name,
                                categoryName = item.categoryName,
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(MaterialTheme.shapes.small)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.categoryName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = formatRupiah(item.priceRupiah),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StatusPaidGreen
                                )
                            }
                            if (canToggleStock) {
                                Switch(
                                    checked = item.available,
                                    onCheckedChange = { onToggleAvailability(item.cloudId, it) }
                                )
                            } else {
                                Surface(
                                    color = if (item.available) StatusPaidContainer else MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = if (item.available) "Tersedia" else "Habis",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.available) StatusPaidGreen else StatusAlertRed,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (item.description.isNotBlank()) {
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (entry.variants.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                entry.variants.forEach { variant ->
                                    Text(
                                        text = "• ${variant.name} ${variant.sizeLabel}".trim() +
                                            if (variant.priceDeltaRupiah > 0) " (+${formatRupiah(variant.priceDeltaRupiah)})" else "",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        if (canEditMenu) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { editingMenu = item },
                                    modifier = Modifier.testTag("edit_menu_${item.cloudId}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit Menu")
                                }
                                IconButton(
                                    onClick = { onDeleteMenuItem(item.cloudId) },
                                    modifier = Modifier.testTag("delete_menu_${item.cloudId}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Hapus Menu", tint = StatusAlertRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingMenu != null) {
        AddOrEditMenuDialog(
            initial = editingMenu,
            onDismiss = {
                showAddDialog = false
                editingMenu = null
            },
            onConfirm = { cat, name, desc, price, photoKey ->
                onUpsertMenuItem(editingMenu?.cloudId, cat, name, desc, price, photoKey)
                showAddDialog = false
                editingMenu = null
            }
        )
    }
}

@Composable
fun CustomersTab(
    customers: List<CustomerEntity>,
    permissions: Set<AppPermission>,
    onUpsertCustomer: (String?, String, String, String, String) -> Unit,
    onDeleteCustomer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val canEditCustomer = AppPermission.EDIT_CUSTOMER in permissions
    var showDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${customers.size} Pelanggan Tersimpan",
                style = MaterialTheme.typography.titleMedium
            )
            if (canEditCustomer) {
                Button(
                    onClick = { showDialog = true },
                    modifier = Modifier.testTag("add_customer_button")
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah")
                }
            }
        }

        if (!canEditCustomer) {
            RoleRestrictionBanner(
                text = "Mode Baca: tambah, edit, dan hapus pelanggan hanya untuk Owner dan Admin."
            )
        }

        if (customers.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.RestaurantMenu,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text("Belum ada data pelanggan", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(customers, key = { it.cloudId }) { customer ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customer.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "WA: ${customer.whatsappNumber} (${customer.normalizedWhatsapp})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (customer.address.isNotBlank()) {
                                    Text(
                                        text = customer.address,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = StatusPaidContainer, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = "${customer.totalTransactions}x",
                                        color = StatusPaidGreen,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (canEditCustomer) {
                                    IconButton(
                                        onClick = { editingCustomer = customer },
                                        modifier = Modifier.testTag("edit_customer_${customer.cloudId}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit Pelanggan")
                                    }
                                    IconButton(
                                        onClick = { onDeleteCustomer(customer.cloudId) },
                                        modifier = Modifier.testTag("delete_customer_${customer.cloudId}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Hapus Pelanggan", tint = StatusAlertRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog || editingCustomer != null) {
        AddOrEditCustomerDialog(
            initial = editingCustomer,
            onDismiss = {
                showDialog = false
                editingCustomer = null
            },
            onConfirm = { name, wa, addr, notes ->
                onUpsertCustomer(editingCustomer?.cloudId, name, wa, addr, notes)
                showDialog = false
                editingCustomer = null
            }
        )
    }
}

@Composable
private fun RoleRestrictionBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun AddOrEditCustomerDialog(
    initial: CustomerEntity? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.fullName ?: "") }
    var wa by remember(initial) { mutableStateOf(initial?.whatsappNumber ?: "") }
    var address by remember(initial) { mutableStateOf(initial?.address ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Pelanggan" else "Edit Pelanggan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_name_input")
                )
                OutlinedTextField(
                    value = wa,
                    onValueChange = { wa = it },
                    label = { Text("Nomor WhatsApp (08...)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_wa_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat Lengkap") },
                    modifier = Modifier.fillMaxWidth().testTag("customer_address_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, wa, address, notes) },
                enabled = name.isNotBlank() && wa.length >= 9,
                modifier = Modifier.testTag("save_customer_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun MenuItemPhoto(
    photoKey: String,
    menuName: String,
    categoryName: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackRes = MenuPhotoCatalog.drawableFor(photoKey, menuName, categoryName)
    val galleryFile = remember(photoKey) {
        MenuGalleryStorage.resolveGalleryFile(context, photoKey)?.takeIf { it.exists() }
    }
    if (galleryFile != null) {
        AsyncImage(
            model = galleryFile,
            contentDescription = menuName,
            contentScale = ContentScale.Crop,
            placeholder = painterResource(id = fallbackRes),
            error = painterResource(id = fallbackRes),
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = fallbackRes),
            contentDescription = menuName,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    }
}

@Composable
private fun AddOrEditMenuDialog(
    initial: MenuItemEntity? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Long, String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember(initial) { mutableStateOf(initial?.categoryName ?: "Makanan") }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var desc by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var priceText by remember(initial) { mutableStateOf(initial?.priceRupiah?.toString() ?: "") }
    var customPhotoKey by remember(initial) { mutableStateOf<String?>(initial?.photoKey) }
    var galleryError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    MenuGalleryStorage.persistPickedImage(context, uri)
                }.onSuccess { savedKey ->
                    customPhotoKey = savedKey
                    galleryError = null
                }.onFailure { err ->
                    galleryError = err.localizedMessage ?: "Gagal memuat foto galeri"
                }
            }
        }
    }

    val previewPhotoKey = remember(customPhotoKey, name, category) {
        customPhotoKey ?: MenuPhotoCatalog.inferPhotoKey(name, category)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Menu" else "Edit Menu") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MenuItemPhoto(
                        photoKey = previewPhotoKey,
                        menuName = name.ifBlank { "Preview Menu" },
                        categoryName = category,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                customPhotoKey?.let { MenuGalleryStorage.isGalleryKey(it) } == true ->
                                    "Foto dipilih dari Galeri Perangkat"
                                customPhotoKey == null ->
                                    "Foto otomatis sesuai nama menu"
                                else ->
                                    "Foto dipilih dari galeri menu"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("pick_menu_gallery_button")
                        ) {
                            Icon(
                                Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Pilih dari Galeri")
                        }
                    }
                }

                galleryError?.let { err ->
                    Text(
                        text = err,
                        color = StatusAlertRed,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Makanan", "Paket & Tumpeng", "Hampers & Hantaran", "Minuman").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Menu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Harga (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Deskripsi") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Atau Pilih Foto Bawaan", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = customPhotoKey == null,
                        onClick = { customPhotoKey = null },
                        label = { Text("Otomatis") }
                    )
                    MenuPhotoCatalog.presets.forEach { preset ->
                        FilterChip(
                            selected = customPhotoKey == preset.key,
                            onClick = { customPhotoKey = preset.key },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        category,
                        name,
                        desc,
                        priceText.toLongOrNull() ?: 0L,
                        customPhotoKey
                    )
                },
                enabled = name.isNotBlank() && (priceText.toLongOrNull() ?: 0L) > 0L
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
