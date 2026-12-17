package com.example.data.local

enum class SyncStatus {
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    SYNCED,
    CONFLICT;

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_UPDATE
    }
}

enum class OrderType(val label: String) {
    DELIVERY("Delivery"),
    PICKUP("Pickup");

    companion object {
        fun fromRaw(raw: String?): OrderType =
            entries.firstOrNull { it.name == raw } ?: DELIVERY
    }
}

enum class OrderStatus(val label: String, val progressionRank: Int) {
    NEW("Pesanan Baru", 1),
    CONFIRMED("Dikonfirmasi", 2),
    PROCESSING("Sedang Diproses", 3),
    READY_FOR_PICKUP("Siap Diambil", 4),
    OUT_FOR_DELIVERY("Sedang Dikirim", 4),
    COMPLETED("Selesai", 5),
    CANCELLED("Dibatalkan", 99);

    val isTerminal: Boolean
        get() = this == COMPLETED || this == CANCELLED

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class PaymentStatus(val label: String) {
    UNPAID("Belum Dibayar"),
    DP("DP"),
    PAID("Lunas"),
    REFUNDED("Pengembalian Dana");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class PaymentType(val label: String) {
    DP("Uang Muka / DP"),
    FULL("Pelunasan"),
    REFUND("Pengembalian Dana");

    companion object {
        fun fromRaw(raw: String?): PaymentType =
            entries.firstOrNull { it.name == raw } ?: DP
    }
}

enum class ReminderType(val label: String) {
    H_24("Pengingat H-24 Jam"),
    H_1("Pengingat H-1 Jam");

    companion object {
        fun fromRaw(raw: String?): ReminderType =
            entries.firstOrNull { it.name == raw } ?: H_1
    }
}

enum class ReminderStatus {
    SCHEDULED,
    SENT,
    CANCELLED,
    MISSED;

    companion object {
        fun fromRaw(raw: String?): ReminderStatus =
            entries.firstOrNull { it.name == raw } ?: SCHEDULED
    }
}

enum class UserRole(val label: String, val description: String) {
    OWNER(
        label = "Owner",
        description = "Akses penuh seluruh operasional, keuangan, menu, pelanggan, & hak akses."
    ),
    ADMIN(
        label = "Admin",
        description = "Kelola pesanan, pembayaran, edit menu & pelanggan, serta laporan."
    ),
    KASIR(
        label = "Kasir",
        description = "Buat pesanan, terima pembayaran DP/Lunas, & konfirmasi pengambilan."
    ),
    STAF_DAPUR(
        label = "Staf Dapur",
        description = "Proses pesanan dapur & ubah status ketersediaan stok menu."
    ),
    KURIR(
        label = "Kurir",
        description = "Antar pesanan delivery & tandai pesanan selesai dikirim."
    );

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: STAF_DAPUR
    }
}

enum class OutboxEntityType {
    CUSTOMER,
    MENU_ITEM,
    ORDER,
    PAYMENT,
    APP_SETTINGS,
    STAFF_MEMBER;

    companion object {
        fun fromRaw(raw: String?): OutboxEntityType =
            entries.firstOrNull { it.name == raw } ?: ORDER
    }
}

enum class OutboxOperation {
    UPSERT,
    DELETE;

    companion object {
        fun fromRaw(raw: String?): OutboxOperation =
            entries.firstOrNull { it.name == raw } ?: UPSERT
    }
}

enum class ConflictResolutionChoice {
    KEEP_LOCAL,
    KEEP_SERVER,
    MERGE
}
