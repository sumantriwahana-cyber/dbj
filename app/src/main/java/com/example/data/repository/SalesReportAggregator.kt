package com.example.data.repository

import com.example.data.local.OrderStatus
import com.example.data.local.OrderWithDetails
import com.example.data.local.PaymentStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SalesReportPeriod(val label: String) {
    DAILY("Harian (7 Hari)"),
    MONTHLY("Bulanan (6 Bulan)")
}

data class SalesBucketPoint(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val revenueRupiah: Long,
    val paidRupiah: Long,
    val orderCount: Int
)

data class TopMenuSalesItem(
    val menuName: String,
    val totalQty: Int,
    val revenueRupiah: Long
)

data class SalesReportSummary(
    val period: SalesReportPeriod,
    val buckets: List<SalesBucketPoint>,
    val totalRevenueRupiah: Long,
    val totalPaidRupiah: Long,
    val totalOutstandingRupiah: Long,
    val totalOrders: Int,
    val paidOrdersCount: Int,
    val dpOrdersCount: Int,
    val unpaidOrdersCount: Int,
    val topMenus: List<TopMenuSalesItem>
) {
    val averageOrderRupiah: Long
        get() = if (totalOrders > 0) totalRevenueRupiah / totalOrders else 0L
}

object SalesReportAggregator {

    private val indonesianLocale = Locale("in", "ID")

    fun aggregate(
        orders: List<OrderWithDetails>,
        period: SalesReportPeriod,
        nowEpochMs: Long = System.currentTimeMillis()
    ): SalesReportSummary {
        val validOrders = orders.filter {
            it.order.orderStatus != OrderStatus.CANCELLED && it.order.deletedAtEpochMs == null
        }

        val bucketRanges = when (period) {
            SalesReportPeriod.DAILY -> buildDailyBuckets(nowEpochMs, days = 7)
            SalesReportPeriod.MONTHLY -> buildMonthlyBuckets(nowEpochMs, months = 6)
        }

        val windowStartMs = bucketRanges.first().startMs
        val windowEndMs = bucketRanges.last().endMs

        val inWindowOrders = validOrders.filter { details ->
            val ts = details.order.orderCreatedAtEpochMs
            ts in windowStartMs until windowEndMs
        }

        val bucketPoints = bucketRanges.map { range ->
            val matching = inWindowOrders.filter { details ->
                val ts = details.order.orderCreatedAtEpochMs
                ts in range.startMs until range.endMs
            }
            SalesBucketPoint(
                key = range.key,
                shortLabel = range.shortLabel,
                fullLabel = range.fullLabel,
                revenueRupiah = matching.sumOf { it.order.totalRupiah },
                paidRupiah = matching.sumOf { it.order.paidAmountRupiah },
                orderCount = matching.size
            )
        }

        val totalRevenue = inWindowOrders.sumOf { it.order.totalRupiah }
        val totalPaid = inWindowOrders.sumOf { it.order.paidAmountRupiah }
        val totalOutstanding = inWindowOrders.sumOf { it.order.remainingAmountRupiah }

        val topMenus = inWindowOrders
            .flatMap { it.items }
            .groupBy { it.menuNameSnapshot }
            .map { (name, items) ->
                TopMenuSalesItem(
                    menuName = name,
                    totalQty = items.sumOf { it.quantity },
                    revenueRupiah = items.sumOf { it.subtotalRupiah }
                )
            }
            .sortedWith(compareByDescending<TopMenuSalesItem> { it.revenueRupiah }.thenByDescending { it.totalQty })
            .take(5)

        return SalesReportSummary(
            period = period,
            buckets = bucketPoints,
            totalRevenueRupiah = totalRevenue,
            totalPaidRupiah = totalPaid,
            totalOutstandingRupiah = totalOutstanding,
            totalOrders = inWindowOrders.size,
            paidOrdersCount = inWindowOrders.count { it.order.paymentStatus == PaymentStatus.PAID },
            dpOrdersCount = inWindowOrders.count { it.order.paymentStatus == PaymentStatus.DP },
            unpaidOrdersCount = inWindowOrders.count { it.order.paymentStatus == PaymentStatus.UNPAID },
            topMenus = topMenus
        )
    }

    private data class TimeBucketRange(
        val key: String,
        val shortLabel: String,
        val fullLabel: String,
        val startMs: Long,
        val endMs: Long
    )

    private fun buildDailyBuckets(nowEpochMs: Long, days: Int): List<TimeBucketRange> {
        val cal = Calendar.getInstance(SyncConflictResolver.WIB_TIME_ZONE, indonesianLocale).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -(days - 1))
        }
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }
        val shortFmt = SimpleDateFormat("dd/MM", indonesianLocale).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }
        val fullFmt = SimpleDateFormat("EEEE, dd MMM yyyy", indonesianLocale).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }

        return (0 until days).map {
            val startMs = cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            val endMs = cal.timeInMillis
            val date = Date(startMs)
            TimeBucketRange(
                key = keyFmt.format(date),
                shortLabel = shortFmt.format(date),
                fullLabel = fullFmt.format(date),
                startMs = startMs,
                endMs = endMs
            )
        }
    }

    private fun buildMonthlyBuckets(nowEpochMs: Long, months: Int): List<TimeBucketRange> {
        val cal = Calendar.getInstance(SyncConflictResolver.WIB_TIME_ZONE, indonesianLocale).apply {
            timeInMillis = nowEpochMs
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -(months - 1))
        }
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }
        val shortFmt = SimpleDateFormat("MMM", indonesianLocale).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }
        val fullFmt = SimpleDateFormat("MMMM yyyy", indonesianLocale).apply {
            timeZone = SyncConflictResolver.WIB_TIME_ZONE
        }

        return (0 until months).map {
            val startMs = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            val endMs = cal.timeInMillis
            val date = Date(startMs)
            TimeBucketRange(
                key = keyFmt.format(date),
                shortLabel = shortFmt.format(date),
                fullLabel = fullFmt.format(date),
                startMs = startMs,
                endMs = endMs
            )
        }
    }
}
