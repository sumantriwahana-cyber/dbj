package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AppPermission
import com.example.data.local.AppSettingsEntity
import com.example.data.local.ConflictResolutionChoice
import com.example.data.local.CustomerEntity
import com.example.data.local.DapurBumbuJawaDatabase
import com.example.data.local.MenuCategoryEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.MenuItemWithVariants
import com.example.data.local.MenuPhotoCatalog
import com.example.data.local.MenuVariantEntity
import com.example.data.local.OrderEntity
import com.example.data.local.OrderItemEntity
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.OrderWithDetails
import com.example.data.local.OutboxEntityType
import com.example.data.local.OutboxOperation
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.ReminderEntity
import com.example.data.local.RolePermissionPolicy
import com.example.data.local.StaffMemberEntity
import com.example.data.local.SyncOutboxEntity
import com.example.data.local.SyncStateEntity
import com.example.data.local.SyncStatus
import com.example.data.local.UserRole
import com.example.data.remote.FirestoreOrder
import com.example.data.remote.FirestorePayment
import com.example.data.remote.FirestoreStaffMember
import com.example.data.remote.FirestoreSyncDataSource
import com.example.data.remote.PushOutcome
import com.example.data.remote.toFirestoreModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class OrderDraftItem(
    val menuItemCloudId: String,
    val menuNameSnapshot: String,
    val variantNameSnapshot: String,
    val unitPriceSnapshotRupiah: Long,
    val quantity: Int,
    val specialNotes: String = ""
)

data class SyncSummary(
    val pushedCount: Int,
    val pulledOrders: Int,
    val pulledCustomers: Int,
    val pulledMenuItems: Int,
    val conflictCount: Int
)

sealed interface SyncStateUi {
    data object Idle : SyncStateUi
    data object Syncing : SyncStateUi
    data class Success(val summary: SyncSummary, val syncedAtMs: Long) : SyncStateUi
    data class Error(val message: String) : SyncStateUi
}

