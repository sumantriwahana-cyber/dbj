package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPermission
import com.example.data.local.AppSettingsEntity
import com.example.data.local.ConflictResolutionChoice
import com.example.data.local.CustomerEntity
import com.example.data.local.MenuItemWithVariants
import com.example.data.local.OrderEntity
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.OrderWithDetails
import com.example.data.local.PaymentType
import com.example.data.local.ReminderEntity
import com.example.data.local.RolePermissionPolicy
import com.example.data.local.StaffMemberEntity
import com.example.data.local.UserRole
import com.example.data.repository.OrderDraftItem
import com.example.data.repository.RoomFirestoreSyncRepository
import com.example.data.repository.SyncStateUi
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RestaurantDashboardState(
    val orders: List<OrderWithDetails> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val menuItems: List<MenuItemWithVariants> = emptyList(),
    val scheduledReminders: List<ReminderEntity> = emptyList(),
    val staffMembers: List<StaffMemberEntity> = emptyList(),
    val pendingOutboxCount: Int = 0,
    val conflictedOrders: List<OrderEntity> = emptyList(),
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val syncState: SyncStateUi = SyncStateUi.Idle,
    val activeRole: UserRole = UserRole.OWNER,
    val permissions: Set<AppPermission> = RolePermissionPolicy.permissionsFor(UserRole.OWNER),
    val isAccountOwner: Boolean = false
)

