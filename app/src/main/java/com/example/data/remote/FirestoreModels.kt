package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.AppSettingsEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.MenuItemEntity
import com.example.data.local.MenuVariantEntity
import com.example.data.local.OrderEntity
import com.example.data.local.OrderItemEntity
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.StaffMemberEntity
import com.example.data.local.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val role: String = UserRole.STAF_DAPUR.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.ifBlank { "Pengguna" }.take(120),
        "email" to email?.take(200),
        "role" to role,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreCustomer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val whatsappNumber: String = "",
    val normalizedWhatsapp: String = "",
    val address: String = "",
    val notes: String = "",
    val firstOrderAtEpochMs: Long = 0L,
    val totalTransactions: Long = 0L,
    val version: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
    val deletedAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "fullName" to fullName.take(120),
        "whatsappNumber" to whatsappNumber.take(32),
        "normalizedWhatsapp" to normalizedWhatsapp.take(32),
        "address" to address.take(400),
        "notes" to notes.take(500),
        "firstOrderAtEpochMs" to firstOrderAtEpochMs,
        "totalTransactions" to totalTransactions,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "deletedAtEpochMs" to deletedAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "fullName" to fullName.take(120),
        "whatsappNumber" to whatsappNumber.take(32),
        "normalizedWhatsapp" to normalizedWhatsapp.take(32),
        "address" to address.take(400),
        "notes" to notes.take(500),
        "firstOrderAtEpochMs" to firstOrderAtEpochMs,
        "totalTransactions" to totalTransactions,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "deletedAtEpochMs" to deletedAtEpochMs,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreMenuItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val categoryName: String = "Makanan",
    val name: String = "",
    val description: String = "",
    val priceRupiah: Long = 0L,
    val photoKey: String = "",
    val available: Boolean = true,
    val stockCount: Long? = null,
    val variants: List<Map<String, Any>> = emptyList(),
    val version: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
    val deletedAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "categoryName" to categoryName.take(60),
        "name" to name.take(120),
        "description" to description.take(500),
        "priceRupiah" to priceRupiah.coerceAtLeast(0L),
        "photoKey" to photoKey.take(120),
        "available" to available,
        "stockCount" to stockCount,
        "variants" to variants.take(20),
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "deletedAtEpochMs" to deletedAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "categoryName" to categoryName.take(60),
        "name" to name.take(120),
        "description" to description.take(500),
        "priceRupiah" to priceRupiah.coerceAtLeast(0L),
        "photoKey" to photoKey.take(120),
        "available" to available,
        "stockCount" to stockCount,
        "variants" to variants.take(20),
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "deletedAtEpochMs" to deletedAtEpochMs,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val customerCloudId: String = "",
    val customerNameSnapshot: String = "",
    val customerWhatsappSnapshot: String = "",
    val orderCreatedAtEpochMs: Long = 0L,
    val scheduledDateTimeEpochMs: Long = 0L,
    val orderType: String = OrderType.DELIVERY.name,
    val deliveryAddress: String = "",
    val notes: String = "",
    val subtotalRupiah: Long = 0L,
    val discountRupiah: Long = 0L,
    val deliveryFeeRupiah: Long = 0L,
    val totalRupiah: Long = 0L,
    val paidAmountRupiah: Long = 0L,
    val remainingAmountRupiah: Long = 0L,
    val orderStatus: String = OrderStatus.NEW.name,
    val paymentStatus: String = PaymentStatus.UNPAID.name,
    val scheduleVersion: Long = 1L,
    val version: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
    val items: List<Map<String, Any>> = emptyList(),
    val deletedAtEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "orderNumber" to orderNumber.take(64),
        "customerCloudId" to customerCloudId.take(128),
        "customerNameSnapshot" to customerNameSnapshot.take(120),
        "customerWhatsappSnapshot" to customerWhatsappSnapshot.take(32),
        "orderCreatedAtEpochMs" to orderCreatedAtEpochMs,
        "scheduledDateTimeEpochMs" to scheduledDateTimeEpochMs,
        "orderType" to orderType,
        "deliveryAddress" to deliveryAddress.take(400),
        "notes" to notes.take(500),
        "subtotalRupiah" to subtotalRupiah.coerceAtLeast(0L),
        "discountRupiah" to discountRupiah.coerceAtLeast(0L),
        "deliveryFeeRupiah" to deliveryFeeRupiah.coerceAtLeast(0L),
        "totalRupiah" to totalRupiah.coerceAtLeast(0L),
        "paidAmountRupiah" to paidAmountRupiah.coerceAtLeast(0L),
        "remainingAmountRupiah" to remainingAmountRupiah,
        "orderStatus" to orderStatus,
        "paymentStatus" to paymentStatus,
        "scheduleVersion" to scheduleVersion.coerceAtLeast(1L),
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "items" to items.take(50),
        "deletedAtEpochMs" to deletedAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "customerCloudId" to customerCloudId.take(128),
        "customerNameSnapshot" to customerNameSnapshot.take(120),
        "customerWhatsappSnapshot" to customerWhatsappSnapshot.take(32),
        "scheduledDateTimeEpochMs" to scheduledDateTimeEpochMs,
        "orderType" to orderType,
        "deliveryAddress" to deliveryAddress.take(400),
        "notes" to notes.take(500),
        "subtotalRupiah" to subtotalRupiah.coerceAtLeast(0L),
        "discountRupiah" to discountRupiah.coerceAtLeast(0L),
        "deliveryFeeRupiah" to deliveryFeeRupiah.coerceAtLeast(0L),
        "totalRupiah" to totalRupiah.coerceAtLeast(0L),
        "paidAmountRupiah" to paidAmountRupiah.coerceAtLeast(0L),
        "remainingAmountRupiah" to remainingAmountRupiah,
        "orderStatus" to orderStatus,
        "paymentStatus" to paymentStatus,
        "scheduleVersion" to scheduleVersion.coerceAtLeast(1L),
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "items" to items.take(50),
        "deletedAtEpochMs" to deletedAtEpochMs,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestorePayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderCloudId: String = "",
    val amountRupiah: Long = 0L,
    val paymentType: String = PaymentType.DP.name,
    val notes: String = "",
    val paidAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "orderCloudId" to orderCloudId.take(128),
        "amountRupiah" to amountRupiah.coerceAtLeast(1L),
        "paymentType" to paymentType,
        "notes" to notes.take(300),
        "paidAtEpochMs" to paidAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreAppSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val restaurantName: String = "Dapur Bumbu Jawa",
    val tagline: String = "Cita Rasa Ngangenin",
    val address: String = "Jl. Giok Raya EB.12 KBD, Gresik, Jawa Timur, Indonesia",
    val whatsappNumber: String = "082233767166",
    val reminder24hEnabled: Boolean = true,
    val reminder1hEnabled: Boolean = true,
    val reminderSoundEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val activeRole: String = UserRole.OWNER.name,
    val version: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "restaurantName" to restaurantName.take(120),
        "tagline" to tagline.take(120),
        "address" to address.take(400),
        "whatsappNumber" to whatsappNumber.take(32),
        "reminder24hEnabled" to reminder24hEnabled,
        "reminder1hEnabled" to reminder1hEnabled,
        "reminderSoundEnabled" to reminderSoundEnabled,
        "autoSyncEnabled" to autoSyncEnabled,
        "activeRole" to activeRole,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "restaurantName" to restaurantName.take(120),
        "tagline" to tagline.take(120),
        "address" to address.take(400),
        "whatsappNumber" to whatsappNumber.take(32),
        "reminder24hEnabled" to reminder24hEnabled,
        "reminder1hEnabled" to reminder1hEnabled,
        "reminderSoundEnabled" to reminderSoundEnabled,
        "autoSyncEnabled" to autoSyncEnabled,
        "activeRole" to activeRole,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreStaffMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = UserRole.STAF_DAPUR.name,
    val active: Boolean = true,
    val version: Long = 1L,
    val updatedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "fullName" to fullName.take(120),
        "email" to email.take(200),
        "role" to role,
        "active" to active,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "fullName" to fullName.take(120),
        "email" to email.take(200),
        "role" to role,
        "active" to active,
        "version" to version.coerceAtLeast(1L),
        "updatedAtEpochMs" to updatedAtEpochMs,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun CustomerEntity.toFirestoreModel(uid: String): FirestoreCustomer = FirestoreCustomer(
    id = cloudId,
    userId = uid,
    fullName = fullName,
    whatsappNumber = whatsappNumber,
    normalizedWhatsapp = normalizedWhatsapp,
    address = address,
    notes = notes,
    firstOrderAtEpochMs = firstOrderAtEpochMs,
    totalTransactions = totalTransactions,
    version = version,
    updatedAtEpochMs = updatedAtEpochMs,
    deletedAtEpochMs = deletedAtEpochMs
)

