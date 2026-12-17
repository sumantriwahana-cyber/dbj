package com.example.data.repository

import com.example.data.local.CustomerEntity
import com.example.data.local.OrderEntity
import com.example.data.local.OrderStatus
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PaymentType
import com.example.data.local.ReminderEntity
import com.example.data.local.ReminderStatus
import com.example.data.local.ReminderType
import com.example.data.local.SyncStatus
import com.example.data.remote.FirestoreCustomer
import com.example.data.remote.FirestoreOrder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ReminderCalculationResult(
    val reminders: List<ReminderEntity>,
    val scheduleLessThanOneHourWarning: Boolean
)

object SyncConflictResolver {
    val WIB_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private const val HOURS_48_MS = 48L * 60L * 60L * 1000L
    private const val HOURS_24_MS = 24L * 60L * 60L * 1000L
    private const val HOURS_1_MS = 1L * 60L * 60L * 1000L

    fun normalizeWhatsapp(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("62") -> digits
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    /**
     * Calculates H-24 and H-1 reminders in Asia/Jakarta (WIB) strictly following:
     * - Scheduled > 48h from confirmation/now: create H-24 and H-1
     * - Scheduled <= 48h: create only H-1
     * - Scheduled < 1h from now: do not create past reminders, flag warning
     * - Completed or Cancelled: no active reminders
     */
    fun calculateRemindersForOrder(
        order: OrderEntity,
        nowEpochMs: Long,
        reminder24hEnabled: Boolean = true,
        reminder1hEnabled: Boolean = true
    ): ReminderCalculationResult {
        if (order.orderStatus.isTerminal || order.deletedAtEpochMs != null) {
            return ReminderCalculationResult(emptyList(), scheduleLessThanOneHourWarning = false)
        }

        val leadTimeMs = order.scheduledDateTimeEpochMs - nowEpochMs
        if (leadTimeMs < HOURS_1_MS) {
            return ReminderCalculationResult(
                reminders = emptyList(),
                scheduleLessThanOneHourWarning = true
            )
        }

        val result = mutableListOf<ReminderEntity>()

        if (reminder24hEnabled && leadTimeMs > HOURS_48_MS) {
            val h24Time = order.scheduledDateTimeEpochMs - HOURS_24_MS
            if (h24Time > nowEpochMs) {
                result.add(
                    ReminderEntity(
                        orderId = order.orderId,
                        uniqueReminderKey = "${order.orderNumber}_${ReminderType.H_24.name}_v${order.scheduleVersion}",
                        reminderType = ReminderType.H_24,
                        scheduledReminderTimeEpochMs = h24Time,
                        reminderStatus = ReminderStatus.SCHEDULED,
                        scheduleVersion = order.scheduleVersion
                    )
                )
            }
        }

        if (reminder1hEnabled) {
            val h1Time = order.scheduledDateTimeEpochMs - HOURS_1_MS
            if (h1Time > nowEpochMs) {
                result.add(
                    ReminderEntity(
                        orderId = order.orderId,
                        uniqueReminderKey = "${order.orderNumber}_${ReminderType.H_1.name}_v${order.scheduleVersion}",
                        reminderType = ReminderType.H_1,
                        scheduledReminderTimeEpochMs = h1Time,
                        reminderStatus = ReminderStatus.SCHEDULED,
                        scheduleVersion = order.scheduleVersion
                    )
                )
            }
        }

        return ReminderCalculationResult(
            reminders = result,
            scheduleLessThanOneHourWarning = false
        )
    }

    fun formatWibDateTime(epochMs: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", Locale("in", "ID"))
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(java.util.Date(epochMs))
    }

    fun formatWibDateOnly(epochMs: Long): String {
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy", Locale("in", "ID"))
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(java.util.Date(epochMs))
    }

    fun formatWibTimeOnly(epochMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm 'WIB'", Locale("in", "ID"))
        sdf.timeZone = WIB_TIME_ZONE
        return sdf.format(java.util.Date(epochMs))
    }

    fun combineWibDateAndTime(utcDateMillis: Long, hourOfDay: Int, minute: Int): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcDateMillis
        }
        val wibCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            clear()
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return wibCal.timeInMillis
    }

    fun epochMsToUtcDateMillis(epochMs: Long): Long {
        val wibCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            timeInMillis = epochMs
        }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, wibCal.get(Calendar.YEAR))
            set(Calendar.MONTH, wibCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, wibCal.get(Calendar.DAY_OF_MONTH))
        }
        return utcCal.timeInMillis
    }

    fun extractWibHourMinute(epochMs: Long): Pair<Int, Int> {
        val wibCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            timeInMillis = epochMs
        }
        return wibCal.get(Calendar.HOUR_OF_DAY) to wibCal.get(Calendar.MINUTE)
    }

    fun defaultScheduledEpochMs(nowEpochMs: Long, daysAhead: Int = 1, hourOfDay: Int = 10, minute: Int = 0): Long {
        val wibCal = Calendar.getInstance(WIB_TIME_ZONE).apply {
            timeInMillis = nowEpochMs
            add(Calendar.DAY_OF_MONTH, daysAhead)
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return wibCal.timeInMillis
    }

    /**
     * Monotonic lattice merge for OrderStatus:
     * - CANCELLED wins if either side cancelled
     * - Otherwise higher progressionRank wins so offline workers never regress status
     */
    fun mergeOrderStatus(local: OrderStatus, remote: OrderStatus): OrderStatus {
        if (local == OrderStatus.CANCELLED || remote == OrderStatus.CANCELLED) {
            return OrderStatus.CANCELLED
        }
        return if (local.progressionRank >= remote.progressionRank) local else remote
    }

    /**
     * Derives paidAmount and PaymentStatus from the append-only Payments ledger.
     */
    fun derivePaymentTotals(
        orderTotalRupiah: Long,
        payments: List<PaymentEntity>
    ): Pair<Long, PaymentStatus> {
        var netPaid = 0L
        var hasRefund = false
        for (p in payments) {
            when (p.paymentType) {
                PaymentType.REFUND -> {
                    netPaid -= p.amountRupiah
                    hasRefund = true
                }
                PaymentType.DP, PaymentType.FULL -> netPaid += p.amountRupiah
            }
        }
        val clampedPaid = netPaid.coerceAtLeast(0L)
        val status = when {
            hasRefund && clampedPaid == 0L -> PaymentStatus.REFUNDED
            clampedPaid <= 0L -> PaymentStatus.UNPAID
            clampedPaid >= orderTotalRupiah && orderTotalRupiah > 0L -> PaymentStatus.PAID
            else -> PaymentStatus.DP
        }
        return clampedPaid to status
    }

    /**
     * Determines if an offline local Order edit conflicts with a newer remote Order edit.
     * Pure status progression or payment totals do NOT conflict (resolved deterministically);
     * structural edits (scheduled time, items, or discount/delivery fee) on a newer remote version DO conflict.
     */
    fun hasStructuralOrderConflict(
        local: OrderEntity,
        remote: FirestoreOrder,
        localItemSignatures: List<String>
    ): Boolean {
        if (local.syncStatus == SyncStatus.SYNCED) return false
        if (remote.version <= local.version) return false

        val remoteSignatures = remote.items.map { item ->
            val menuId = item["menuItemCloudId"]?.toString().orEmpty()
            val variant = item["variantNameSnapshot"]?.toString().orEmpty()
            val qty = (item["quantity"] as? Number)?.toInt() ?: 0
            "$menuId|$variant|$qty"
        }

        val scheduleChanged = local.scheduledDateTimeEpochMs != remote.scheduledDateTimeEpochMs
        val discountOrFeeChanged =
            local.discountRupiah != remote.discountRupiah ||
                local.deliveryFeeRupiah != remote.deliveryFeeRupiah
        val itemsChanged = localItemSignatures != remoteSignatures

        return scheduleChanged || discountOrFeeChanged || itemsChanged
    }

    /**
     * Merges a local Customer with a remote Customer sharing the same normalized WhatsApp number.
     */
    fun mergeCustomer(local: CustomerEntity, remote: FirestoreCustomer): CustomerEntity {
        val remoteNewer = remote.updatedAtEpochMs >= local.updatedAtEpochMs
        val mergedNotes = listOf(local.notes.trim(), remote.notes.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" | ")
        return local.copy(
            fullName = if (remoteNewer && remote.fullName.isNotBlank()) remote.fullName else local.fullName,
            address = if (remoteNewer && remote.address.isNotBlank()) remote.address else local.address.ifBlank { remote.address },
            notes = mergedNotes,
            firstOrderAtEpochMs = minOf(local.firstOrderAtEpochMs, remote.firstOrderAtEpochMs.takeIf { it > 0L } ?: local.firstOrderAtEpochMs),
            totalTransactions = maxOf(local.totalTransactions, remote.totalTransactions),
            version = maxOf(local.version, remote.version),
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs),
            deletedAtEpochMs = remote.deletedAtEpochMs ?: local.deletedAtEpochMs,
            syncStatus = SyncStatus.SYNCED
        )
    }
}