class RoomFirestoreSyncRepository(
    private val db: DapurBumbuJawaDatabase,
    private val remote: FirestoreSyncDataSource,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(
        db = DapurBumbuJawaDatabase.getInstance(context),
        remote = FirestoreSyncDataSource(context)
    )

    private val _syncState = MutableStateFlow<SyncStateUi>(SyncStateUi.Idle)
    val syncState: StateFlow<SyncStateUi> = _syncState.asStateFlow()

    fun observeOrdersWithDetails(): Flow<List<OrderWithDetails>> =
        db.orderDao().observeOrdersWithDetails()

    fun observeCustomers(): Flow<List<CustomerEntity>> =
        db.customerDao().observeActiveCustomers()

    fun observeMenuWithVariants(): Flow<List<MenuItemWithVariants>> =
        db.menuDao().observeMenuWithVariants()

    fun observeScheduledReminders(): Flow<List<ReminderEntity>> =
        db.reminderDao().observeScheduledReminders()

    fun observeSettings(): Flow<AppSettingsEntity?> =
        db.appSettingsDao().observeSettings()

    fun observeStaffMembers(): Flow<List<StaffMemberEntity>> =
        db.staffMemberDao().observeAll()

    fun observePendingOutboxCount(): Flow<Int> =
        db.syncOutboxDao().observePendingCount()

    fun observeConflictedOrders(): Flow<List<OrderEntity>> =
        db.orderDao().observeConflictedOrders()

    suspend fun ensureSeeded() {
        DapurBumbuJawaDatabase.seedInitialData(db)
    }

    suspend fun ensureUserProfile(displayName: String, email: String?): UserRole {
        val result = remote.ensureUserProfile(displayName, email)
        val cloudRole = UserRole.fromRaw(result.getOrNull()?.role)
        val existing = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
        val resolvedRole = if (email.equals("sumantri.wahana@gmail.com", ignoreCase = true)) {
            existing.activeRole
        } else {
            cloudRole
        }
        db.appSettingsDao().upsert(existing.copy(activeRole = resolvedRole))
        return resolvedRole
    }

    suspend fun setActiveOperatorRole(newRole: UserRole): Result<Unit> = runCatching {
        val existing = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
        db.appSettingsDao().upsert(
            existing.copy(
                activeRole = newRole,
                version = existing.version + 1L,
                updatedAtEpochMs = nowProvider()
            )
        )
    }

    suspend fun upsertStaffMemberOfflineFirst(
        uid: String,
        actorRole: UserRole,
        cloudId: String?,
        fullName: String,
        email: String,
        assignedRole: UserRole,
        active: Boolean
    ): Result<StaffMemberEntity> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.MANAGE_ACCESS_ROLES)
        if (actorRole != UserRole.OWNER && assignedRole == UserRole.OWNER) {
            throw SecurityException("Hanya Owner yang dapat menetapkan level Owner.")
        }
        require(fullName.isNotBlank()) { "Nama anggota wajib diisi." }

        val now = nowProvider()
        db.withTransaction {
            val existing = cloudId?.let { db.staffMemberDao().getByCloudId(it) }
            val entity = StaffMemberEntity(
                staffId = existing?.staffId ?: 0L,
                cloudId = existing?.cloudId ?: UUID.randomUUID().toString(),
                userId = uid,
                fullName = fullName.trim(),
                email = email.trim(),
                role = assignedRole,
                active = active,
                version = (existing?.version ?: 0L) + 1L,
                syncStatus = if (existing == null) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = now
            )
            val id = db.staffMemberDao().upsert(entity)
            val saved = entity.copy(staffId = existing?.staffId ?: id)

            enqueueOutbox(
                entityType = OutboxEntityType.STAFF_MEMBER,
                cloudId = saved.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = existing?.version ?: 0L,
                payloadJson = JSONObject().put("role", assignedRole.name).toString(),
                now = now
            )
            saved
        }
    }

    suspend fun upsertCustomerOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        cloudId: String? = null,
        fullName: String,
        whatsappNumber: String,
        address: String,
        notes: String
    ): Result<CustomerEntity> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.EDIT_CUSTOMER)

        val trimmedName = fullName.trim()
        require(trimmedName.isNotEmpty()) { "Nama pelanggan tidak boleh kosong." }
        val normalized = SyncConflictResolver.normalizeWhatsapp(whatsappNumber)
        require(normalized.length >= 9) { "Nomor WhatsApp tidak valid." }

        val now = nowProvider()
        db.withTransaction {
            val existing = cloudId?.let { db.customerDao().getByCloudId(it) }
                ?: db.customerDao().getByNormalizedWhatsapp(normalized)
            val saved = if (existing == null) {
                val entity = CustomerEntity(
                    cloudId = cloudId ?: UUID.randomUUID().toString(),
                    userId = uid,
                    fullName = trimmedName,
                    whatsappNumber = whatsappNumber.trim(),
                    normalizedWhatsapp = normalized,
                    address = address.trim(),
                    notes = notes.trim(),
                    firstOrderAtEpochMs = now,
                    version = 1L,
                    syncStatus = SyncStatus.PENDING_CREATE,
                    updatedAtEpochMs = now
                )
                val id = db.customerDao().insert(entity)
                entity.copy(customerId = id)
            } else {
                val updated = existing.copy(
                    userId = uid,
                    fullName = trimmedName,
                    whatsappNumber = whatsappNumber.trim(),
                    normalizedWhatsapp = normalized,
                    address = address.trim(),
                    notes = notes.trim(),
                    version = existing.version + 1L,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    updatedAtEpochMs = now
                )
                db.customerDao().update(updated)
                updated
            }

            enqueueOutbox(
                entityType = OutboxEntityType.CUSTOMER,
                cloudId = saved.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = (saved.version - 1L).coerceAtLeast(0L),
                payloadJson = JSONObject().put("cloudId", saved.cloudId).toString(),
                now = now
            )
            saved
        }
    }

    suspend fun deleteCustomerOfflineFirst(
        uid: String,
        actorRole: UserRole,
        customerCloudId: String
    ): Result<Unit> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.EDIT_CUSTOMER)
        val now = nowProvider()
        db.withTransaction {
            val existing = db.customerDao().getByCloudId(customerCloudId)
                ?: throw IllegalArgumentException("Pelanggan tidak ditemukan.")
            val tombstoned = existing.copy(
                userId = uid,
                deletedAtEpochMs = now,
                version = existing.version + 1L,
                syncStatus = SyncStatus.PENDING_DELETE,
                updatedAtEpochMs = now
            )
            db.customerDao().update(tombstoned)
            enqueueOutbox(
                entityType = OutboxEntityType.CUSTOMER,
                cloudId = existing.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = existing.version,
                payloadJson = JSONObject().put("deletedAtEpochMs", now).toString(),
                now = now
            )
        }
    }

    suspend fun toggleMenuAvailability(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        menuCloudId: String,
        available: Boolean
    ): Result<Unit> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.TOGGLE_MENU_STOCK)
        val now = nowProvider()
        db.withTransaction {
            val item = db.menuDao().getItemByCloudId(menuCloudId)
                ?: throw IllegalArgumentException("Menu tidak ditemukan.")
            val updated = item.copy(
                userId = uid,
                available = available,
                version = item.version + 1L,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = now
            )
            db.menuDao().updateMenuItem(updated)
            enqueueOutbox(
                entityType = OutboxEntityType.MENU_ITEM,
                cloudId = updated.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = item.version,
                payloadJson = JSONObject().put("available", available).toString(),
                now = now
            )
        }
    }

    suspend fun upsertMenuItemOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        cloudId: String?,
        categoryName: String,
        name: String,
        description: String,
        priceRupiah: Long,
        variants: List<Triple<String, String, Long>>,
        photoKey: String? = null
    ): Result<MenuItemEntity> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.EDIT_MENU)
        require(name.isNotBlank()) { "Nama menu wajib diisi." }
        require(priceRupiah >= 0L) { "Harga tidak valid." }

        val now = nowProvider()
        db.withTransaction {
            val categories = db.menuDao().getAllCategories()
            val cat = categories.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }
                ?: MenuCategoryEntity(
                    cloudId = "cat_${categoryName.lowercase().replace(" ", "_")}",
                    name = categoryName,
                    sortOrder = categories.size + 1
                ).let { newCat ->
                    val cid = db.menuDao().insertCategory(newCat)
                    newCat.copy(categoryId = cid)
                }

            val existing = cloudId?.let { db.menuDao().getItemByCloudId(it) }
            val resolvedPhotoKey = MenuPhotoCatalog.resolveEffectiveKey(
                photoKey = photoKey ?: existing?.photoKey.orEmpty(),
                menuName = name,
                categoryName = cat.name
            )
            val saved = if (existing == null) {
                val entity = MenuItemEntity(
                    cloudId = cloudId ?: UUID.randomUUID().toString(),
                    userId = uid,
                    categoryId = cat.categoryId,
                    categoryName = cat.name,
                    name = name.trim(),
                    description = description.trim(),
                    priceRupiah = priceRupiah,
                    photoKey = resolvedPhotoKey,
                    available = true,
                    version = 1L,
                    syncStatus = SyncStatus.PENDING_CREATE,
                    updatedAtEpochMs = now
                )
                val id = db.menuDao().insertMenuItem(entity)
                entity.copy(menuItemId = id)
            } else {
                val updated = existing.copy(
                    userId = uid,
                    categoryId = cat.categoryId,
                    categoryName = cat.name,
                    name = name.trim(),
                    description = description.trim(),
                    priceRupiah = priceRupiah,
                    photoKey = resolvedPhotoKey,
                    version = existing.version + 1L,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    updatedAtEpochMs = now
                )
                db.menuDao().updateMenuItem(updated)
                updated
            }

            if (variants.isNotEmpty()) {
                db.menuDao().deleteVariantsForItem(saved.menuItemId)
                db.menuDao().insertVariants(
                    variants.map { (vName, vSize, vDelta) ->
                        MenuVariantEntity(
                            menuItemId = saved.menuItemId,
                            name = vName,
                            sizeLabel = vSize,
                            priceDeltaRupiah = vDelta
                        )
                    }
                )
            }

            enqueueOutbox(
                entityType = OutboxEntityType.MENU_ITEM,
                cloudId = saved.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = (saved.version - 1L).coerceAtLeast(0L),
                payloadJson = JSONObject().put("cloudId", saved.cloudId).toString(),
                now = now
            )
            saved
        }
    }

    suspend fun deleteMenuItemOfflineFirst(
        uid: String,
        actorRole: UserRole,
        menuCloudId: String
    ): Result<Unit> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.EDIT_MENU)
        val now = nowProvider()
        db.withTransaction {
            val existing = db.menuDao().getItemByCloudId(menuCloudId)
                ?: throw IllegalArgumentException("Menu tidak ditemukan.")
            val tombstoned = existing.copy(
                userId = uid,
                deletedAtEpochMs = now,
                version = existing.version + 1L,
                syncStatus = SyncStatus.PENDING_DELETE,
                updatedAtEpochMs = now
            )
            db.menuDao().updateMenuItem(tombstoned)
            enqueueOutbox(
                entityType = OutboxEntityType.MENU_ITEM,
                cloudId = existing.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = existing.version,
                payloadJson = JSONObject().put("deletedAtEpochMs", now).toString(),
                now = now
            )
        }
    }

    suspend fun createOrderOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        customerId: Long,
        orderType: OrderType,
        deliveryAddress: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discountRupiah: Long,
        deliveryFeeRupiah: Long,
        initialDpRupiah: Long,
        notes: String
    ): Result<Pair<OrderEntity, Boolean>> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.CREATE_ORDER)
        require(items.isNotEmpty()) { "Pilih minimal 1 menu." }
        val now = nowProvider()

        db.withTransaction {
            val customer = db.customerDao().getById(customerId)
                ?: throw IllegalArgumentException("Pelanggan tidak ditemukan.")
            val settings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()

            val subtotal = items.sumOf { it.unitPriceSnapshotRupiah * it.quantity.toLong() }
            val total = (subtotal + deliveryFeeRupiah - discountRupiah).coerceAtLeast(0L)
            val paid = initialDpRupiah.coerceIn(0L, total)
            val remaining = (total - paid).coerceAtLeast(0L)
            val paymentStatus = when {
                paid <= 0L -> PaymentStatus.UNPAID
                paid >= total -> PaymentStatus.PAID
                else -> PaymentStatus.DP
            }

            val datePrefix = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
                timeZone = SyncConflictResolver.WIB_TIME_ZONE
            }.format(Date(now))
            val orderNumber = "DBJ-$datePrefix-${(now % 10000L).toString().padStart(4, '0')}"

            val orderCloudId = UUID.randomUUID().toString()
            val newOrder = OrderEntity(
                cloudId = orderCloudId,
                userId = uid,
                orderNumber = orderNumber,
                customerId = customer.customerId,
                customerCloudId = customer.cloudId,
                customerNameSnapshot = customer.fullName,
                customerWhatsappSnapshot = customer.whatsappNumber,
                orderCreatedAtEpochMs = now,
                scheduledDateTimeEpochMs = scheduledDateTimeEpochMs,
                orderType = orderType,
                deliveryAddress = if (orderType == OrderType.DELIVERY) deliveryAddress.trim() else settings.address,
                notes = notes.trim(),
                subtotalRupiah = subtotal,
                discountRupiah = discountRupiah,
                deliveryFeeRupiah = deliveryFeeRupiah,
                totalRupiah = total,
                paidAmountRupiah = paid,
                remainingAmountRupiah = remaining,
                orderStatus = OrderStatus.CONFIRMED,
                paymentStatus = paymentStatus,
                scheduleVersion = 1,
                version = 1L,
                syncStatus = SyncStatus.PENDING_CREATE,
                updatedAtEpochMs = now
            )

            val insertedOrderId = db.orderDao().insertOrder(newOrder)
            val persistedOrder = newOrder.copy(orderId = insertedOrderId)

            val orderItems = items.map { draft ->
                OrderItemEntity(
                    orderId = insertedOrderId,
                    menuItemCloudId = draft.menuItemCloudId,
                    menuNameSnapshot = draft.menuNameSnapshot,
                    variantNameSnapshot = draft.variantNameSnapshot,
                    unitPriceSnapshotRupiah = draft.unitPriceSnapshotRupiah,
                    quantity = draft.quantity,
                    subtotalRupiah = draft.unitPriceSnapshotRupiah * draft.quantity.toLong(),
                    specialNotes = draft.specialNotes
                )
            }
            db.orderDao().insertOrderItems(orderItems)
            db.customerDao().incrementTransactions(customer.customerId, 1L)

            if (paid > 0L) {
                val payType = if (paid >= total) PaymentType.FULL else PaymentType.DP
                val payment = PaymentEntity(
                    userId = uid,
                    orderId = insertedOrderId,
                    orderCloudId = orderCloudId,
                    amountRupiah = paid,
                    paymentType = payType,
                    notes = if (payType == PaymentType.FULL) "Pembayaran Lunas Awal" else "DP Pesanan",
                    paidAtEpochMs = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                db.paymentDao().insert(payment)
                enqueueOutbox(
                    entityType = OutboxEntityType.PAYMENT,
                    cloudId = payment.cloudId,
                    operation = OutboxOperation.UPSERT,
                    baseVersion = 0L,
                    payloadJson = JSONObject().put("orderCloudId", orderCloudId).toString(),
                    now = now
                )
            }

            val reminderCalc = SyncConflictResolver.calculateRemindersForOrder(
                order = persistedOrder,
                nowEpochMs = now,
                reminder24hEnabled = settings.reminder24hEnabled,
                reminder1hEnabled = settings.reminder1hEnabled
            )
            if (reminderCalc.reminders.isNotEmpty()) {
                db.reminderDao().insertAll(reminderCalc.reminders)
            }

            enqueueOutbox(
                entityType = OutboxEntityType.ORDER,
                cloudId = orderCloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = 0L,
                payloadJson = JSONObject().put("orderNumber", orderNumber).toString(),
                now = now
            )

            persistedOrder to reminderCalc.scheduleLessThanOneHourWarning
        }
    }

    suspend fun updateOrderOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        orderCloudId: String,
        customerId: Long,
        orderType: OrderType,
        deliveryAddress: String,
        scheduledDateTimeEpochMs: Long,
        items: List<OrderDraftItem>,
        discountRupiah: Long,
        deliveryFeeRupiah: Long,
        notes: String
    ): Result<Pair<OrderEntity, Boolean>> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.EDIT_ORDER)
        require(items.isNotEmpty()) { "Pilih minimal 1 menu." }
        val now = nowProvider()

        db.withTransaction {
            val existing = db.orderDao().getOrderByCloudId(orderCloudId)
                ?: throw IllegalArgumentException("Pesanan tidak ditemukan.")
            require(!existing.orderStatus.isTerminal) {
                "Pesanan dengan status ${existing.orderStatus.label} tidak dapat diedit."
            }

            val customer = db.customerDao().getById(customerId)
                ?: throw IllegalArgumentException("Pelanggan tidak ditemukan.")
            val settings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()

            val safeDiscount = discountRupiah.coerceAtLeast(0L)
            val safeFee = if (orderType == OrderType.DELIVERY) deliveryFeeRupiah.coerceAtLeast(0L) else 0L
            val subtotal = items.sumOf { it.unitPriceSnapshotRupiah * it.quantity.toLong() }
            val total = (subtotal + safeFee - safeDiscount).coerceAtLeast(0L)

            val existingPayments = db.paymentDao().getPaymentsForOrder(existing.orderId)
            val (paidAmount, payStatus) = if (existingPayments.isNotEmpty()) {
                SyncConflictResolver.derivePaymentTotals(total, existingPayments)
            } else {
                val clamped = existing.paidAmountRupiah.coerceAtLeast(0L)
                val status = when {
                    clamped <= 0L -> PaymentStatus.UNPAID
                    total > 0L && clamped >= total -> PaymentStatus.PAID
                    else -> PaymentStatus.DP
                }
                clamped to status
            }
            val remaining = (total - paidAmount).coerceAtLeast(0L)

            val scheduleChanged = existing.scheduledDateTimeEpochMs != scheduledDateTimeEpochMs
            val nextScheduleVersion = if (scheduleChanged) existing.scheduleVersion + 1 else existing.scheduleVersion

            val updatedOrder = existing.copy(
                userId = existing.userId.ifBlank { uid },
                customerId = customer.customerId,
                customerCloudId = customer.cloudId,
                customerNameSnapshot = customer.fullName,
                customerWhatsappSnapshot = customer.whatsappNumber,
                scheduledDateTimeEpochMs = scheduledDateTimeEpochMs,
                orderType = orderType,
                deliveryAddress = if (orderType == OrderType.DELIVERY) deliveryAddress.trim() else settings.address,
                notes = notes.trim(),
                subtotalRupiah = subtotal,
                discountRupiah = safeDiscount,
                deliveryFeeRupiah = safeFee,
                totalRupiah = total,
                paidAmountRupiah = paidAmount,
                remainingAmountRupiah = remaining,
                paymentStatus = payStatus,
                scheduleVersion = nextScheduleVersion,
                version = existing.version + 1L,
                syncStatus = if (existing.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                },
                updatedAtEpochMs = now,
                conflictServerJson = null
            )

            db.orderDao().updateOrder(updatedOrder)
            db.orderDao().deleteOrderItems(existing.orderId)
            val newItems = items.map { draft ->
                OrderItemEntity(
                    orderId = existing.orderId,
                    menuItemCloudId = draft.menuItemCloudId,
                    menuNameSnapshot = draft.menuNameSnapshot,
                    variantNameSnapshot = draft.variantNameSnapshot,
                    unitPriceSnapshotRupiah = draft.unitPriceSnapshotRupiah,
                    quantity = draft.quantity,
                    subtotalRupiah = draft.unitPriceSnapshotRupiah * draft.quantity.toLong(),
                    specialNotes = draft.specialNotes
                )
            }
            db.orderDao().insertOrderItems(newItems)

            var lessThanOneHourWarning = false
            if (scheduleChanged) {
                db.reminderDao().cancelScheduledForOrder(existing.orderId)
                val reminderCalc = SyncConflictResolver.calculateRemindersForOrder(
                    order = updatedOrder,
                    nowEpochMs = now,
                    reminder24hEnabled = settings.reminder24hEnabled,
                    reminder1hEnabled = settings.reminder1hEnabled
                )
                if (reminderCalc.reminders.isNotEmpty()) {
                    db.reminderDao().insertAll(reminderCalc.reminders)
                }
                lessThanOneHourWarning = reminderCalc.scheduleLessThanOneHourWarning
            }

            enqueueOutbox(
                entityType = OutboxEntityType.ORDER,
                cloudId = existing.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = existing.version,
                payloadJson = JSONObject()
                    .put("orderNumber", existing.orderNumber)
                    .put("editedAtEpochMs", now)
                    .toString(),
                now = now
            )

            updatedOrder to lessThanOneHourWarning
        }
    }

    suspend fun updateOrderStatusOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        orderCloudId: String,
        newStatus: OrderStatus
    ): Result<Unit> = runCatching {
        val now = nowProvider()
        db.withTransaction {
            val order = db.orderDao().getOrderByCloudId(orderCloudId)
                ?: throw IllegalArgumentException("Pesanan tidak ditemukan.")
            if (newStatus == OrderStatus.CANCELLED) {
                RolePermissionPolicy.requirePermission(actorRole, AppPermission.CANCEL_ORDER)
            } else if (!RolePermissionPolicy.canAdvanceStatus(actorRole, order.orderStatus, order.orderType)) {
                throw SecurityException("${actorRole.label} tidak memiliki hak mengubah status dari ${order.orderStatus.label}.")
            }

            val updated = order.copy(
                userId = uid,
                orderStatus = newStatus,
                version = order.version + 1L,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = now
            )
            db.orderDao().updateOrder(updated)
            if (newStatus.isTerminal) {
                db.reminderDao().cancelScheduledForOrder(order.orderId)
            }
            enqueueOutbox(
                entityType = OutboxEntityType.ORDER,
                cloudId = order.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = order.version,
                payloadJson = JSONObject().put("orderStatus", newStatus.name).toString(),
                now = now
            )
        }
    }

    suspend fun rescheduleOrderOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        orderCloudId: String,
        newScheduledEpochMs: Long
    ): Result<Boolean> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.CREATE_ORDER)
        val now = nowProvider()
        db.withTransaction {
            val order = db.orderDao().getOrderByCloudId(orderCloudId)
                ?: throw IllegalArgumentException("Pesanan tidak ditemukan.")
            val settings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
            val updated = order.copy(
                userId = uid,
                scheduledDateTimeEpochMs = newScheduledEpochMs,
                scheduleVersion = order.scheduleVersion + 1,
                version = order.version + 1L,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = now
            )
            db.orderDao().updateOrder(updated)
            db.reminderDao().cancelScheduledForOrder(order.orderId)
            val calc = SyncConflictResolver.calculateRemindersForOrder(
                order = updated,
                nowEpochMs = now,
                reminder24hEnabled = settings.reminder24hEnabled,
                reminder1hEnabled = settings.reminder1hEnabled
            )
            if (calc.reminders.isNotEmpty()) {
                db.reminderDao().insertAll(calc.reminders)
            }
            enqueueOutbox(
                entityType = OutboxEntityType.ORDER,
                cloudId = order.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = order.version,
                payloadJson = JSONObject().put("scheduleVersion", updated.scheduleVersion).toString(),
                now = now
            )
            calc.scheduleLessThanOneHourWarning
        }
    }

    suspend fun addPaymentOfflineFirst(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        orderCloudId: String,
        amountRupiah: Long,
        paymentType: PaymentType,
        notes: String
    ): Result<Unit> = runCatching {
        if (paymentType == PaymentType.REFUND) {
            RolePermissionPolicy.requirePermission(actorRole, AppPermission.ISSUE_REFUND)
        } else {
            RolePermissionPolicy.requirePermission(actorRole, AppPermission.RECORD_PAYMENT)
        }
        require(amountRupiah > 0L) { "Nominal pembayaran harus lebih dari 0." }
        val now = nowProvider()
        db.withTransaction {
            val order = db.orderDao().getOrderByCloudId(orderCloudId)
                ?: throw IllegalArgumentException("Pesanan tidak ditemukan.")
            val payment = PaymentEntity(
                userId = uid,
                orderId = order.orderId,
                orderCloudId = order.cloudId,
                amountRupiah = amountRupiah,
                paymentType = paymentType,
                notes = notes.trim(),
                paidAtEpochMs = now,
                syncStatus = SyncStatus.PENDING_CREATE
            )
            db.paymentDao().insert(payment)

            val allPayments = db.paymentDao().getPaymentsForOrder(order.orderId)
            val (paidAmount, payStatus) = SyncConflictResolver.derivePaymentTotals(order.totalRupiah, allPayments)
            val remaining = (order.totalRupiah - paidAmount).coerceAtLeast(0L)

            val updatedOrder = order.copy(
                userId = uid,
                paidAmountRupiah = paidAmount,
                remainingAmountRupiah = remaining,
                paymentStatus = payStatus,
                version = order.version + 1L,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = now
            )
            db.orderDao().updateOrder(updatedOrder)

            enqueueOutbox(
                entityType = OutboxEntityType.PAYMENT,
                cloudId = payment.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = 0L,
                payloadJson = JSONObject().put("orderCloudId", order.cloudId).toString(),
                now = now
            )
            enqueueOutbox(
                entityType = OutboxEntityType.ORDER,
                cloudId = order.cloudId,
                operation = OutboxOperation.UPSERT,
                baseVersion = order.version,
                payloadJson = JSONObject().put("paidAmountRupiah", paidAmount).toString(),
                now = now
            )
        }
    }

    suspend fun syncAll(uid: String): Result<SyncSummary> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("Unauthenticated"))
        _syncState.value = SyncStateUi.Syncing
        return try {
            var pushedCount = 0
            val pendingEntries = db.syncOutboxDao().getAllPending()

            for (entry in pendingEntries) {
                when (entry.entityType) {
                    OutboxEntityType.CUSTOMER -> {
                        val local = db.customerDao().getByCloudId(entry.entityCloudId)
                        if (local == null) {
                            db.syncOutboxDao().deleteById(entry.outboxId)
                        } else {
                            val res = remote.pushCustomer(local.toFirestoreModel(uid))
                            if (res.isSuccess) {
                                db.customerDao().update(local.copy(syncStatus = SyncStatus.SYNCED))
                                db.syncOutboxDao().deleteById(entry.outboxId)
                                pushedCount++
                            } else {
                                db.syncOutboxDao().markRetry(entry.outboxId, res.exceptionOrNull()?.message ?: "Error")
                            }
                        }
                    }

                    OutboxEntityType.MENU_ITEM -> {
                        val local = db.menuDao().getItemByCloudId(entry.entityCloudId)
                        if (local == null) {
                            db.syncOutboxDao().deleteById(entry.outboxId)
                        } else {
                            val variants = db.menuDao().getVariantsForItem(local.menuItemId)
                            val res = remote.pushMenuItem(local.toFirestoreModel(uid, variants))
                            if (res.isSuccess) {
                                db.menuDao().updateMenuItem(local.copy(syncStatus = SyncStatus.SYNCED))
                                db.syncOutboxDao().deleteById(entry.outboxId)
                                pushedCount++
                            } else {
                                db.syncOutboxDao().markRetry(entry.outboxId, res.exceptionOrNull()?.message ?: "Error")
                            }
                        }
                    }

                    OutboxEntityType.ORDER -> {
                        val details = db.orderDao().getOrderWithDetailsByCloudId(entry.entityCloudId)
                        if (details == null) {
                            db.syncOutboxDao().deleteById(entry.outboxId)
                        } else {
                            val outcome = remote.pushOrderOptimistic(
                                order = details.order.toFirestoreModel(uid, details.items),
                                expectedBaseVersion = entry.baseVersion
                            )
                            when (outcome) {
                                PushOutcome.Synced -> {
                                    db.orderDao().updateOrder(
                                        details.order.copy(
                                            syncStatus = SyncStatus.SYNCED,
                                            conflictServerJson = null
                                        )
                                    )
                                    db.syncOutboxDao().deleteById(entry.outboxId)
                                    pushedCount++
                                }
                                is PushOutcome.Conflict -> {
                                    val serverJson = serializeRemoteOrder(outcome.remoteOrder)
                                    db.orderDao().updateOrder(
                                        details.order.copy(
                                            syncStatus = SyncStatus.CONFLICT,
                                            conflictServerJson = serverJson
                                        )
                                    )
                                    db.syncOutboxDao().deleteById(entry.outboxId)
                                }
                                is PushOutcome.Failure -> {
                                    db.syncOutboxDao().markRetry(
                                        entry.outboxId,
                                        outcome.error.message ?: "Push failed"
                                    )
                                }
                            }
                        }
                    }

                    OutboxEntityType.PAYMENT -> {
                        val local = db.paymentDao().getByCloudId(entry.entityCloudId)
                        if (local == null) {
                            db.syncOutboxDao().deleteById(entry.outboxId)
                        } else {
                            val res = remote.pushPayment(local.toFirestoreModel(uid))
                            if (res.isSuccess) {
                                db.paymentDao().insert(local.copy(syncStatus = SyncStatus.SYNCED))
                                db.syncOutboxDao().deleteById(entry.outboxId)
                                pushedCount++
                            } else {
                                db.syncOutboxDao().markRetry(entry.outboxId, res.exceptionOrNull()?.message ?: "Error")
                            }
                        }
                    }

                    OutboxEntityType.APP_SETTINGS -> {
                        val settings = db.appSettingsDao().getSettings()
                        if (settings != null) {
                            val res = remote.pushAppSettings(settings.toFirestoreModel(uid))
                            if (res.isSuccess) {
                                db.appSettingsDao().upsert(settings.copy(syncStatus = SyncStatus.SYNCED))
                                db.syncOutboxDao().deleteById(entry.outboxId)
                                pushedCount++
                            }
                        }
                    }

                    OutboxEntityType.STAFF_MEMBER -> {
                        val staff = db.staffMemberDao().getByCloudId(entry.entityCloudId)
                        if (staff == null) {
                            db.syncOutboxDao().deleteById(entry.outboxId)
                        } else {
                            val res = remote.pushStaffMember(staff.toFirestoreModel(uid))
                            if (res.isSuccess) {
                                db.staffMemberDao().upsert(staff.copy(syncStatus = SyncStatus.SYNCED))
                                db.syncOutboxDao().deleteById(entry.outboxId)
                                pushedCount++
                            } else {
                                db.syncOutboxDao().markRetry(entry.outboxId, res.exceptionOrNull()?.message ?: "Error")
                            }
                        }
                    }
                }
            }

            val remoteCustomers = remote.fetchCustomers().getOrThrow()
            val remoteMenu = remote.fetchMenuItems().getOrThrow()
            val remoteOrders = remote.fetchOrders().getOrThrow()
            val remotePayments = remote.fetchPayments().getOrThrow()
            val remoteStaff = remote.fetchStaffMembers().getOrDefault(emptyList())

            val conflicts = mergePulledData(
                uid = uid,
                remoteCustomers = remoteCustomers,
                remoteMenu = remoteMenu,
                remoteOrders = remoteOrders,
                remotePayments = remotePayments,
                remoteStaff = remoteStaff
            )

            val now = nowProvider()
            db.syncStateDao().upsert(
                SyncStateEntity(
                    collectionKey = "all_$uid",
                    lastPulledEpochMs = now,
                    lastSyncedEpochMs = now
                )
            )

            val summary = SyncSummary(
                pushedCount = pushedCount,
                pulledOrders = remoteOrders.size,
                pulledCustomers = remoteCustomers.size,
                pulledMenuItems = remoteMenu.size,
                conflictCount = conflicts
            )
            _syncState.value = SyncStateUi.Success(summary, now)
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _syncState.value = SyncStateUi.Error(e.localizedMessage ?: "Sinkronisasi gagal")
            Result.failure(e)
        }
    }

    suspend fun startRealtimeSync(uid: String) {
        combine(
            remote.observeRemoteOrders(uid),
            remote.observeRemotePayments(uid)
        ) { remoteOrders, remotePayments ->
            remoteOrders to remotePayments
        }.collect { (remoteOrders, remotePayments) ->
            mergePulledData(
                uid = uid,
                remoteCustomers = emptyList(),
                remoteMenu = emptyList(),
                remoteOrders = remoteOrders,
                remotePayments = remotePayments,
                remoteStaff = emptyList()
            )
        }
    }

    suspend fun resolveOrderConflict(
        uid: String,
        actorRole: UserRole = UserRole.OWNER,
        orderCloudId: String,
        choice: ConflictResolutionChoice
    ): Result<Unit> = runCatching {
        RolePermissionPolicy.requirePermission(actorRole, AppPermission.RESOLVE_SYNC_CONFLICT)
        val now = nowProvider()
        val details = db.orderDao().getOrderWithDetailsByCloudId(orderCloudId)
            ?: throw IllegalArgumentException("Pesanan tidak ditemukan.")
        val remoteJson = details.order.conflictServerJson
            ?: throw IllegalStateException("Data konflik server tidak tersedia.")
        val serverOrder = deserializeRemoteOrder(remoteJson)

        when (choice) {
            ConflictResolutionChoice.KEEP_LOCAL -> {
                val updated = details.order.copy(
                    version = maxOf(details.order.version, serverOrder.version) + 1L,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    updatedAtEpochMs = now,
                    conflictServerJson = null
                )
                db.orderDao().updateOrder(updated)
                val outcome = remote.pushOrderOptimistic(
                    order = updated.toFirestoreModel(uid, details.items),
                    expectedBaseVersion = serverOrder.version,
                    forceOverwrite = true
                )
                if (outcome is PushOutcome.Synced) {
                    db.orderDao().updateOrder(updated.copy(syncStatus = SyncStatus.SYNCED))
                }
            }

            ConflictResolutionChoice.KEEP_SERVER -> {
                applyRemoteOrder(uid, serverOrder, now)
            }

            ConflictResolutionChoice.MERGE -> {
                val mergedStatus = SyncConflictResolver.mergeOrderStatus(
                    details.order.orderStatus,
                    OrderStatus.fromRaw(serverOrder.orderStatus)
                )
                val mergedNotes = listOf(details.order.notes, serverOrder.notes)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" | ")
                val merged = details.order.copy(
                    orderStatus = mergedStatus,
                    notes = mergedNotes,
                    version = maxOf(details.order.version, serverOrder.version) + 1L,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    updatedAtEpochMs = now,
                    conflictServerJson = null
                )
                db.orderDao().updateOrder(merged)
                val outcome = remote.pushOrderOptimistic(
                    order = merged.toFirestoreModel(uid, details.items),
                    expectedBaseVersion = serverOrder.version,
                    forceOverwrite = true
                )
                if (outcome is PushOutcome.Synced) {
                    db.orderDao().updateOrder(merged.copy(syncStatus = SyncStatus.SYNCED))
                }
            }
        }
    }

    private suspend fun mergePulledData(
        uid: String,
        remoteCustomers: List<com.example.data.remote.FirestoreCustomer>,
        remoteMenu: List<com.example.data.remote.FirestoreMenuItem>,
        remoteOrders: List<FirestoreOrder>,
        remotePayments: List<FirestorePayment>,
        remoteStaff: List<FirestoreStaffMember>
    ): Int {
        val now = nowProvider()
        var conflictCount = 0

        db.withTransaction {
            for (rs in remoteStaff) {
                val local = db.staffMemberDao().getByCloudId(rs.id)
                if (local == null || (local.syncStatus == SyncStatus.SYNCED && rs.version >= local.version)) {
                    db.staffMemberDao().upsert(
                        StaffMemberEntity(
                            staffId = local?.staffId ?: 0L,
                            cloudId = rs.id,
                            userId = rs.userId,
                            fullName = rs.fullName,
                            email = rs.email,
                            role = UserRole.fromRaw(rs.role),
                            active = rs.active,
                            version = rs.version,
                            syncStatus = SyncStatus.SYNCED,
                            updatedAtEpochMs = rs.updatedAtEpochMs
                        )
                    )
                }
            }

            for (rc in remoteCustomers) {
                val local = db.customerDao().getByCloudId(rc.id)
                    ?: db.customerDao().getByNormalizedWhatsapp(rc.normalizedWhatsapp)
                if (local == null) {
                    db.customerDao().insert(
                        CustomerEntity(
                            cloudId = rc.id,
                            userId = rc.userId,
                            fullName = rc.fullName,
                            whatsappNumber = rc.whatsappNumber,
                            normalizedWhatsapp = rc.normalizedWhatsapp,
                            address = rc.address,
                            notes = rc.notes,
                            firstOrderAtEpochMs = rc.firstOrderAtEpochMs,
                            totalTransactions = rc.totalTransactions,
                            version = rc.version,
                            syncStatus = SyncStatus.SYNCED,
                            updatedAtEpochMs = rc.updatedAtEpochMs,
                            deletedAtEpochMs = rc.deletedAtEpochMs
                        )
                    )
                } else if (rc.version > local.version || local.syncStatus == SyncStatus.SYNCED) {
                    db.customerDao().update(SyncConflictResolver.mergeCustomer(local, rc))
                }
            }

            for (rm in remoteMenu) {
                val local = db.menuDao().getItemByCloudId(rm.id)
                val categories = db.menuDao().getAllCategories()
                val catId = categories.firstOrNull { it.name.equals(rm.categoryName, ignoreCase = true) }?.categoryId
                    ?: db.menuDao().insertCategory(MenuCategoryEntity(name = rm.categoryName, sortOrder = categories.size + 1))

                if (local == null || (local.syncStatus == SyncStatus.SYNCED && rm.version >= local.version)) {
                    val item = MenuItemEntity(
                        menuItemId = local?.menuItemId ?: 0L,
                        cloudId = rm.id,
                        userId = rm.userId,
                        categoryId = catId,
                        categoryName = rm.categoryName,
                        name = rm.name,
                        description = rm.description,
                        priceRupiah = rm.priceRupiah,
                        photoKey = rm.photoKey,
                        available = rm.available,
                        stockCount = rm.stockCount?.toInt(),
                        version = rm.version,
                        syncStatus = SyncStatus.SYNCED,
                        updatedAtEpochMs = rm.updatedAtEpochMs,
                        deletedAtEpochMs = rm.deletedAtEpochMs
                    )
                    val itemId = db.menuDao().insertMenuItem(item)
                    if (rm.variants.isNotEmpty()) {
                        db.menuDao().deleteVariantsForItem(itemId)
                        db.menuDao().insertVariants(
                            rm.variants.map { map ->
                                MenuVariantEntity(
                                    cloudId = map["cloudId"]?.toString() ?: UUID.randomUUID().toString(),
                                    menuItemId = itemId,
                                    name = map["name"]?.toString().orEmpty(),
                                    sizeLabel = map["sizeLabel"]?.toString().orEmpty(),
                                    priceDeltaRupiah = (map["priceDeltaRupiah"] as? Number)?.toLong() ?: 0L,
                                    available = (map["available"] as? Boolean) ?: true
                                )
                            }
                        )
                    }
                }
            }

            for (ro in remoteOrders) {
                val localDetails = db.orderDao().getOrderWithDetailsByCloudId(ro.id)
                if (localDetails == null) {
                    applyRemoteOrder(uid, ro, now)
                } else {
                    val local = localDetails.order
                    val localSignatures = localDetails.items.map {
                        "${it.menuItemCloudId}|${it.variantNameSnapshot}|${it.quantity}"
                    }
                    if (SyncConflictResolver.hasStructuralOrderConflict(local, ro, localSignatures)) {
                        db.orderDao().updateOrder(
                            local.copy(
                                syncStatus = SyncStatus.CONFLICT,
                                conflictServerJson = serializeRemoteOrder(ro)
                            )
                        )
                        conflictCount++
                    } else if (ro.version > local.version || local.syncStatus == SyncStatus.SYNCED) {
                        val mergedStatus = SyncConflictResolver.mergeOrderStatus(
                            local.orderStatus,
                            OrderStatus.fromRaw(ro.orderStatus)
                        )
                        applyRemoteOrder(uid, ro.copy(orderStatus = mergedStatus.name), now)
                    }
                }
            }

            for (rp in remotePayments) {
                val existingPay = db.paymentDao().getByCloudId(rp.id)
                if (existingPay == null) {
                    val parentOrder = db.orderDao().getOrderByCloudId(rp.orderCloudId)
                    if (parentOrder != null) {
                        db.paymentDao().insert(
                            PaymentEntity(
                                cloudId = rp.id,
                                userId = rp.userId,
                                orderId = parentOrder.orderId,
                                orderCloudId = rp.orderCloudId,
                                amountRupiah = rp.amountRupiah,
                                paymentType = PaymentType.fromRaw(rp.paymentType),
                                notes = rp.notes,
                                paidAtEpochMs = rp.paidAtEpochMs,
                                syncStatus = SyncStatus.SYNCED
                            )
                        )
                        val allPayments = db.paymentDao().getPaymentsForOrder(parentOrder.orderId)
                        val (paidAmt, payStatus) = SyncConflictResolver.derivePaymentTotals(parentOrder.totalRupiah, allPayments)
                        db.orderDao().updateOrder(
                            parentOrder.copy(
                                paidAmountRupiah = paidAmt,
                                remainingAmountRupiah = (parentOrder.totalRupiah - paidAmt).coerceAtLeast(0L),
                                paymentStatus = payStatus
                            )
                        )
                    }
                }
            }
        }
        return conflictCount
    }

    private suspend fun applyRemoteOrder(uid: String, ro: FirestoreOrder, now: Long) {
        var customer = db.customerDao().getByCloudId(ro.customerCloudId)
        if (customer == null) {
            val normalized = SyncConflictResolver.normalizeWhatsapp(ro.customerWhatsappSnapshot)
            val newCustomerId = db.customerDao().insert(
                CustomerEntity(
                    cloudId = ro.customerCloudId,
                    userId = uid,
                    fullName = ro.customerNameSnapshot,
                    whatsappNumber = ro.customerWhatsappSnapshot,
                    normalizedWhatsapp = normalized,
                    firstOrderAtEpochMs = ro.orderCreatedAtEpochMs,
                    syncStatus = SyncStatus.SYNCED,
                    updatedAtEpochMs = ro.updatedAtEpochMs
                )
            )
            customer = db.customerDao().getById(newCustomerId)!!
        }

        val existing = db.orderDao().getOrderByCloudId(ro.id)
        val entity = OrderEntity(
            orderId = existing?.orderId ?: 0L,
            cloudId = ro.id,
            userId = ro.userId.ifBlank { uid },
            orderNumber = ro.orderNumber,
            customerId = customer.customerId,
            customerCloudId = customer.cloudId,
            customerNameSnapshot = ro.customerNameSnapshot,
            customerWhatsappSnapshot = ro.customerWhatsappSnapshot,
            orderCreatedAtEpochMs = ro.orderCreatedAtEpochMs,
            scheduledDateTimeEpochMs = ro.scheduledDateTimeEpochMs,
            orderType = OrderType.fromRaw(ro.orderType),
            deliveryAddress = ro.deliveryAddress,
            notes = ro.notes,
            subtotalRupiah = ro.subtotalRupiah,
            discountRupiah = ro.discountRupiah,
            deliveryFeeRupiah = ro.deliveryFeeRupiah,
            totalRupiah = ro.totalRupiah,
            paidAmountRupiah = ro.paidAmountRupiah,
            remainingAmountRupiah = ro.remainingAmountRupiah,
            orderStatus = OrderStatus.fromRaw(ro.orderStatus),
            paymentStatus = PaymentStatus.fromRaw(ro.paymentStatus),
            scheduleVersion = ro.scheduleVersion.toInt(),
            version = ro.version,
            syncStatus = SyncStatus.SYNCED,
            updatedAtEpochMs = ro.updatedAtEpochMs,
            deletedAtEpochMs = ro.deletedAtEpochMs,
            conflictServerJson = null
        )

        val orderId = db.orderDao().insertOrder(entity)
        val persisted = entity.copy(orderId = orderId)

        db.orderDao().deleteOrderItems(orderId)
        val items = ro.items.map { map ->
            OrderItemEntity(
                cloudId = map["cloudId"]?.toString() ?: UUID.randomUUID().toString(),
                orderId = orderId,
                menuItemCloudId = map["menuItemCloudId"]?.toString().orEmpty(),
                menuNameSnapshot = map["menuNameSnapshot"]?.toString().orEmpty(),
                variantNameSnapshot = map["variantNameSnapshot"]?.toString().orEmpty(),
                unitPriceSnapshotRupiah = (map["unitPriceSnapshotRupiah"] as? Number)?.toLong() ?: 0L,
                quantity = (map["quantity"] as? Number)?.toInt() ?: 1,
                subtotalRupiah = (map["subtotalRupiah"] as? Number)?.toLong() ?: 0L,
                specialNotes = map["specialNotes"]?.toString().orEmpty()
            )
        }
        if (items.isNotEmpty()) {
            db.orderDao().insertOrderItems(items)
        }

        if (existing == null || existing.scheduleVersion != persisted.scheduleVersion || persisted.orderStatus.isTerminal) {
            db.reminderDao().cancelScheduledForOrder(orderId)
            val settings = db.appSettingsDao().getSettings() ?: AppSettingsEntity()
            val calc = SyncConflictResolver.calculateRemindersForOrder(
                order = persisted,
                nowEpochMs = now,
                reminder24hEnabled = settings.reminder24hEnabled,
                reminder1hEnabled = settings.reminder1hEnabled
            )
            if (calc.reminders.isNotEmpty()) {
                db.reminderDao().insertAll(calc.reminders)
            }
        }
    }

    private suspend fun enqueueOutbox(
        entityType: OutboxEntityType,
        cloudId: String,
        operation: OutboxOperation,
        baseVersion: Long,
        payloadJson: String,
        now: Long
    ) {
        db.syncOutboxDao().deleteByEntity(entityType, cloudId)
        db.syncOutboxDao().insert(
            SyncOutboxEntity(
                entityType = entityType,
                entityCloudId = cloudId,
                operation = operation,
                baseVersion = baseVersion,
                payloadJson = payloadJson,
                createdAtEpochMs = now
            )
        )
    }

    private fun serializeRemoteOrder(ro: FirestoreOrder): String {
        val itemsArr = JSONArray()
        ro.items.forEach { map ->
            itemsArr.put(JSONObject(map))
        }
        return JSONObject().apply {
            put("id", ro.id)
            put("userId", ro.userId)
            put("orderNumber", ro.orderNumber)
            put("customerCloudId", ro.customerCloudId)
            put("customerNameSnapshot", ro.customerNameSnapshot)
            put("customerWhatsappSnapshot", ro.customerWhatsappSnapshot)
            put("orderCreatedAtEpochMs", ro.orderCreatedAtEpochMs)
            put("scheduledDateTimeEpochMs", ro.scheduledDateTimeEpochMs)
            put("orderType", ro.orderType)
            put("deliveryAddress", ro.deliveryAddress)
            put("notes", ro.notes)
            put("subtotalRupiah", ro.subtotalRupiah)
            put("discountRupiah", ro.discountRupiah)
            put("deliveryFeeRupiah", ro.deliveryFeeRupiah)
            put("totalRupiah", ro.totalRupiah)
            put("paidAmountRupiah", ro.paidAmountRupiah)
            put("remainingAmountRupiah", ro.remainingAmountRupiah)
            put("orderStatus", ro.orderStatus)
            put("paymentStatus", ro.paymentStatus)
            put("scheduleVersion", ro.scheduleVersion)
            put("version", ro.version)
            put("updatedAtEpochMs", ro.updatedAtEpochMs)
            put("items", itemsArr)
        }.toString()
    }

    private fun deserializeRemoteOrder(jsonStr: String): FirestoreOrder {
        val obj = JSONObject(jsonStr)
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = mutableListOf<Map<String, Any>>()
        for (i in 0 until itemsArr.length()) {
            val itemObj = itemsArr.getJSONObject(i)
            val map = mutableMapOf<String, Any>()
            itemObj.keys().forEach { key ->
                map[key] = itemObj.get(key)
            }
            items.add(map)
        }
        return FirestoreOrder(
            id = obj.optString("id"),
            userId = obj.optString("userId"),
            orderNumber = obj.optString("orderNumber"),
            customerCloudId = obj.optString("customerCloudId"),
            customerNameSnapshot = obj.optString("customerNameSnapshot"),
            customerWhatsappSnapshot = obj.optString("customerWhatsappSnapshot"),
            orderCreatedAtEpochMs = obj.optLong("orderCreatedAtEpochMs"),
            scheduledDateTimeEpochMs = obj.optLong("scheduledDateTimeEpochMs"),
            orderType = obj.optString("orderType"),
            deliveryAddress = obj.optString("deliveryAddress"),
            notes = obj.optString("notes"),
            subtotalRupiah = obj.optLong("subtotalRupiah"),
            discountRupiah = obj.optLong("discountRupiah"),
            deliveryFeeRupiah = obj.optLong("deliveryFeeRupiah"),
            totalRupiah = obj.optLong("totalRupiah"),
            paidAmountRupiah = obj.optLong("paidAmountRupiah"),
            remainingAmountRupiah = obj.optLong("remainingAmountRupiah"),
            orderStatus = obj.optString("orderStatus"),
            paymentStatus = obj.optString("paymentStatus"),
            scheduleVersion = obj.optLong("scheduleVersion", 1L),
            version = obj.optLong("version", 1L),
            updatedAtEpochMs = obj.optLong("updatedAtEpochMs"),
            items = items
        )
    }
}
