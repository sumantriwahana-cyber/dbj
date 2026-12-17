package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AppPermission
import com.example.data.repository.RoomFirestoreSyncRepository
import com.example.ui.auth.signOut
import com.example.ui.viewmodel.RestaurantViewModel
import com.example.ui.viewmodel.UiState

private enum class MainTab(val label: String) {
    DASHBOARD("Dashboard"),
    ORDERS("Pesanan"),
    REPORTS("Laporan"),
    MENU("Menu"),
    CUSTOMERS("Pelanggan")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainFeatureScreen(
    currentUserId: String,
    displayName: String,
    email: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: RestaurantViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                RestaurantViewModel(
                    repository = RoomFirestoreSyncRepository(app),
                    currentUserId = currentUserId,
                    displayName = displayName,
                    email = email
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var showNewOrderDialog by remember { mutableStateOf(false) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var showAccessControlDialog by remember { mutableStateOf(false) }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val successData = (uiState as? UiState.Success)?.data
    val canCreateOrder = successData?.let { AppPermission.CREATE_ORDER in it.permissions } ?: false
    val canViewSalesReport = successData?.let { AppPermission.VIEW_SALES_REPORT in it.permissions } ?: false

    LaunchedEffect(canViewSalesReport, activeTab) {
        if (activeTab == MainTab.REPORTS && !canViewSalesReport) {
            activeTab = MainTab.DASHBOARD
        }
    }

    val visibleTabs = remember(canViewSalesReport) {
        if (canViewSalesReport) {
            MainTab.entries
        } else {
            MainTab.entries.filter { it != MainTab.REPORTS }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            TopAppBar(
                title = { Text(activeTab.label, style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    IconButton(
                        onClick = { showAccessControlDialog = true },
                        modifier = Modifier.testTag("access_control_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = "Hak Akses & Peran"
                        )
                    }
                    IconButton(
                        onClick = { signOut(credentialManager, scope) },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Keluar"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (canCreateOrder && (activeTab == MainTab.DASHBOARD || activeTab == MainTab.ORDERS)) {
                FloatingActionButton(
                    onClick = { showNewOrderDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_new_order")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Pesanan Baru")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                visibleTabs.forEach { tab ->
                    val icon = when (tab) {
                        MainTab.DASHBOARD -> Icons.Filled.Dashboard
                        MainTab.ORDERS -> Icons.Filled.ReceiptLong
                        MainTab.REPORTS -> Icons.Filled.BarChart
                        MainTab.MENU -> Icons.Filled.RestaurantMenu
                        MainTab.CUSTOMERS -> Icons.Filled.People
                    }
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        when (val state = uiState) {
            UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            is UiState.Success -> {
                val data = state.data
                when (activeTab) {
                    MainTab.DASHBOARD -> DashboardTab(
                        state = data,
                        onSyncNow = viewModel::syncNow,
                        onOpenNewOrder = { showNewOrderDialog = true },
                        onOpenOrders = { activeTab = MainTab.ORDERS },
                        onOpenSalesReport = { activeTab = MainTab.REPORTS },
                        onOpenAccessControl = { showAccessControlDialog = true },
                        onResolveConflict = viewModel::resolveConflict,
                        modifier = Modifier.padding(innerPadding)
                    )
                    MainTab.ORDERS -> OrdersTab(
                        orders = data.orders,
                        customers = data.customers,
                        menuItems = data.menuItems,
                        settings = data.settings,
                        activeRole = data.activeRole,
                        permissions = data.permissions,
                        onAdvanceStatus = viewModel::advanceOrderStatus,
                        onCancelOrder = viewModel::cancelOrder,
                        onAddPayment = viewModel::addPayment,
                        onUpdateOrder = viewModel::updateOrder,
                        onOpenNewOrder = { showNewOrderDialog = true },
                        onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        modifier = Modifier.padding(innerPadding)
                    )
                    MainTab.REPORTS -> SalesReportTab(
                        orders = data.orders,
                        permissions = data.permissions,
                        modifier = Modifier.padding(innerPadding)
                    )
                    MainTab.MENU -> MenuTab(
                        menuItems = data.menuItems,
                        permissions = data.permissions,
                        onToggleAvailability = viewModel::toggleMenuAvailability,
                        onUpsertMenuItem = viewModel::upsertMenuItem,
                        onDeleteMenuItem = viewModel::deleteMenuItem,
                        modifier = Modifier.padding(innerPadding)
                    )
                    MainTab.CUSTOMERS -> CustomersTab(
                        customers = data.customers,
                        permissions = data.permissions,
                        onUpsertCustomer = viewModel::upsertCustomer,
                        onDeleteCustomer = viewModel::deleteCustomer,
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                if (showNewOrderDialog) {
                    OrderFormDialog(
                        customers = data.customers,
                        menuItems = data.menuItems,
                        canCreateCustomer = AppPermission.EDIT_CUSTOMER in data.permissions,
                        onDismiss = { showNewOrderDialog = false },
                        onSubmit = { customerId, orderType, addr, scheduledMs, items, disc, fee, dp, notes ->
                            viewModel.createQuickOrder(
                                customerId = customerId,
                                orderType = orderType,
                                deliveryAddress = addr,
                                scheduledDateTimeEpochMs = scheduledMs,
                                items = items,
                                discountRupiah = disc,
                                deliveryFeeRupiah = fee,
                                initialDpRupiah = dp,
                                notes = notes
                            )
                            showNewOrderDialog = false
                        },
                        onQuickCreateCustomer = {
                            showNewOrderDialog = false
                            showAddCustomerDialog = true
                        }
                    )
                }

                if (showAddCustomerDialog) {
                    AddOrEditCustomerDialog(
                        onDismiss = { showAddCustomerDialog = false },
                        onConfirm = { name, wa, addr, notes ->
                            viewModel.upsertCustomer(null, name, wa, addr, notes)
                            showAddCustomerDialog = false
                        }
                    )
                }

                if (showAccessControlDialog) {
                    AccessControlDialog(
                        state = data,
                        onDismiss = { showAccessControlDialog = false },
                        onSwitchRole = viewModel::switchOperatorRole,
                        onUpsertStaffMember = viewModel::upsertStaffMember
                    )
                }
            }
        }
    }
}
