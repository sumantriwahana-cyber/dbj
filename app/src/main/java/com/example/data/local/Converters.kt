package com.example.data.local

import androidx.room.TypeConverter

class Converters {
    @TypeConverter fun fromSyncStatus(value: SyncStatus): String = value.name
    @TypeConverter fun toSyncStatus(raw: String?): SyncStatus = SyncStatus.fromRaw(raw)

    @TypeConverter fun fromOrderType(value: OrderType): String = value.name
    @TypeConverter fun toOrderType(raw: String?): OrderType = OrderType.fromRaw(raw)

    @TypeConverter fun fromOrderStatus(value: OrderStatus): String = value.name
    @TypeConverter fun toOrderStatus(raw: String?): OrderStatus = OrderStatus.fromRaw(raw)

    @TypeConverter fun fromPaymentStatus(value: PaymentStatus): String = value.name
    @TypeConverter fun toPaymentStatus(raw: String?): PaymentStatus = PaymentStatus.fromRaw(raw)

    @TypeConverter fun fromPaymentType(value: PaymentType): String = value.name
    @TypeConverter fun toPaymentType(raw: String?): PaymentType = PaymentType.fromRaw(raw)

    @TypeConverter fun fromReminderType(value: ReminderType): String = value.name
    @TypeConverter fun toReminderType(raw: String?): ReminderType = ReminderType.fromRaw(raw)

    @TypeConverter fun fromReminderStatus(value: ReminderStatus): String = value.name
    @TypeConverter fun toReminderStatus(raw: String?): ReminderStatus = ReminderStatus.fromRaw(raw)

    @TypeConverter fun fromUserRole(value: UserRole): String = value.name
    @TypeConverter fun toUserRole(raw: String?): UserRole = UserRole.fromRaw(raw)

    @TypeConverter fun fromOutboxEntityType(value: OutboxEntityType): String = value.name
    @TypeConverter fun toOutboxEntityType(raw: String?): OutboxEntityType = OutboxEntityType.fromRaw(raw)

    @TypeConverter fun fromOutboxOperation(value: OutboxOperation): String = value.name
    @TypeConverter fun toOutboxOperation(raw: String?): OutboxOperation = OutboxOperation.fromRaw(raw)
}
