package com.example.data.local

enum class AppPermission(val label: String) {
    VIEW_FINANCIALS("Lihat Omzet & Keuangan"),
    VIEW_SALES_REPORT("Lihat Laporan Penjualan Harian & Bulanan"),
    PRINT_RECEIPT("Cetak, Simpan PDF & Kirim Struk"),
    CREATE_ORDER("Buat Pesanan Baru"),
    EDIT_ORDER("Edit Pesanan & Jadwal"),
    ADVANCE_KITCHEN_ORDER("Proses Pesanan Dapur"),
    COMPLETE_DELIVERY_ORDER("Antar & Selesaikan Delivery"),
    CANCEL_ORDER("Batalkan Pesanan"),
    RECORD_PAYMENT("Catat Pembayaran DP/Lunas"),
    ISSUE_REFUND("Pengembalian Dana (Refund)"),
    EDIT_MENU("Tambah/Edit/Hapus Menu & Harga"),
    TOGGLE_MENU_STOCK("Ubah Stok Tersedia/Habis"),
    EDIT_CUSTOMER("Tambah/Edit/Hapus Pelanggan"),
    RESOLVE_SYNC_CONFLICT("Selesaikan Konflik Sinkronisasi"),
    MANAGE_ACCESS_ROLES("Kelola Level Hak Akses & Pengaturan")
}

object RolePermissionPolicy {

    fun permissionsFor(role: UserRole): Set<AppPermission> = when (role) {
        UserRole.OWNER -> AppPermission.entries.toSet()

        UserRole.ADMIN -> setOf(
            AppPermission.VIEW_FINANCIALS,
            AppPermission.VIEW_SALES_REPORT,
            AppPermission.PRINT_RECEIPT,
            AppPermission.CREATE_ORDER,
            AppPermission.EDIT_ORDER,
            AppPermission.ADVANCE_KITCHEN_ORDER,
            AppPermission.COMPLETE_DELIVERY_ORDER,
            AppPermission.CANCEL_ORDER,
            AppPermission.RECORD_PAYMENT,
            AppPermission.ISSUE_REFUND,
            AppPermission.EDIT_MENU,
            AppPermission.TOGGLE_MENU_STOCK,
            AppPermission.EDIT_CUSTOMER,
            AppPermission.RESOLVE_SYNC_CONFLICT
        )

        UserRole.KASIR -> setOf(
            AppPermission.PRINT_RECEIPT,
            AppPermission.CREATE_ORDER,
            AppPermission.EDIT_ORDER,
            AppPermission.COMPLETE_DELIVERY_ORDER,
            AppPermission.CANCEL_ORDER,
            AppPermission.RECORD_PAYMENT
        )

        UserRole.STAF_DAPUR -> setOf(
            AppPermission.ADVANCE_KITCHEN_ORDER,
            AppPermission.TOGGLE_MENU_STOCK
        )

        UserRole.KURIR -> setOf(
            AppPermission.COMPLETE_DELIVERY_ORDER
        )
    }

    fun hasPermission(role: UserRole, permission: AppPermission): Boolean =
        permission in permissionsFor(role)

    fun canAdvanceStatus(
        role: UserRole,
        currentStatus: OrderStatus,
        orderType: OrderType
    ): Boolean {
        if (currentStatus.isTerminal) return false
        return when (role) {
            UserRole.OWNER, UserRole.ADMIN -> true
            UserRole.KASIR -> currentStatus == OrderStatus.NEW ||
                (currentStatus == OrderStatus.READY_FOR_PICKUP && orderType == OrderType.PICKUP)
            UserRole.STAF_DAPUR -> currentStatus == OrderStatus.CONFIRMED ||
                currentStatus == OrderStatus.PROCESSING
            UserRole.KURIR -> (currentStatus == OrderStatus.CONFIRMED && orderType == OrderType.DELIVERY) ||
                currentStatus == OrderStatus.OUT_FOR_DELIVERY
        }
    }

    fun nextOrderStatus(
        role: UserRole,
        currentStatus: OrderStatus,
        orderType: OrderType
    ): OrderStatus? {
        if (!canAdvanceStatus(role, currentStatus, orderType)) return null
        return when (currentStatus) {
            OrderStatus.NEW -> OrderStatus.CONFIRMED
            OrderStatus.CONFIRMED -> if (role == UserRole.KURIR && orderType == OrderType.DELIVERY) {
                OrderStatus.OUT_FOR_DELIVERY
            } else {
                OrderStatus.PROCESSING
            }
            OrderStatus.PROCESSING -> if (orderType == OrderType.DELIVERY) {
                OrderStatus.OUT_FOR_DELIVERY
            } else {
                OrderStatus.READY_FOR_PICKUP
            }
            OrderStatus.READY_FOR_PICKUP, OrderStatus.OUT_FOR_DELIVERY -> OrderStatus.COMPLETED
            OrderStatus.COMPLETED, OrderStatus.CANCELLED -> null
        }
    }

    fun requirePermission(role: UserRole, permission: AppPermission) {
        if (!hasPermission(role, permission)) {
            throw SecurityException(
                "Akses ditolak untuk ${role.label}: membutuhkan izin '${permission.label}'."
            )
        }
    }
}