fun MenuItemEntity.toFirestoreModel(uid: String, variants: List<MenuVariantEntity>): FirestoreMenuItem =
    FirestoreMenuItem(
        id = cloudId,
        userId = uid,
        categoryName = categoryName,
        name = name,
        description = description,
        priceRupiah = priceRupiah,
        photoKey = photoKey,
        available = available,
        stockCount = stockCount?.toLong(),
        variants = variants.map { v ->
            mapOf(
                "cloudId" to v.cloudId,
                "name" to v.name,
                "sizeLabel" to v.sizeLabel,
                "priceDeltaRupiah" to v.priceDeltaRupiah,
                "available" to v.available
            )
        },
        version = version,
        updatedAtEpochMs = updatedAtEpochMs,
        deletedAtEpochMs = deletedAtEpochMs
    )

fun OrderEntity.toFirestoreModel(uid: String, items: List<OrderItemEntity>): FirestoreOrder =
    FirestoreOrder(
        id = cloudId,
        userId = uid,
        orderNumber = orderNumber,
        customerCloudId = customerCloudId,
        customerNameSnapshot = customerNameSnapshot,
        customerWhatsappSnapshot = customerWhatsappSnapshot,
        orderCreatedAtEpochMs = orderCreatedAtEpochMs,
        scheduledDateTimeEpochMs = scheduledDateTimeEpochMs,
        orderType = orderType.name,
        deliveryAddress = deliveryAddress,
        notes = notes,
        subtotalRupiah = subtotalRupiah,
        discountRupiah = discountRupiah,
        deliveryFeeRupiah = deliveryFeeRupiah,
        totalRupiah = totalRupiah,
        paidAmountRupiah = paidAmountRupiah,
        remainingAmountRupiah = remainingAmountRupiah,
        orderStatus = orderStatus.name,
        paymentStatus = paymentStatus.name,
        scheduleVersion = scheduleVersion.toLong(),
        version = version,
        updatedAtEpochMs = updatedAtEpochMs,
        items = items.map { item ->
            mapOf(
                "cloudId" to item.cloudId,
                "menuItemCloudId" to item.menuItemCloudId,
                "menuNameSnapshot" to item.menuNameSnapshot,
                "variantNameSnapshot" to item.variantNameSnapshot,
                "unitPriceSnapshotRupiah" to item.unitPriceSnapshotRupiah,
                "quantity" to item.quantity.toLong(),
                "subtotalRupiah" to item.subtotalRupiah,
                "specialNotes" to item.specialNotes
            )
        },
        deletedAtEpochMs = deletedAtEpochMs
    )

fun PaymentEntity.toFirestoreModel(uid: String): FirestorePayment = FirestorePayment(
    id = cloudId,
    userId = uid,
    orderCloudId = orderCloudId,
    amountRupiah = amountRupiah,
    paymentType = paymentType.name,
    notes = notes,
    paidAtEpochMs = paidAtEpochMs
)

fun AppSettingsEntity.toFirestoreModel(uid: String): FirestoreAppSettings = FirestoreAppSettings(
    id = cloudId,
    userId = uid,
    restaurantName = restaurantName,
    tagline = tagline,
    address = address,
    whatsappNumber = whatsappNumber,
    reminder24hEnabled = reminder24hEnabled,
    reminder1hEnabled = reminder1hEnabled,
    reminderSoundEnabled = reminderSoundEnabled,
    autoSyncEnabled = autoSyncEnabled,
    activeRole = activeRole.name,
    version = version,
    updatedAtEpochMs = updatedAtEpochMs
)

fun StaffMemberEntity.toFirestoreModel(uid: String): FirestoreStaffMember = FirestoreStaffMember(
    id = cloudId,
    userId = uid,
    fullName = fullName,
    email = email,
    role = role.name,
    active = active,
    version = version,
    updatedAtEpochMs = updatedAtEpochMs
)
