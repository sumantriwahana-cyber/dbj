package com.example

import com.example.data.local.AppPermission
import com.example.data.local.MenuGalleryStorage
import com.example.data.local.MenuPhotoCatalog
import com.example.data.local.OrderEntity
import com.example.data.local.OrderItemEntity
import com.example.data.local.OrderStatus
import com.example.data.local.OrderType
import com.example.data.local.OrderWithDetails
import com.example.data.local.PaymentStatus
import com.example.data.local.RolePermissionPolicy
import com.example.data.local.UserRole
import com.example.data.repository.SalesReportAggregator
import com.example.data.repository.SalesReportPeriod
import com.example.data.repository.SyncConflictResolver
import com.example.ui.receipt.ReceiptGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SalesReportAndPhotoTest {

    @Test
    fun salesReportPermissionIsRestrictedToOwnerAndAdmin() {
        val allowed = UserRole.entries.filter {
            RolePermissionPolicy.hasPermission(it, AppPermission.VIEW_SALES_REPORT)
        }.toSet()
        assertEquals(setOf(UserRole.OWNER, UserRole.ADMIN), allowed)
    }

    @Test
    fun dailySalesAggregationExcludesCancelledAndComputesTopMenus() {
        val cal = Calendar.getInstance(SyncConflictResolver.WIB_TIME_ZONE).apply {
            set(2026, Calendar.DECEMBER, 16, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayMs = cal.timeInMillis
        val yesterdayMs = todayMs - 24L * 60L * 60L * 1000L

        val orders = listOf(
            sampleOrder(
                cloudId = "o1",
                createdAtMs = todayMs,
                total = 450_000L,
                paid = 450_000L,
                status = OrderStatus.COMPLETED,
                paymentStatus = PaymentStatus.PAID,
                menuName = "Tumpeng Nasi Kuning",
                qty = 1
            ),
            sampleOrder(
                cloudId = "o2",
                createdAtMs = yesterdayMs,
                total = 165_000L,
                paid = 50_000L,
                status = OrderStatus.CONFIRMED,
                paymentStatus = PaymentStatus.DP,
                menuName = "Hampers Spesial Dapur Bumbu Jawa",
                qty = 1
            ),
            sampleOrder(
                cloudId = "o3",
                createdAtMs = todayMs,
                total = 999_000L,
                paid = 0L,
                status = OrderStatus.CANCELLED,
                paymentStatus = PaymentStatus.UNPAID,
                menuName = "Ayam Bakar Kampung",
                qty = 5
            )
        )

        val summary = SalesReportAggregator.aggregate(
            orders = orders,
            period = SalesReportPeriod.DAILY,
            nowEpochMs = todayMs
        )

        assertEquals(7, summary.buckets.size)
        assertEquals(2, summary.totalOrders)
        assertEquals(615_000L, summary.totalRevenueRupiah)
        assertEquals(500_000L, summary.totalPaidRupiah)
        assertEquals(115_000L, summary.totalOutstandingRupiah)
        assertEquals(1, summary.paidOrdersCount)
        assertEquals(1, summary.dpOrdersCount)
        assertEquals("Tumpeng Nasi Kuning", summary.topMenus.first().menuName)
        assertTrue(summary.buckets.last().revenueRupiah == 450_000L)
    }

    @Test
    fun monthlySalesAggregationGroupsAcrossWibMonths() {
        val decCal = Calendar.getInstance(SyncConflictResolver.WIB_TIME_ZONE).apply {
            set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val novCal = Calendar.getInstance(SyncConflictResolver.WIB_TIME_ZONE).apply {
            set(2026, Calendar.NOVEMBER, 15, 11, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val orders = listOf(
            sampleOrder(
                cloudId = "m1",
                createdAtMs = novCal.timeInMillis,
                total = 295_000L,
                paid = 295_000L,
                status = OrderStatus.COMPLETED,
                paymentStatus = PaymentStatus.PAID,
                menuName = "Hantaran Kenduri Jawa",
                qty = 1
            ),
            sampleOrder(
                cloudId = "m2",
                createdAtMs = decCal.timeInMillis,
                total = 70_000L,
                paid = 0L,
                status = OrderStatus.PROCESSING,
                paymentStatus = PaymentStatus.UNPAID,
                menuName = "Paket Nasi Ayam Bakar",
                qty = 2
            )
        )

        val summary = SalesReportAggregator.aggregate(
            orders = orders,
            period = SalesReportPeriod.MONTHLY,
            nowEpochMs = decCal.timeInMillis
        )

        assertEquals(6, summary.buckets.size)
        assertEquals(365_000L, summary.totalRevenueRupiah)
        assertEquals(295_000L, summary.buckets[4].revenueRupiah)
        assertEquals(70_000L, summary.buckets[5].revenueRupiah)
    }

    @Test
    fun menuPhotoCatalogMatchesAllRequestedDishes() {
        assertEquals("img_ayam_bakar_potongan", MenuPhotoCatalog.inferPhotoKey("Ayam Bakar Potongan"))
        assertEquals("img_paket_nasi_ayam_bakar", MenuPhotoCatalog.inferPhotoKey("Paket Nasi Ayam Bakar"))
        assertEquals("img_paket_nasi_ayam_terasi", MenuPhotoCatalog.inferPhotoKey("Paket Nasi Ayam Terasi"))
        assertEquals("img_tumpeng_nasi_kuning", MenuPhotoCatalog.inferPhotoKey("Tumpeng Nasi Kuning"))
        assertEquals("img_tumpeng_nasi_putih", MenuPhotoCatalog.inferPhotoKey("Tumpeng Nasi Putih"))
        assertEquals("img_hampers", MenuPhotoCatalog.inferPhotoKey("Hampers Lebaran"))
        assertEquals("img_hantaran", MenuPhotoCatalog.inferPhotoKey("Hantaran Pernikahan"))
        assertEquals("img_ayam_bakar_kampung", MenuPhotoCatalog.inferPhotoKey("Ayam Bakar Kampung"))
        assertEquals("img_ayam_goreng_lunak", MenuPhotoCatalog.inferPhotoKey("Ayam Goreng Lunak"))
        assertEquals("img_sari_kedelai", MenuPhotoCatalog.inferPhotoKey("Sari Kedelai", "Minuman"))
    }

    @Test
    fun galleryPhotoKeyIsPreservedAndCompactForCloudSync() {
        val galleryKey = "gallery:menu_a1b2c3d4e5f6.jpg"
        assertTrue(MenuGalleryStorage.isGalleryKey(galleryKey))
        assertFalse(MenuGalleryStorage.isGalleryKey("img_ayam_bakar_kampung"))
        assertTrue(galleryKey.length <= 120)
        assertEquals(
            galleryKey,
            MenuPhotoCatalog.resolveEffectiveKey(galleryKey, "Ayam Bakar Potongan", "Makanan")
        )
    }

    @Test
    fun receiptFileNamesSanitizeOrderNumbersForPdfAndJpg() {
        assertEquals(
            "Struk_DBJ_2026_001.pdf",
            ReceiptGenerator.buildPdfFileName("DBJ/2026:001")
        )
        assertEquals(
            "Struk_DBJ-2026-001.jpg",
            ReceiptGenerator.buildJpgFileName("DBJ-2026-001")
        )
    }

    private fun sampleOrder(
        cloudId: String,
        createdAtMs: Long,
        total: Long,
        paid: Long,
        status: OrderStatus,
        paymentStatus: PaymentStatus,
        menuName: String,
        qty: Int
    ): OrderWithDetails {
        val order = OrderEntity(
            orderId = 1L,
            cloudId = cloudId,
            orderNumber = "DBJ-$cloudId",
            customerId = 1L,
            customerCloudId = "cust_1",
            customerNameSnapshot = "Pelanggan",
            customerWhatsappSnapshot = "081234567890",
            orderCreatedAtEpochMs = createdAtMs,
            scheduledDateTimeEpochMs = createdAtMs + 3600_000L,
            orderType = OrderType.DELIVERY,
            deliveryAddress = "Gresik",
            notes = "",
            subtotalRupiah = total,
            discountRupiah = 0L,
            deliveryFeeRupiah = 0L,
            totalRupiah = total,
            paidAmountRupiah = paid,
            remainingAmountRupiah = (total - paid).coerceAtLeast(0L),
            orderStatus = status,
            paymentStatus = paymentStatus
        )
        val item = OrderItemEntity(
            orderId = 1L,
            menuItemCloudId = "menu_1",
            menuNameSnapshot = menuName,
            variantNameSnapshot = "",
            unitPriceSnapshotRupiah = total / qty.coerceAtLeast(1),
            quantity = qty,
            subtotalRupiah = total
        )
        return OrderWithDetails(
            order = order,
            items = listOf(item),
            payments = emptyList(),
            reminders = emptyList()
        )
    }
}
