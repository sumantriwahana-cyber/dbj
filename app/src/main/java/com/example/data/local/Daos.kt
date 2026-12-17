package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE deletedAtEpochMs IS NULL ORDER BY fullName ASC")
    fun observeActiveCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE customerId = :id LIMIT 1")
    suspend fun getById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE normalizedWhatsapp = :normalizedWhatsapp AND deletedAtEpochMs IS NULL LIMIT 1")
    suspend fun getByNormalizedWhatsapp(normalizedWhatsapp: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(customer: CustomerEntity): Long

    @Update
    suspend fun update(customer: CustomerEntity)

    @Query("UPDATE customers SET totalTransactions = totalTransactions + :delta WHERE customerId = :customerId")
    suspend fun incrementTransactions(customerId: Long, delta: Long)
}

@Dao
interface MenuDao {
    @Transaction
    @Query("SELECT * FROM menu_items WHERE deletedAtEpochMs IS NULL ORDER BY categoryId ASC, name ASC")
    fun observeMenuWithVariants(): Flow<List<MenuItemWithVariants>>

    @Query("SELECT * FROM menu_categories ORDER BY sortOrder ASC")
    suspend fun getAllCategories(): List<MenuCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: MenuCategoryEntity): Long

    @Query("SELECT * FROM menu_items WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getItemByCloudId(cloudId: String): MenuItemEntity?

    @Query("SELECT * FROM menu_variants WHERE menuItemId = :menuItemId")
    suspend fun getVariantsForItem(menuItemId: Long): List<MenuVariantEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMenuItem(item: MenuItemEntity): Long

    @Update
    suspend fun updateMenuItem(item: MenuItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVariants(variants: List<MenuVariantEntity>)

    @Query("DELETE FROM menu_variants WHERE menuItemId = :menuItemId")
    suspend fun deleteVariantsForItem(menuItemId: Long)
}

@Dao
interface OrderDao {
    @Transaction
    @Query("SELECT * FROM orders WHERE deletedAtEpochMs IS NULL ORDER BY scheduledDateTimeEpochMs ASC")
    fun observeOrdersWithDetails(): Flow<List<OrderWithDetails>>

    @Query("SELECT * FROM orders WHERE syncStatus = 'CONFLICT' AND deletedAtEpochMs IS NULL")
    fun observeConflictedOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getOrderByCloudId(cloudId: String): OrderEntity?

    @Transaction
    @Query("SELECT * FROM orders WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getOrderWithDetailsByCloudId(cloudId: String): OrderWithDetails?

    @Transaction
    @Query("SELECT * FROM orders WHERE orderId = :orderId LIMIT 1")
    suspend fun getOrderWithDetailsById(orderId: Long): OrderWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: OrderEntity): Long

    @Update
    suspend fun updateOrder(order: OrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrderItems(items: List<OrderItemEntity>)

    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteOrderItems(orderId: Long)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY paidAtEpochMs ASC")
    suspend fun getPaymentsForOrder(orderId: Long): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(payment: PaymentEntity): Long

    @Query("SELECT COALESCE(SUM(CASE WHEN paymentType = 'REFUND' THEN -amountRupiah ELSE amountRupiah END), 0) FROM payments WHERE orderId = :orderId")
    suspend fun getNetPaidForOrder(orderId: Long): Long
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE reminderStatus = 'SCHEDULED' ORDER BY scheduledReminderTimeEpochMs ASC")
    fun observeScheduledReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE orderId = :orderId")
    suspend fun getRemindersForOrder(orderId: Long): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(reminders: List<ReminderEntity>)

    @Query("UPDATE reminders SET reminderStatus = 'CANCELLED' WHERE orderId = :orderId AND reminderStatus = 'SCHEDULED'")
    suspend fun cancelScheduledForOrder(orderId: Long)

    @Query("UPDATE reminders SET reminderStatus = :status, sentAtEpochMs = :sentAt WHERE reminderId = :reminderId")
    suspend fun updateStatus(reminderId: Long, status: ReminderStatus, sentAt: Long?)
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE settingsId = 1 LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE settingsId = 1 LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox ORDER BY outboxId ASC")
    suspend fun getAllPending(): List<SyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SyncOutboxEntity): Long

    @Query("DELETE FROM sync_outbox WHERE outboxId = :outboxId")
    suspend fun deleteById(outboxId: Long)

    @Query("DELETE FROM sync_outbox WHERE entityType = :entityType AND entityCloudId = :cloudId")
    suspend fun deleteByEntity(entityType: OutboxEntityType, cloudId: String)

    @Query("UPDATE sync_outbox SET retryCount = retryCount + 1, lastError = :error WHERE outboxId = :outboxId")
    suspend fun markRetry(outboxId: Long, error: String)
}

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state")
    fun observeAll(): Flow<List<SyncStateEntity>>

    @Query("SELECT * FROM sync_state WHERE collectionKey = :key LIMIT 1")
    suspend fun getByKey(key: String): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SyncStateEntity)
}

@Dao
interface StaffMemberDao {
    @Query("SELECT * FROM staff_members ORDER BY CASE role WHEN 'OWNER' THEN 1 WHEN 'ADMIN' THEN 2 WHEN 'KASIR' THEN 3 WHEN 'STAF_DAPUR' THEN 4 ELSE 5 END, fullName ASC")
    fun observeAll(): Flow<List<StaffMemberEntity>>

    @Query("SELECT * FROM staff_members WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getByCloudId(cloudId: String): StaffMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(staff: StaffMemberEntity): Long

    @Query("DELETE FROM staff_members WHERE cloudId = :cloudId")
    suspend fun deleteByCloudId(cloudId: String)
}

