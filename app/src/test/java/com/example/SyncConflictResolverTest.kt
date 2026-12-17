package com.example

import com.example.data.local.CustomerEntity
import com.example.data.local.OrderEntity
import com.example.data.local.OrderStatus
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.ReminderType
import com.example.data.local.SyncStatus
import com.example.data.remote.FirestoreCustomer
import com.example.data.remote.FirestoreOrder
import com.example.data.repository.SyncConflictResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SyncConflictResolverTest {

    private val fixedNowMs = 1_765_872_000_000L

    @Test
    fun `normalizeWhatsapp converts 08 and 8 prefixes to 628`() {
        assertEquals("6282233767166", SyncConflictResolver.normalizeWhatsapp("0822-3376-7166"))
        assertEquals("628123456789", SyncConflictResolver.normalizeWhatsapp("+62 812 3456 789"))
        assertEquals("62811223344", SyncConflictResolver.normalizeWhatsapp("811223344"))
    }

    @Test
    fun `calculateRemindersForOrder creates H24 and H1 for schedules over 48h, H1 only for 48h or less, and skips under 1h`() {
        val baseOrder = OrderEntity(
            orderId = 1L,
            orderNumber = "DBJ-20261216-0001",
            customerId = 1L,
            customerCloudId = "c1",
            customerNameSnapshot = "Ibu Ratna",
            customerWhatsappSnapshot = "082233767166",
            scheduledDateTimeEpochMs = fixedNowMs + 60L * 3600_000L,
            scheduleVersion = 1,
            orderStatus = OrderStatus.CONFIRMED
        )

        val over48h = SyncConflictResolver.calculateRemindersForOrder(baseOrder, fixedNowMs)
        assertFalse(over48h.scheduleLessThanOneHourWarning)
        assertEquals(2, over48h.reminders.size)
        assertTrue(over48h.reminders.any { it.reminderType == ReminderType.H_24 })
        assertTrue(over48h.reminders.any { it.reminderType == ReminderType.H_1 })

        val exact48h = SyncConflictResolver.calculateRemindersForOrder(
            baseOrder.copy(scheduledDateTimeEpochMs = fixedNowMs + 48L * 3600_000L),
            fixedNowMs
        )
        assertEquals(1, exact48h.reminders.size)
        assertEquals(ReminderType.H_1, exact48h.reminders.first().reminderType)

        val under1h = SyncConflictResolver.calculateRemindersForOrder(
            baseOrder.copy(scheduledDateTimeEpochMs = fixedNowMs + 30L * 60_000L),
            fixedNowMs
        )
        assertTrue(under1h.scheduleLessThanOneHourWarning)
        assertTrue(under1h.reminders.isEmpty())

        val cancelled = SyncConflictResolver.calculateRemindersForOrder(
            baseOrder.copy(orderStatus = OrderStatus.CANCELLED),
            fixedNowMs
        )
        assertTrue(cancelled.reminders.isEmpty())
    }

    @Test
    fun `mergeOrderStatus uses monotonic lattice and CANCELLED override`() {
        assertEquals(
            OrderStatus.READY_FOR_PICKUP,
            SyncConflictResolver.mergeOrderStatus(OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP)
        )
        assertEquals(
            OrderStatus.CANCELLED,
            SyncConflictResolver.mergeOrderStatus(OrderStatus.COMPLETED, OrderStatus.CANCELLED)
        )
    }

    @Test
    fun `derivePaymentTotals aggregates append-only ledger accurately`() {
        val payments = listOf(
            PaymentEntity(orderId = 1L, orderCloudId = "ord_1", amountRupiah = 50_000L, paymentType = PaymentType.DP),
            PaymentEntity(orderId = 1L, orderCloudId = "ord_1", amountRupiah = 45_000L, paymentType = PaymentType.FULL)
        )
        val (paid, status) = SyncConflictResolver.derivePaymentTotals(95_000L, payments)
        assertEquals(95_000L, paid)
        assertEquals(PaymentStatus.PAID, status)

        val (dpPaid, dpStatus) = SyncConflictResolver.derivePaymentTotals(95_000L, payments.take(1))
        assertEquals(50_000L, dpPaid)
        assertEquals(PaymentStatus.DP, dpStatus)
    }

    @Test
    fun `hasStructuralOrderConflict flags concurrent offline item or schedule edits`() {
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
            items = listOf(
                mapOf(
                    "menuItemCloudId" to "menu_ayam_bakar_utuh",
                    "variantNameSnapshot" to "Sambal Ijo",
                    "quantity" to 2L
                )
            )
        )
        assertTrue(
            SyncConflictResolver.hasStructuralOrderConflict(
                local = localOrder,
                remote = remoteOrder,
                localItemSignatures = listOf("menu_ayam_bakar_utuh|Sambal Kecombrang|1")
            )
        )
    }

    @Test
    fun `mergeCustomer preserves earliest order date, higher transaction count, and distinct notes`() {
        val merged = SyncConflictResolver.mergeCustomer(
            local = CustomerEntity(
                cloudId = "c1",
                fullName = "Siti",
                whatsappNumber = "0811",
                normalizedWhatsapp = "62811",
                notes = "Pedas",
                firstOrderAtEpochMs = 50L,
                totalTransactions = 2L,
                updatedAtEpochMs = 100L
            ),
            remote = FirestoreCustomer(
                id = "c1",
                fullName = "Siti Rahma",
                address = "Jl. Jawa Gresik",
                notes = "Pagi",
                firstOrderAtEpochMs = 80L,
                totalTransactions = 4L,
                updatedAtEpochMs = 200L,
                version = 2L
            )
        )
        assertEquals("Siti Rahma", merged.fullName)
        assertEquals("Pedas | Pagi", merged.notes)
        assertEquals(50L, merged.firstOrderAtEpochMs)
        assertEquals(4L, merged.totalTransactions)
    }

    @Test
    fun `combineWibDateAndTime and epochMsToUtcDateMillis round trip WIB calendar date and hour`() {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 20, 0, 0, 0)
        }
        val combinedMs = SyncConflictResolver.combineWibDateAndTime(
            utcDateMillis = utcCal.timeInMillis,
            hourOfDay = 14,
            minute = 35
        )
        val (hour, minute) = SyncConflictResolver.extractWibHourMinute(combinedMs)
        assertEquals(14, hour)
        assertEquals(35, minute)

        val roundTripUtc = SyncConflictResolver.epochMsToUtcDateMillis(combinedMs)
        assertEquals(utcCal.timeInMillis, roundTripUtc)
        assertTrue(SyncConflictResolver.formatWibTimeOnly(combinedMs).contains("14:35"))
    }
}
