package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.util.UUID

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["normalizedWhatsapp"])
    ]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val customerId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val fullName: String,
    val whatsappNumber: String,
    val normalizedWhatsapp: String,
    val address: String = "",
    val notes: String = "",
    val firstOrderAtEpochMs: Long = System.currentTimeMillis(),
    val totalTransactions: Long = 0L,
    val version: Long = 1L,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "menu_categories",
    indices = [Index(value = ["cloudId"], unique = true)]
)
data class MenuCategoryEntity(
    @PrimaryKey(autoGenerate = true) val categoryId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val name: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "menu_items",
    foreignKeys = [
        ForeignKey(
            entity = MenuCategoryEntity::class,
            parentColumns = ["categoryId"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["categoryId"])
    ]
)
data class MenuItemEntity(
    @PrimaryKey(autoGenerate = true) val menuItemId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val categoryId: Long,
    val categoryName: String,
    val name: String,
    val description: String = "",
    val priceRupiah: Long,
    val photoKey: String = "",
    val available: Boolean = true,
    val stockCount: Int? = null,
    val version: Long = 1L,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "menu_variants",
    foreignKeys = [
        ForeignKey(
            entity = MenuItemEntity::class,
            parentColumns = ["menuItemId"],
            childColumns = ["menuItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["menuItemId"])
    ]
)
data class MenuVariantEntity(
    @PrimaryKey(autoGenerate = true) val variantId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val menuItemId: Long,
    val name: String,
    val sizeLabel: String = "",
    val priceDeltaRupiah: Long = 0L,
    val available: Boolean = true
)

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["customerId"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["orderNumber"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["scheduledDateTimeEpochMs"])
    ]
)
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val orderId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val orderNumber: String,
    val customerId: Long,
    val customerCloudId: String,
    val customerNameSnapshot: String,
    val customerWhatsappSnapshot: String,
    val orderCreatedAtEpochMs: Long = System.currentTimeMillis(),
    val scheduledDateTimeEpochMs: Long,
    val orderType: OrderType = OrderType.DELIVERY,
    val deliveryAddress: String = "",
    val notes: String = "",
    val subtotalRupiah: Long = 0L,
    val discountRupiah: Long = 0L,
    val deliveryFeeRupiah: Long = 0L,
    val totalRupiah: Long = 0L,
    val paidAmountRupiah: Long = 0L,
    val remainingAmountRupiah: Long = 0L,
    val orderStatus: OrderStatus = OrderStatus.NEW,
    val paymentStatus: PaymentStatus = PaymentStatus.UNPAID,
    val scheduleVersion: Int = 1,
    val version: Long = 1L,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val deletedAtEpochMs: Long? = null,
    val conflictServerJson: String? = null
)

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["orderId"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["orderId"])
    ]
)
data class OrderItemEntity(
    @PrimaryKey(autoGenerate = true) val orderItemId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val orderId: Long,
    val menuItemCloudId: String,
    val menuNameSnapshot: String,
    val variantNameSnapshot: String = "",
    val unitPriceSnapshotRupiah: Long,
    val quantity: Int,
    val subtotalRupiah: Long,
    val specialNotes: String = ""
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["orderId"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["orderId"])
    ]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val paymentId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val orderId: Long,
    val orderCloudId: String,
    val amountRupiah: Long,
    val paymentType: PaymentType = PaymentType.DP,
    val notes: String = "",
    val paidAtEpochMs: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["orderId"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["orderId"]),
        Index(value = ["uniqueReminderKey"], unique = true)
    ]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val reminderId: Long = 0L,
    val orderId: Long,
    val uniqueReminderKey: String,
    val reminderType: ReminderType,
    val scheduledReminderTimeEpochMs: Long,
    val reminderStatus: ReminderStatus = ReminderStatus.SCHEDULED,
    val sentAtEpochMs: Long? = null,
    val scheduleVersion: Int = 1
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val settingsId: Int = 1,
    val cloudId: String = "default_settings",
    val userId: String = "",
    val restaurantName: String = "Dapur Bumbu Jawa",
    val tagline: String = "Cita Rasa Ngangenin",
    val address: String = "Jl. Giok Raya EB.12 KBD, Gresik, Jawa Timur, Indonesia",
    val whatsappNumber: String = "082233767166",
    val reminder24hEnabled: Boolean = true,
    val reminder1hEnabled: Boolean = true,
    val reminderSoundEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val activeRole: UserRole = UserRole.OWNER,
    val version: Long = 1L,
    val syncStatus: SyncStatus = SyncStatus.PENDING_UPDATE,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "staff_members",
    indices = [
        Index(value = ["cloudId"], unique = true),
        Index(value = ["email"])
    ]
)
data class StaffMemberEntity(
    @PrimaryKey(autoGenerate = true) val staffId: Long = 0L,
    val cloudId: String = UUID.randomUUID().toString(),
    val userId: String = "",
    val fullName: String,
    val email: String = "",
    val role: UserRole = UserRole.STAF_DAPUR,
    val active: Boolean = true,
    val version: Long = 1L,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["entityType", "entityCloudId"])]
)
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) val outboxId: Long = 0L,
    val entityType: OutboxEntityType,
    val entityCloudId: String,
    val operation: OutboxOperation,
    val baseVersion: Long,
    val payloadJson: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val lastError: String? = null
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val collectionKey: String,
    val lastPulledEpochMs: Long = 0L,
    val lastSyncedEpochMs: Long = 0L
)

data class MenuItemWithVariants(
    @Embedded val item: MenuItemEntity,
    @Relation(
        parentColumn = "menuItemId",
        entityColumn = "menuItemId"
    )
    val variants: List<MenuVariantEntity>
)

data class OrderWithDetails(
    @Embedded val order: OrderEntity,
    @Relation(
        parentColumn = "orderId",
        entityColumn = "orderId"
    )
    val items: List<OrderItemEntity>,
    @Relation(
        parentColumn = "orderId",
        entityColumn = "orderId"
    )
    val payments: List<PaymentEntity>,
    @Relation(
        parentColumn = "orderId",
        entityColumn = "orderId"
    )
    val reminders: List<ReminderEntity>
)
