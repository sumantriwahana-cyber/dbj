package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CustomerEntity
import com.example.data.local.DapurBumbuJawaDatabase
import com.example.data.local.OrderEntity
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.ReminderStatus
import com.example.data.local.ReminderType
import com.example.data.local.SyncStatus
import com.example.data.remote.FirestoreCustomer
import com.example.data.remote.FirestoreOrder
import com.example.data.remote.FirestoreSyncDataSource
import com.example.data.repository.OrderDraftItem
import com.example.data.repository.RoomFirestoreSyncRepository
import com.example.data.repository.SyncConflictResolver
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncAndRoomIntegrationTest {

    private lateinit var db: DapurBumbuJawaDatabase
    private lateinit var repository: RoomFirestoreSyncRepository
    private var fixedNowMs: Long = 1_765_872_000_000L // Fixed deterministic clock

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, DapurBumbuJawaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        repository = RoomFirestoreSyncRepository(
            db = db,
            remote = FirestoreSyncDataSource(firestore),
            nowProvider = { fixedNowMs }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `seedInitialData populates Ayam Bakar Utuh and Sari Kedelai with variants`() = runBlocking {
        repository.ensureSeeded()
        val menu = repository.observeMenuWithVariants().first()
        assertEquals(2, menu.size)
        val ayam = menu.first { it.item.name.contains("Ayam Bakar Utuh") }
        val sari = menu.first { it.item.name.contains("Sari Kedelai") }
        assertEquals(3, ayam.variants.size)
        assertEquals(3, sari.variants.size)
    }

    @Test
    fun `offline order creation calculates totals, creates payment ledger, enqueues outbox, and schedules H24 and H1 reminders`() = runBlocking {
        repository.ensureSeeded()
        val customer = repository.upsertCustomerOfflineFirst(
            uid = "user_1",
            fullName = "Ibu Ratna",
            whatsappNumber = "082233767166",
            address = "Jl. Giok Raya EB.12 KBD, Gresik",
            notes = "Pelanggan VIP"
        ).getOrThrow()

        assertEquals("6282233767166", customer.normalizedWhatsapp)

        // Schedule 60 hours from now (> 48h -> must create both H-24 and H-1)
        val scheduled60h = fixedNowMs + 60L * 60L * 1000L
        val (order, warning) = repository.createOrderOfflineFirst(
            uid = "user_1",
            customerId = customer.customerId,
            orderType = OrderType.DELIVERY,
            deliveryAddress = customer.address,
            scheduledDateTimeEpochMs = scheduled60h,
            items = listOf(
                OrderDraftItem(
                    menuItemCloudId = "menu_ayam_bakar_utuh",
                    menuNameSnapshot = "Ayam Bakar Utuh 1 Ekor",
                    variantNameSnapshot = "Sambal Kecombrang",
                    unitPriceSnapshotRupiah = 95_000L,
                    quantity = 2
                )
            ),
            discountRupiah = 10_000L,
            deliveryFeeRupiah = 15_000L,
            initialDpRupiah = 100_000L,
            notes = "Antar pagi"
        ).getOrThrow()

        assertFalse(warning)
        assertEquals(190_000L, order.subtotalRupiah)
        assertEquals(195_000L, order.totalRupiah)
        assertEquals(100_000L, order.paidAmountRupiah)
        assertEquals(95_000L, order.remainingAmountRupiah)
        assertEquals(PaymentStatus.DP, order.paymentStatus)

        val reminders = db.reminderDao().getRemindersForOrder(order.orderId)
        assertEquals(2, reminders.size)
        assertTrue(reminders.any { it.reminderType == ReminderType.H_24 })
        assertTrue(reminders.any { it.reminderType == ReminderType.H_1 })

        val outbox = db.syncOutboxDao().getAllPending()
        assertTrue(outbox.size >= 3) // customer + payment + order
    }

    @Test
    fun `rescheduling order cancels old reminders and increments scheduleVersion`() = runBlocking {
        repository.ensureSeeded()
        val customer = repository.upsertCustomerOfflineFirst(
            uid = "user_1",
            fullName = "Pak Joko",
            whatsappNumber = "08123456789",
            address = "Gresik",
            notes = ""
        ).getOrThrow()

        val (order, _) = repository.createOrderOfflineFirst(
            uid = "user_1",
            customerId = customer.customerId,
            orderType = OrderType.PICKUP,
            deliveryAddress = "",
            scheduledDateTimeEpochMs = fixedNowMs + 60L * 3600_000L,
            items = listOf(
                OrderDraftItem("menu_sari_kedelai", "Sari Kedelai", "Original", 12_000L, 3)
            ),
            discountRupiah = 0L,
            deliveryFeeRupiah = 0L,
            initialDpRupiah = 0L,
            notes = ""
        ).getOrThrow()

        // Reschedule to 24h from now (<= 48h -> only H-1 reminder)
        val warning = repository.rescheduleOrderOfflineFirst(
            uid = "user_1",
            orderCloudId = order.cloudId,
            newScheduledEpochMs = fixedNowMs + 24L * 3600_000L
        ).getOrThrow()

        assertFalse(warning)
        val allReminders = db.reminderDao().getRemindersForOrder(order.orderId)
        val cancelled = allReminders.filter { it.reminderStatus == ReminderStatus.CANCELLED }
        val active = allReminders.filter { it.reminderStatus == ReminderStatus.SCHEDULED }
        assertEquals(2, cancelled.size)
        assertEquals(1, active.size)
        assertEquals(ReminderType.H_1, active.first().reminderType)
        assertEquals(2, active.first().scheduleVersion)
    }

    @Test
    fun `conflict resolver merges status monotonically, derives ledger payments, and detects structural conflicts`() {
        assertEquals(
            OrderStatus.READY_FOR_PICKUP,
            SyncConflictResolver.mergeOrderStatus(OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP)
        )
        assertEquals(
            OrderStatus.CANCELLED,
            SyncConflictResolver.mergeOrderStatus(OrderStatus.COMPLETED, OrderStatus.CANCELLED)
        )

        val payments = listOf(
            PaymentEntity(orderId = 1L, orderCloudId = "ord_1", amountRupiah = 50_000L, paymentType = PaymentType.DP),
            PaymentEntity(orderId = 1L, orderCloudId = "ord_1", amountRupiah = 45_000L, paymentType = PaymentType.FULL)
        )
        val (paid, status) = SyncConflictResolver.derivePaymentTotals(95_000L, payments)
        assertEquals(95_000L, paid)
        assertEquals(PaymentStatus.PAID, status)

        val localOrder = OrderEntity(
            cloudId = "ord_1",
            orderNumber = "DBJ-1",
            customerId = 1L,
            customerCloudId = "cust_1",
            customerNameSnapshot = "Budi",
            customerWhatsappSnapshot = "08123",
            scheduledDateTimeEpochMs = fixedNowMs + 50_000_000L,
            version = 2L,
            syncStatus = SyncStatus.PENDING_UPDATE
        )
        val remoteOrder = FirestoreOrder(
            id = "ord_1",
            scheduledDateTimeEpochMs = fixedNowMs + 90_000_000L,
            version = 3L,
            items = listOf(mapOf("menuItemCloudId" to "menu_ayam_bakar_utuh", "variantNameSnapshot" to "Sambal Ijo", "quantity" to 2L))
        )
        assertTrue(
            SyncConflictResolver.hasStructuralOrderConflict(
                local = localOrder,
                remote = remoteOrder,
                localItemSignatures = listOf("menu_ayam_bakar_utuh|Sambal Kecombrang|1")
            )
        )

        val mergedCust = SyncConflictResolver.mergeCustomer(
            local = CustomerEntity(
                cloudId = "c1",
                fullName = "Siti",
                whatsappNumber = "0811",
                normalizedWhatsapp = "62811",
                notes = "Pedas",
                updatedAtEpochMs = 100L
            ),
            remote = FirestoreCustomer(
                id = "c1",
                fullName = "Siti Rahma",
                address = "Jl. Jawa Gresik",
                notes = "Pagi",
                updatedAtEpochMs = 200L,
                version = 2L
            )
        )
        assertEquals("Siti Rahma", mergedCust.fullName)
        assertEquals("Pedas | Pagi", mergedCust.notes)
    }
}