class RestaurantViewModel(
    private val repository: RoomFirestoreSyncRepository,
    private val currentUserId: String,
    private val displayName: String,
    private val email: String?
) : ViewModel() {

    private val isAccountOwner = email.equals("sumantri.wahana@gmail.com", ignoreCase = true)

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _cloudRole = MutableStateFlow(
        if (isAccountOwner) UserRole.OWNER else UserRole.STAF_DAPUR
    )

    private val baseDataFlow = combine(
        repository.observeOrdersWithDetails(),
        repository.observeCustomers(),
        repository.observeMenuWithVariants(),
        repository.observeScheduledReminders(),
        repository.observePendingOutboxCount()
    ) { orders, customers, menuItems, reminders, pendingCount ->
        BaseDataTuple(orders, customers, menuItems, reminders, pendingCount)
    }

    private val governanceFlow = combine(
        repository.observeConflictedOrders(),
        repository.observeSettings(),
        repository.observeStaffMembers(),
        repository.syncState,
        _cloudRole
    ) { conflicts, settings, staffMembers, syncState, cloudRole ->
        GovernanceTuple(conflicts, settings ?: AppSettingsEntity(), staffMembers, syncState, cloudRole)
    }

    val uiState: StateFlow<UiState<RestaurantDashboardState>> = combine(
        baseDataFlow,
        governanceFlow
    ) { base, gov ->
        val effectiveRole = if (isAccountOwner) gov.settings.activeRole else gov.cloudRole
        UiState.Success(
            RestaurantDashboardState(
                orders = base.orders,
                customers = base.customers,
                menuItems = base.menuItems,
                scheduledReminders = base.reminders,
                staffMembers = gov.staffMembers,
                pendingOutboxCount = base.pendingCount,
                conflictedOrders = gov.conflicts,
                settings = gov.settings,
                syncState = gov.syncState,
                activeRole = effectiveRole,
                permissions = RolePermissionPolicy.permissionsFor(effectiveRole),
                isAccountOwner = isAccountOwner
            )
        ) as UiState<RestaurantDashboardState>
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing restaurant state", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    private val currentEffectiveRole: UserRole
        get() = (uiState.value as? UiState.Success)?.data?.activeRole ?: _cloudRole.value

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            if (currentUserId.isNotBlank()) {
                val role = repository.ensureUserProfile(displayName, email)
                _cloudRole.value = role
                repository.syncAll(currentUserId)
            }
        }
        if (currentUserId.isNotBlank()) {
            viewModelScope.launch {
                try {
                    repository.startRealtimeSync(currentUserId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Realtime sync paused: ${e.message}")
                }
            }
        }
    }

    fun switchOperatorRole(newRole: UserRole) {
        if (!isAccountOwner && !RolePermissionPolicy.hasPermission(currentEffectiveRole, AppPermission.MANAGE_ACCESS_ROLES)) {
            _bannerMessage.value = "Hanya Owner yang dapat mengganti level akses aktif."
            return
        }
        viewModelScope.launch {
            repository.setActiveOperatorRole(newRole)
                .onSuccess { _bannerMessage.value = "Level akses aktif: ${newRole.label}" }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun upsertStaffMember(
        cloudId: String?,
        fullName: String,
        staffEmail: String,
        assignedRole: UserRole,
        active: Boolean
    ) {
        viewModelScope.launch {
            repository.upsertStaffMemberOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                cloudId = cloudId,
                fullName = fullName,
                email = staffEmail,
                assignedRole = assignedRole,
                active = active
            ).onSuccess {
                _bannerMessage.value = "Hak akses ${it.fullName} (${it.role.label}) disimpan"
                repository.syncAll(currentUserId)
            }.onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun syncNow() {
        if (currentUserId.isBlank()) return
        viewModelScope.launch {
            val res = repository.syncAll(currentUserId)
            _bannerMessage.value = res.fold(
                onSuccess = { summary ->
                    if (summary.conflictCount > 0) {
                        "Sinkronisasi selesai (${summary.conflictCount} konflik perlu ditinjau)"
                    } else {
                        "Sinkronisasi berhasil: ${summary.pushedCount} dikirim, ${summary.pulledOrders} pesanan diperbarui"
                    }
                },
                onFailure = { "Mode offline: perubahan tersimpan di antrean Room (${it.localizedMessage})" }
            )
        }
    }

    fun createQuickOrder(
        customerId: Long,
        orderType: OrderType,
        deliveryAddress: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discountRupiah: Long,
        deliveryFeeRupiah: Long,
        initialDpRupiah: Long,
        notes: String
    ) {
        viewModelScope.launch {
            val res = repository.createOrderOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                customerId = customerId,
                orderType = orderType,
                deliveryAddress = deliveryAddress,
                scheduledDateTimeEpochMs = scheduledDateTimeEpochMs,
                items = items,
                discountRupiah = discountRupiah,
                deliveryFeeRupiah = deliveryFeeRupiah,
                initialDpRupiah = initialDpRupiah,
                notes = notes
            )
            res.onSuccess { (order, lessThanHourWarning) ->
                _bannerMessage.value = if (lessThanHourWarning) {
                    "Pesanan ${order.orderNumber} tersimpan. Jadwal < 1 jam (pengingat dilewati)."
                } else {
                    "Pesanan ${order.orderNumber} tersimpan lokal & masuk antrean sync."
                }
                repository.syncAll(currentUserId)
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Gagal membuat pesanan"
            }
        }
    }

    fun updateOrder(
        orderCloudId: String,
        customerId: Long,
        orderType: OrderType,
        deliveryAddress: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discountRupiah: Long,
        deliveryFeeRupiah: Long,
        notes: String
    ) {
        viewModelScope.launch {
            val res = repository.updateOrderOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                orderCloudId = orderCloudId,
                customerId = customerId,
                orderType = orderType,
                deliveryAddress = deliveryAddress,
                scheduledDateTimeEpochMs = scheduledDateTimeEpochMs,
                items = items,
                discountRupiah = discountRupiah,
                deliveryFeeRupiah = deliveryFeeRupiah,
                notes = notes
            )
            res.onSuccess { (order, lessThanHourWarning) ->
                _bannerMessage.value = if (lessThanHourWarning) {
                    "Pesanan ${order.orderNumber} diperbarui. Jadwal < 1 jam (pengingat dilewati)."
                } else {
                    "Pesanan ${order.orderNumber} berhasil diperbarui."
                }
                repository.syncAll(currentUserId)
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Gagal memperbarui pesanan"
            }
        }
    }

    fun advanceOrderStatus(orderCloudId: String, currentStatus: OrderStatus, orderType: OrderType) {
        val role = currentEffectiveRole
        val next = RolePermissionPolicy.nextOrderStatus(role, currentStatus, orderType)
        if (next == null) {
            _bannerMessage.value = "${role.label} tidak memiliki izin melanjutkan status ${currentStatus.label}."
            return
        }
        viewModelScope.launch {
            repository.updateOrderStatusOfflineFirst(currentUserId, role, orderCloudId, next)
                .onSuccess {
                    _bannerMessage.value = "Status diubah ke ${next.label}"
                    repository.syncAll(currentUserId)
                }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun cancelOrder(orderCloudId: String) {
        viewModelScope.launch {
            repository.updateOrderStatusOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                orderCloudId = orderCloudId,
                newStatus = OrderStatus.CANCELLED
            ).onSuccess {
                _bannerMessage.value = "Pesanan dibatalkan & pengingat dihentikan"
                repository.syncAll(currentUserId)
            }.onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun addPayment(orderCloudId: String, amountRupiah: Long, type: PaymentType, notes: String) {
        viewModelScope.launch {
            repository.addPaymentOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                orderCloudId = orderCloudId,
                amountRupiah = amountRupiah,
                paymentType = type,
                notes = notes
            ).onSuccess {
                _bannerMessage.value = "Pembayaran Rp$amountRupiah tercatat di ledger"
                repository.syncAll(currentUserId)
            }.onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun resolveConflict(orderCloudId: String, choice: ConflictResolutionChoice) {
        viewModelScope.launch {
            repository.resolveOrderConflict(currentUserId, currentEffectiveRole, orderCloudId, choice)
                .onSuccess { _bannerMessage.value = "Konflik pesanan berhasil diselesaikan" }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun upsertCustomer(
        cloudId: String?,
        fullName: String,
        whatsapp: String,
        address: String,
        notes: String
    ) {
        viewModelScope.launch {
            repository.upsertCustomerOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                cloudId = cloudId,
                fullName = fullName,
                whatsappNumber = whatsapp,
                address = address,
                notes = notes
            ).onSuccess {
                _bannerMessage.value = "Data pelanggan ${it.fullName} tersimpan"
                repository.syncAll(currentUserId)
            }.onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteCustomer(customerCloudId: String) {
        viewModelScope.launch {
            repository.deleteCustomerOfflineFirst(currentUserId, currentEffectiveRole, customerCloudId)
                .onSuccess {
                    _bannerMessage.value = "Pelanggan dihapus"
                    repository.syncAll(currentUserId)
                }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun toggleMenuAvailability(menuCloudId: String, available: Boolean) {
        viewModelScope.launch {
            repository.toggleMenuAvailability(currentUserId, currentEffectiveRole, menuCloudId, available)
                .onSuccess { repository.syncAll(currentUserId) }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun upsertMenuItem(
        cloudId: String?,
        categoryName: String,
        name: String,
        description: String,
        priceRupiah: Long,
        photoKey: String? = null
    ) {
        viewModelScope.launch {
            repository.upsertMenuItemOfflineFirst(
                uid = currentUserId,
                actorRole = currentEffectiveRole,
                cloudId = cloudId,
                categoryName = categoryName,
                name = name,
                description = description,
                priceRupiah = priceRupiah,
                variants = emptyList(),
                photoKey = photoKey
            ).onSuccess {
                val action = if (cloudId == null) "ditambahkan" else "diperbarui"
                _bannerMessage.value = "Menu ${it.name} $action"
                repository.syncAll(currentUserId)
            }.onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun deleteMenuItem(menuCloudId: String) {
        viewModelScope.launch {
            repository.deleteMenuItemOfflineFirst(currentUserId, currentEffectiveRole, menuCloudId)
                .onSuccess {
                    _bannerMessage.value = "Menu dihapus"
                    repository.syncAll(currentUserId)
                }
                .onFailure { _bannerMessage.value = it.localizedMessage }
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    private data class BaseDataTuple(
        val orders: List<OrderWithDetails>,
        val customers: List<CustomerEntity>,
        val menuItems: List<MenuItemWithVariants>,
        val reminders: List<ReminderEntity>,
        val pendingCount: Int
    )

    private data class GovernanceTuple(
        val conflicts: List<OrderEntity>,
        val settings: AppSettingsEntity,
        val staffMembers: List<StaffMemberEntity>,
        val syncState: SyncStateUi,
        val cloudRole: UserRole
    )

    private companion object {
        const val TAG = "RestaurantVM"
    }
}
